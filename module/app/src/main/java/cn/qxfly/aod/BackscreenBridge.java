package cn.qxfly.aod;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.libxposed.api.XposedInterface;

/**
 * 背屏（妙享背屏）歌词桥，注入 {@code com.xiaomi.subscreencenter}。
 *
 * <p>两条路线由用户在设置里选择：
 *
 * <ul>
 *   <li><b>A 系统音乐卡</b>：反射拿到 MAML 的
 *       {@code MusicControlScreenElement}，把当前歌词写进
 *       {@code mTitleVar}（卡片模板里的 {@code @music_control.title}），
 *       翻译/下一句写进 {@code mArtistVar}；同时写
 *       {@code mLyricCurrentVar}/{@code mLyricNextVar}，兼容引用了歌词变量的
 *       第三方卡片。停止播放时把原歌名/歌手写回去。</li>
 *   <li><b>B 自绘浮层</b>：{@link BackscreenOverlay} 在背屏上放一个透明
 *       Presentation，字号/位置可调，长句可换行。</li>
 * </ul>
 *
 * <p>数据只从 provider 读（{@link ProviderLrcSource}），不在这个进程里再注册
 * 一套 SuperLyric 监听：两份「当前行」必然打架，而且本进程只拿得到单行。
 * 设置变更（开关 / 路线 / 字号）也是从 provider 轮询，UI 不需要额外通知。
 */
public final class BackscreenBridge {

    private static final String MAML_CLASS =
            "com.miui.maml.elements.MusicControlScreenElement";

    /** 开启时 600ms 一轮，关闭时 3s 一轮（只为了发现「刚被打开」）。 */
    private static final long TICK_ENABLED_MS = 600L;
    private static final long TICK_IDLE_MS = 3000L;
    private static final long STATUS_GAP_MS = 15000L;

    @NonNull
    private final XposedInterface mXp;
    @NonNull
    private final ClassLoader mLoader;
    @NonNull
    private final ProviderLrcSource mSource = new ProviderLrcSource();
    @NonNull
    private final ModuleReporter mReporter;
    @NonNull
    private final BackscreenOverlay mOverlay = new BackscreenOverlay();
    /** 路线 A 的自动弹出 / 自动收回（创建 / 移除系统音乐卡）。 */
    @NonNull
    private final BackscreenCardAuto mCardAuto = new BackscreenCardAuto();
    @NonNull
    private final Handler mMain = new Handler(Looper.getMainLooper());

    @Nullable
    private volatile ScheduledExecutorService mPoller;

    // ---- route A: MAML music card ----
    @Nullable
    private volatile WeakReference<Object> mElementRef;
    @Nullable
    private volatile Object mCardElement;
    @Nullable
    private volatile Object mTitleVar;
    @Nullable
    private volatile Object mArtistVar;
    @Nullable
    private volatile Object mLyricCurrentVar;
    @Nullable
    private volatile Object mLyricNextVar;
    private volatile boolean mProbed;
    private volatile boolean mCardTouched;
    /** 卡片上「宿主自己写的值」，停止播放时用来还原。 */
    @NonNull
    private final Map<String, String> mOriginals =
            new java.util.concurrent.ConcurrentHashMap<>();
    /** 我们最后写进去的值：用来判断卡片是否被宿主重新赋值（换歌）。 */
    @NonNull
    private final Map<String, String> mLastWritten =
            new java.util.concurrent.ConcurrentHashMap<>();

    // ---- 共享状态 ----
    private volatile boolean mLastEnabled;
    /** 背屏是否点亮：上一轮的值，用来捕捉「熄灭 → 点亮」这一刻。 */
    private volatile boolean mRearDisplayOn;
    /** 上一轮的路线 / 播放状态：用来捕捉路线切换与「停 → 播」跳变。 */
    private volatile int mLastMode = -1;
    private volatile boolean mLastPlaying;
    /** 宿主最后一次写卡片的真实歌名/歌手，以及上一首的歌名（换歌判定用）。 */
    @Nullable
    private volatile String mHostTitle;
    @Nullable
    private volatile String mHostArtist;
    @Nullable
    private volatile String mLastHostTitle;
    /** 换歌后等新歌词的空窗期：此时放行宿主原值，不写旧歌词。 */
    private volatile boolean mCardAwaitTrack;
    /** provider 里的曲目/歌词换过的时间戳，用于判断歌词是否足够新。 */
    private volatile long mTrackStampAt;
    /** 上一轮 provider 里的曲目，用来发现换歌。 */
    @Nullable
    private volatile String mLastTrack;
    private volatile long mNextIdleRefreshAt;
    private volatile long mLastReportAt;
    @Nullable
    private volatile String mLastLine;
    @Nullable
    private volatile String mLastTranslation;
    @Nullable
    private volatile String mLastNext;
    @NonNull
    private volatile String mDetail = "starting";

    public BackscreenBridge(@NonNull XposedInterface xp, @NonNull ClassLoader loader) {
        mXp = xp;
        mLoader = loader;
        mReporter = new ModuleReporter(xp);
        // 背屏进程没有系统 uid，处理重启请求会「失败但已 ack」，必须交给
        // SystemUI / com.miui.aod 处理。
        mSource.setHandleRestart(false);
    }

    public void install() {
        HiddenApi.exempt();
        installCardHooks();
        // 自动弹出系统音乐卡（背屏进程没有通知使用权，只能自己调管理器）。
        mCardAuto.install(mXp, mLoader);
        startPolling();
        AodLog.i("backscreen bridge installed");
    }

    /**
     * 播放器探测：优先用背屏进程自己的 MediaSession（可靠），
     * provider 里的 {@code lyricPackage} 只作为补充。
     */
    @Nullable
    private volatile BackscreenPlayerProbe mProbe;

    private void ensureProbe() {
        if (mProbe != null) {
            return;
        }
        Context context = currentContext();
        if (context == null) {
            return;
        }
        try {
            mProbe = new BackscreenPlayerProbe(context, mReporter);
            AodLog.i("backscreen player probe ready");
        } catch (Throwable t) {
            AodLog.w("backscreen player probe failed: " + t);
        }
    }

    /** 当前正在播放的包名：本进程探测优先，其次 provider。 */
    @Nullable
    private String playerPackage() {
        ensureProbe();
        BackscreenPlayerProbe probe = mProbe;
        if (probe != null) {
            probe.refresh();
            String pkg = probe.packageName();
            if (pkg != null && !pkg.isEmpty()) {
                return pkg;
            }
        }
        return mSource.packageName();
    }

    // ── route A hooks ────────────────────────────────────────────────

    private void installCardHooks() {
        Class<?> cls;
        try {
            cls = Class.forName(MAML_CLASS, false, mLoader);
        } catch (Throwable t) {
            mDetail = "no MusicControlScreenElement";
            AodLog.w("backscreen: " + MAML_CLASS + " not found: " + t);
            return;
        }
        int hooked = 0;
        int index = 0;
        for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
            final int id = index++;
            try {
                AodLyricModule.buildHook(mXp, ctor, "aodlyric-back-card-ctor-" + id)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            onElementCreated(chain.getThisObject());
                            return result;
                        });
                hooked++;
            } catch (Throwable t) {
                AodLog.w("backscreen: hook ctor#" + id + " failed: " + t);
            }
        }
        // 换歌 / 元数据更新时宿主会重写 mTitleVar；hook 之后立刻把歌词写回，
        // 避免卡片在两次轮询之间闪一下真实歌名（同步执行，不留一帧空隙）。
        for (Method method : cls.getDeclaredMethods()) {
            if (!"handleAlbumInfo".equals(method.getName())) {
                continue;
            }
            try {
                AodLyricModule.buildHook(mXp, method, "aodlyric-back-album-info")
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            reapplyCached();
                            return result;
                        });
                AodLog.i("backscreen: hooked MusicControlScreenElement#handleAlbumInfo");
            } catch (Throwable t) {
                AodLog.w("backscreen: handleAlbumInfo hook failed: " + t);
            }
        }
        // 闪屏的根治：updateAlbum(title, artist, album) 是这张卡唯一写
        // mTitleVar/mArtistVar 并 requestUpdate() 的地方。直接换掉入参，
        // 宿主从头到尾拿不到真实歌名，卡片上不会出现「歌名闪一下再变歌词」。
        for (Method method : cls.getDeclaredMethods()) {
            if (!"updateAlbum".equals(method.getName())) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 3 || params[0] != String.class
                    || params[1] != String.class || params[2] != String.class) {
                continue;
            }
            try {
                AodLyricModule.buildHook(mXp, method, "aodlyric-back-update-album")
                        .intercept(chain -> {
                            Object[] rewritten = rewriteAlbumArgs(chain.getArgs());
                            return rewritten == null
                                    ? chain.proceed() : chain.proceed(rewritten);
                        });
                AodLog.i("backscreen: hooked MusicControlScreenElement#updateAlbum"
                        + " (card mode rewrites title/artist)");
            } catch (Throwable t) {
                AodLog.w("backscreen: updateAlbum hook failed: " + t);
            }
        }
        AodLog.i("backscreen: card constructors hooked=" + hooked
                + " class=" + cls.getName());
    }

    /**
     * 把宿主要写进卡片的 (歌名, 歌手, 专辑) 换成 (歌词, 翻译/下一句, 专辑)。
     *
     * <p>返回 {@code null} 表示不改写（不是音乐卡模式 / 没有歌词 / 参数异常），
     * 调用方走 {@code chain.proceed()}。顺手把宿主真实歌名/歌手记进
     * {@link #mOriginals}，停止播放时用它还原。
     */
    @Nullable
    private Object[] rewriteAlbumArgs(@NonNull java.util.List<Object> args) {
        if (args.size() != 3) {
            return null;
        }
        if (!mLastEnabled) {
            return null;
        }
        BackscreenConfig cfg = mSource.backscreen();
        if (cfg.mode != BackscreenConfig.MODE_CARD) {
            return null;
        }
        String line = mLastLine;
        if (line == null || line.isEmpty()) {
            return null;
        }
        String translation = mLastTranslation;
        String next = mLastNext;
        String sub = translation != null && !translation.isEmpty() ? translation : next;
        if (sub == null) {
            sub = "";
        }
        Object rawTitle = args.get(0);
        Object rawArtist = args.get(1);
        String hostTitle = rawTitle instanceof String ? (String) rawTitle : "";
        String hostArtist = rawArtist instanceof String ? (String) rawArtist : "";
        if (!hostTitle.isEmpty()) {
            mOriginals.put("mTitleVar", hostTitle);
        }
        if (!hostArtist.isEmpty()) {
            mOriginals.put("mArtistVar", hostArtist);
        }
        // 换歌判定：宿主的歌名/歌手变了，说明这是一首新歌，而 provider 里的歌词
        // 还属于上一首（背屏轮询 600ms 才刷新）。这时先放行宿主原值，等新歌词
        // 到了由 #apply 写进去——否则新歌会一直挂着旧歌词，看起来像「不更新」。
        boolean newTrack = !hostTitle.isEmpty()
                && !hostTitle.equals(mHostTitle)
                && (mLastHostTitle == null || !hostTitle.equals(mLastHostTitle));
        if (!hostTitle.isEmpty()) {
            mLastHostTitle = hostTitle;
        }
        // 宿主歌名与 provider 曲目是否对得上（卡片上的标题多半已经被我们写成歌词，
        // 但 mHostTitle 记的是宿主真实歌名）。
        String track = mSource.track();
        boolean trackMatches = !hostTitle.isEmpty()
                && (track == null || track.isEmpty()
                || track.toLowerCase(java.util.Locale.ROOT)
                        .contains(hostTitle.toLowerCase(java.util.Locale.ROOT)));
        if (newTrack && mTrackStampAt > 0 && !trackMatches) {
            mHostTitle = hostTitle;
            mHostArtist = hostArtist;
            mCardAwaitTrack = true;
            AodLog.i("backscreen: card track changed -> " + hostTitle);
            return null;
        }
        mHostTitle = hostTitle.isEmpty() ? mHostTitle : hostTitle;
        mHostArtist = hostArtist;
        mCardAwaitTrack = false;
        mLastWritten.put("mTitleVar", line);
        mLastWritten.put("mArtistVar", sub);
        return new Object[]{line, sub, args.get(2)};
    }

    /** 卡片实例创建（主线程）：换新引用并清空上一张卡的状态。 */
    private void onElementCreated(@Nullable Object element) {
        if (element == null) {
            return;
        }
        mElementRef = new WeakReference<>(element);
        mCardElement = element;
        mProbed = false;
        mCardTouched = false;
        mTitleVar = null;
        mArtistVar = null;
        mLyricCurrentVar = null;
        mLyricNextVar = null;
        mOriginals.clear();
        mLastWritten.clear();
        AodLog.i("backscreen: music card created: "
                + element.getClass().getName());
    }

    // ── polling ──────────────────────────────────────────────────────

    private void startPolling() {
        try {
            ScheduledExecutorService poller = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "aodlyric-back-poll");
                t.setDaemon(true);
                return t;
            });
            mPoller = poller;
            poller.scheduleWithFixedDelay(this::tick,
                    600L, TICK_ENABLED_MS, TimeUnit.MILLISECONDS);
            AodLog.i("backscreen: provider polling started");
        } catch (Throwable t) {
            AodLog.w("backscreen: polling unavailable: " + t);
        }
    }

    private void tick() {
        try {
            long now = SystemClock.elapsedRealtime();
            if (!mLastEnabled && now < mNextIdleRefreshAt) {
                return;
            }
            mSource.refresh();
            BackscreenConfig cfg = mSource.backscreen();
            mCardAuto.setPackage(playerPackage());
            boolean enabled = cfg.enabled && mSource.moduleEnabled();
            mLastEnabled = enabled;
            mNextIdleRefreshAt = SystemClock.elapsedRealtime() + TICK_IDLE_MS;

            // 背屏刚点亮：系统把弹卡请求排在面板的 op 队列里（屏幕熄灭时队列不执行），
            // 这一刻把它排空，卡片就会立刻出现。
            boolean rearOn = mCardAuto.rearDisplayOn();
            if (rearOn && !mRearDisplayOn && enabled) {
                mMain.post(mCardAuto::onRearDisplayOn);
            }
            mRearDisplayOn = rearOn;

            if (enabled) {
                String line = mSource.displayLine();
                String translation = mSource.displayTranslation();
                String next = mSource.displayNext();
                mLastLine = line;
                mLastTranslation = translation;
                mLastNext = next;
                mMain.post(() -> apply(cfg, line, translation, next));
            } else {
                mLastLine = null;
                mLastTranslation = null;
                mLastNext = null;
                mMain.post(this::idle);
            }
            maybeReport();
        } catch (Throwable t) {
            // 轮询任务抛异常会被 ScheduledExecutor 永久取消，必须自己吞掉。
            AodLog.w("backscreen tick failed: " + t);
        }
    }

    // ── main-thread apply ────────────────────────────────────────────

    private void idle() {
        mOverlay.hide();
        restoreCard();
        if (mCardAuto.shown()) {
            // 只收我们建出来的卡片；系统里本来没有卡片时不要空转 h()。
            mCardAuto.dismiss(true);
        }
        mLastPlaying = false;
        mDetail = "idle";
    }

    private void apply(@NonNull BackscreenConfig cfg,
                       @Nullable String line,
                       @Nullable String translation,
                       @Nullable String next) {
        String sub = translation != null && !translation.isEmpty() ? translation : next;
        boolean playing = line != null && !line.isEmpty();

        // 每轮对账，而不是「只看路线有没有变化」。
        // 之前只在 mode != mLastMode 时处理，进程重启后 mLastMode 是 -1，
        // 首次 apply 会误判成「切到浮层」而把卡片收掉（重启作用域前卡片再也不回来），
        // 切到浮层的瞬间又会「先建后收」闪一下。现在改成：当前路线不想要的状态一律纠正。
        boolean reenterCard = mLastMode == BackscreenConfig.MODE_OVERLAY
                && cfg.mode == BackscreenConfig.MODE_CARD;
        if (cfg.mode == BackscreenConfig.MODE_OVERLAY) {
            // 浮层模式：卡片必须清掉，否则会出现两份歌词。
            // 只在我们确实建过卡片时才调 h()——否则每 600ms 空转一次，
            // 还会把系统刚建好的卡删掉（表现为「弹一下又收回」）。
            if (mCardAuto.shown()) {
                mCardAuto.dismiss(true);
            }
        } else if (reenterCard) {
            // 刚切回卡片：上一张卡可能还在、也可能被系统删了，但内容还是旧状态。
            // 先收掉再重建，保证卡片一定重新出现（而不是依赖 show() 的状态判断）。
            if (mCardAuto.shown()) {
                mCardAuto.dismiss(true);
            }
            mCardAuto.reset();
            mCardTouched = false;
            mLastHostTitle = null;
        }
        mLastMode = cfg.mode;
        // 停止 → 播放：系统在暂停超时后会自动删卡，这里重置状态保证下次能重建。
        if (playing && !mLastPlaying) {
            mCardAuto.reset();
        }
        mLastPlaying = playing;

        // 曲目变了（provider 的 track 与卡片上记的不同）→ 歌词换首歌，
        // 记下时间戳；#rewriteAlbumArgs 用它判断「新歌刚来、歌词还是旧的」。
        String track = mSource.track();
        if (track != null && !track.equals(mLastTrack)) {
            mLastTrack = track;
            mTrackStampAt = System.currentTimeMillis();
            mCardAwaitTrack = false;
            // 卡片上还留着上一首的真实歌名时，宿主不会再调 updateAlbum，
            // 这里把「宿主上一首」清空，下一次 updateAlbum 才会被判定为换歌。
            mLastHostTitle = null;
        }

        if (cfg.mode == BackscreenConfig.MODE_CARD) {
            mOverlay.hide();
            if (!playing) {
                // 停止播放：把宿主值写回，并把我们弹出来的卡片收回，
                // 背屏回到播放前的页面（用户不用手动关卡片）。
                applyCard(null, null, null);
                if (mCardAuto.shown()) {
                    mCardAuto.dismiss(true);
                }
                mDetail = "card: idle";
                return;
            }
            // 播放中：卡片不在（系统超时删了 / 首次进入 / 刚从浮层切回来）就重建，
            // 用户不用手动翻页。mCardAuto 自己保证同一首歌只建一次。
            BackscreenPlayerProbe probe = mProbe;
            String pkg = playerPackage();
            if (pkg == null || pkg.isEmpty()) {
                // 拿不到播放器：系统建不了卡，保持歌词等待，别每轮空转。
                mDetail = "card: waiting for player";
                return;
            }
            String title = probe != null && probe.title() != null
                    ? probe.title() : mSource.title();
            String artist = probe != null && probe.artist() != null
                    ? probe.artist() : mSource.artist();
            mCardAuto.show(pkg, title, artist);
            // 重建后卡片元素是新的：重新探测变量并在下一轮把歌词写进去。
            if (reenterCard) {
                mProbed = false;
                mCardElement = null;
            }
            applyCard(line, sub, next);
            if (mCardAuto.shown()) {
                mDetail = mDetail + " (auto)";
            }
        } else {
            if (mCardAuto.shown()) {
                mCardAuto.dismiss(true);
            }
            restoreCard();
            Context context = currentContext();
            if (context == null) {
                mDetail = "overlay: no context";
                return;
            }
            mOverlay.update(context, cfg, line, sub);
            mDetail = line == null || line.isEmpty()
                    ? "overlay: idle" : "overlay: " + line.length() + " chars";
        }
    }

    /** handleAlbumInfo 之后用缓存数据立刻覆盖，不再等下一次轮询。 */
    private void reapplyCached() {
        if (!mLastEnabled) {
            return;
        }
        BackscreenConfig cfg = mSource.backscreen();
        if (cfg.mode != BackscreenConfig.MODE_CARD) {
            return;
        }
        String translation = mLastTranslation;
        String next = mLastNext;
        String sub = translation != null && !translation.isEmpty() ? translation : next;
        applyCard(mLastLine, sub, next);
    }

    private void applyCard(@Nullable String line, @Nullable String sub,
                           @Nullable String next) {
        Object element = element();
        if (element == null) {
            mDetail = "card: no element";
            return;
        }
        if (!probeVars(element)) {
            mDetail = "card: no vars";
            return;
        }
        if (line == null || line.isEmpty()) {
            restoreCard();
            mDetail = "card: idle";
            return;
        }
        writeVar("mTitleVar", mTitleVar, line);
        writeVar("mArtistVar", mArtistVar, sub);
        writeVar("mLyricCurrentVar", mLyricCurrentVar, line);
        writeVar("mLyricNextVar", mLyricNextVar, next);
        mCardTouched = true;
        mCardElement = element;
        requestUpdate(element);
        mDetail = "card: " + line.length() + " chars";
    }

    private boolean probeVars(@NonNull Object element) {
        if (mProbed && mTitleVar != null) {
            return true;
        }
        mProbed = true;
        mTitleVar = field(element, "mTitleVar");
        mArtistVar = field(element, "mArtistVar");
        mLyricCurrentVar = field(element, "mLyricCurrentVar");
        mLyricNextVar = field(element, "mLyricNextVar");
        AodLog.i("backscreen card vars: title=" + (mTitleVar != null)
                + " artist=" + (mArtistVar != null)
                + " lyric=" + (mLyricCurrentVar != null)
                + " next=" + (mLyricNextVar != null));
        return mTitleVar != null;
    }

    /**
     * 写一个变量。写之前先看当前值：
     * <ul>
     *   <li>当前值不等于我们上次写的 → 宿主刚刚重新赋值（换歌），把它记成新的
     *       「原值」，停止播放时还原成新歌名而不是上一首；</li>
     *   <li>value 为空 → 还原原值（没有原值就清空），不留下上一句歌词。</li>
     * </ul>
     */
    private void writeVar(@NonNull String key, @Nullable Object var,
                          @Nullable String value) {
        if (var == null) {
            return;
        }
        String current = readVar(var);
        String last = mLastWritten.get(key);
        if (current != null && !current.equals(last)) {
            mOriginals.put(key, current);
        }
        String target = value;
        if (target == null || target.isEmpty()) {
            target = mOriginals.get(key);
        }
        if (target == null) {
            target = "";
        }
        if (target.equals(current)) {
            mLastWritten.put(key, target);
            return;
        }
        if (setVar(var, target)) {
            mLastWritten.put(key, target);
        }
    }

    private void restoreCard() {
        if (!mCardTouched) {
            return;
        }
        mCardTouched = false;
        setVarToOriginal("mTitleVar", mTitleVar);
        setVarToOriginal("mArtistVar", mArtistVar);
        setVarToOriginal("mLyricCurrentVar", mLyricCurrentVar);
        setVarToOriginal("mLyricNextVar", mLyricNextVar);
        mLastWritten.clear();
        requestUpdate(mCardElement);
        AodLog.i("backscreen: card restored to host values");
    }

    private void setVarToOriginal(@NonNull String key, @Nullable Object var) {
        if (var == null) {
            return;
        }
        String original = mOriginals.get(key);
        setVar(var, original == null ? "" : original);
    }

    // ── reflection helpers ───────────────────────────────────────────

    @Nullable
    private Object element() {
        WeakReference<Object> ref = mElementRef;
        Object value = ref == null ? null : ref.get();
        return value != null ? value : mCardElement;
    }

    @Nullable
    private static Object field(@NonNull Object target, @NonNull String name) {
        for (Class<?> cls = target.getClass(); cls != null && cls != Object.class;
             cls = cls.getSuperclass()) {
            try {
                Field field = cls.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                // 继续往父类找。
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    @Nullable
    private static String readVar(@NonNull Object var) {
        try {
            Method get = var.getClass().getMethod("getString");
            Object value = get.invoke(var);
            return value == null ? null : String.valueOf(value);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean setVar(@NonNull Object var, @NonNull String value) {
        Method set = setMethod(var.getClass());
        if (set == null) {
            return false;
        }
        try {
            set.invoke(var, value);
            return true;
        } catch (Throwable t) {
            AodLog.w("backscreen: set var failed: " + t);
            return false;
        }
    }

    @Nullable
    private static Method setMethod(@NonNull Class<?> cls) {
        Method fallback = null;
        for (Method method : cls.getMethods()) {
            if (!"set".equals(method.getName())
                    || method.getParameterTypes().length != 1) {
                continue;
            }
            Class<?> param = method.getParameterTypes()[0];
            if (param == Object.class) {
                return method;
            }
            if (param == String.class || param == CharSequence.class) {
                fallback = method;
            }
        }
        return fallback;
    }

    private static void requestUpdate(@Nullable Object element) {
        if (element == null) {
            return;
        }
        try {
            Method request = element.getClass().getMethod("requestUpdate");
            request.invoke(element);
            return;
        } catch (Throwable ignored) {
            // 退回到 root.requestUpdate()
        }
        try {
            Method getRoot = element.getClass().getMethod("getRoot");
            Object root = getRoot.invoke(element);
            if (root != null) {
                Method request = root.getClass().getMethod("requestUpdate");
                request.invoke(root);
            }
        } catch (Throwable ignored) {
            // 没有 requestUpdate 的卡片版本：只能等它自己刷新。
        }
    }

    @Nullable
    private static Context currentContext() {
        Context captured = ModuleReporter.capturedContext();
        if (captured != null) {
            return captured;
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getDeclaredMethod("currentApplication").invoke(null);
            return app instanceof Context ? (Context) app : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void maybeReport() {
        long now = System.currentTimeMillis();
        if (now - mLastReportAt < STATUS_GAP_MS) {
            return;
        }
        mLastReportAt = now;
        mReporter.reportBackscreen(true, mDetail);
    }
}
