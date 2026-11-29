package cn.qxfly.aod;

import android.os.Bundle;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;

/**
 * 路线 A 的「自动开场 / 自动收场」：播放音乐时让背屏**自动弹出系统音乐卡**，
 * 停止后自动收回，用户不用自己在背屏上翻到卡片页。
 *
 * <p>背屏的音乐卡由 smart assistant 的管理器管理。本机（HyperOS 4.0，
 * `com.xiaomi.subscreencenter` RELEASE-1.0.2609231642）：
 *
 * <ul>
 *   <li>管理器类 **{@code U1.r0}** —— 注意反编译工具会把这种 1~2 字符的混淆名
 *       显示成 {@code U1.C0124r0}，dex 里真实名字是 {@code U1.r0}，反射必须用后者；</li>
 *   <li>单例挂在 **{@code U1.p0}** 的静态字段里（jadx 显示为
 *       {@code AbstractC0121p0.f2797a}，构造时 {@code new-instance LU1/r0}）；</li>
 *   <li>{@code g(String pkg, Bundle media)}：创建 / 切换成该应用的音乐卡并把
 *       {@code force_popup} 传给 launcher（日志「New music widget will trigger popup」）；</li>
 *   <li>{@code h()}：移除音乐卡并清缓存（日志「Cleared music data cache when removing widget」）。</li>
 * </ul>
 *
 * <p>系统自己的触发源是该进程里的 {@code SmartAssistantNotificationListenerService}：
 * 媒体通知带 {@code miui.rear.param} 时才会走到上面两个方法。本机
 * {@code enabled_notification_listeners} 里并没有背屏（只有另外两个应用），
 * 所以「等系统自己弹」永远不会发生 —— 这里直接调这两个方法，效果等价于
 * 「系统收到了一条音乐通知」。
 *
 * <p><b>怎么拿单例</b>：不去读 {@code U1.p0} 的静态字段（在 package-ready 阶段
 * 强制初始化那个类可能让它拿不到 Application 而崩，整个背屏就废了），
 * 而是 hook 管理器的构造函数，等系统自己创建单例时把 {@code this} 抓下来。
 * 若注入时机太晚、实例已存在，则等 Application 起来（>5s）后再读静态字段兜底。
 *
 * <p>另有两处辅助 hook：
 * <ul>
 *   <li>{@code m2.a#c(String)} / {@code #b()}：音乐应用白名单
 *       （MiBackscreen 也是 hook 这两个方法）。万一通知监听被打开，
 *       系统自己的创建流程也能认我们的播放器；</li>
 *   <li>{@code MusicController#getMusicPackageList()}：MAML 只用白名单里的包去
 *       绑定 MediaSession，不补进去卡片会没有歌名/封面。</li>
 * </ul>
 *
 * <p>全部是混淆名/内部名，换版本可能失效：解析不到就只记日志、静默降级 ——
 * 卡片仍可在背屏上手动打开，路线 A 的歌词照常写入。
 */
final class BackscreenCardAuto {

    /** 管理器类的候选名（真实名优先，jadx 显示名只作兜底）。 */
    @NonNull
    private static final String[] MANAGER_CLASSES = {
            "U1.r0", "U1.C0124r0",
    };
    /** 持有单例的类的候选名（真实名优先）。 */
    @NonNull
    private static final String[] HOLDER_CLASSES = {
            "U1.p0", "U1.AbstractC0121p0",
    };
    /** 音乐应用白名单：m2.a（这个包名没被混淆）。 */
    private static final String WHITELIST_CLASS = "m2.a";
    /** MAML 音乐控制器（名字稳定，不走混淆）。 */
    private static final String MUSIC_CONTROLLER_CLASS =
            "com.miui.maml.elements.MusicController";
    /** 背屏「智能助理面板」的 View：类名未被混淆，用它来把排队中的弹卡 op 立刻执行。 */
    private static final String PANEL_CLASS =
            "com.xiaomi.subscreencenter.SmartAssistantPanel";

    /** 合成 bundle 的 notificationKey 前缀，便于在系统日志里辨认。 */
    private static final String KEY_PREFIX = "qxfly:";
    /** 等 Application 起来的宽限期：过了才敢读单例静态字段。 */
    private static final long MANAGER_FALLBACK_MS = 5000L;

    @Nullable
    private volatile Object mManager;
    @Nullable
    private volatile Method mCreate;
    @Nullable
    private volatile Method mDismiss;
    @Nullable
    private volatile ClassLoader mLoader;
    private volatile long mInstallAt;

    /** 智能助理面板实例（launcher 里的 View）与它的 setAssistantVisibleImpl(boolean)。 */
    @Nullable
    private volatile java.lang.ref.WeakReference<Object> mPanelRef;
    @Nullable
    private volatile Method mSetAssistantVisible;
    /** 面板的 {@code N(int)}：state 置 0 时排空弹卡队列（类名未混淆，方法名直接用）。 */
    @Nullable
    private volatile Method mDrainQueue;
    @Nullable
    private volatile android.hardware.display.DisplayManager mDisplayManager;
    private volatile boolean mPanelShown;

    /** 当前播放器包名：由 {@link BackscreenBridge} 每轮从 provider 更新。 */
    @Nullable
    private volatile String mPackage;
    /** 白名单 hook 是否生效（只影响系统自己创建卡片的流程）。 */
    private volatile boolean mGateHooked;

    private volatile boolean mShown;
    @Nullable
    private volatile String mShownPackage;
    private volatile boolean mWarnedMissing;
    /** 「拿不到播放器包名」日志的限流时间戳。 */
    private volatile long mLastNoPkgLogAt;

    // ── 安装 ────────────────────────────────────────────────────────

    void install(@NonNull XposedInterface xp, @NonNull ClassLoader loader) {
        mLoader = loader;
        mInstallAt = SystemClock.elapsedRealtime();
        resolveManager(xp, loader);
        hookMusicPackages(xp, loader);
        hookWhitelist(xp, loader);
        hookPanel(xp, loader);
    }

    /**
     * 抓住「智能助理面板」并解析 {@code setAssistantVisibleImpl(boolean)}。
     *
     * <p>系统把弹卡请求放进面板的 op 队列（日志里的 {@code enqueueOp}），只有面板
     * 回到 state 0 时才执行；而面板在背屏熄灭时一直停在非 0 状态，所以请求会一直排队。
     * {@code setAssistantVisibleImpl(true)} 内部正好是 {@code N(0)}（排空队列），
     * 背屏点亮时调一下就能立刻把卡片画出来。
     */
    private void hookPanel(@NonNull XposedInterface xp, @NonNull ClassLoader loader) {
        Class<?> cls;
        try {
            cls = Class.forName(PANEL_CLASS, true, loader);
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: " + PANEL_CLASS + " not found: " + t);
            return;
        }
        try {
            Method visible = cls.getMethod("setAssistantVisibleImpl", boolean.class);
            visible.setAccessible(true);
            mSetAssistantVisible = visible;
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: setAssistantVisibleImpl not found: " + t);
        }
        try {
            Method drain = cls.getDeclaredMethod("N", int.class);
            drain.setAccessible(true);
            mDrainQueue = drain;
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: N(int) not found: " + t);
        }
        int hooked = 0;
        for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
            try {
                AodLyricModule.buildHook(xp, ctor, "aodlyric-back-panel-" + hooked)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            onPanel(chain.getThisObject());
                            return result;
                        });
                hooked++;
            } catch (Throwable t) {
                AodLog.w("backscreen card auto: panel ctor hook failed: " + t);
            }
        }
        AodLog.i("backscreen card auto: panel=" + cls.getName()
                + " ctors hooked=" + hooked
                + " visible=" + (mSetAssistantVisible != null)
                + " drain=" + (mDrainQueue != null));
    }

    private void onPanel(@Nullable Object panel) {
        if (panel == null) {
            return;
        }
        mPanelRef = new java.lang.ref.WeakReference<>(panel);
        AodLog.i("backscreen card auto: assistant panel captured");
    }

    /** 背屏是否处于点亮状态（DOZE / DOZE_SUSPEND / OFF 都不算）。 */
    boolean rearDisplayOn() {
        android.hardware.display.DisplayManager dm = mDisplayManager;
        if (dm == null) {
            android.content.Context context = ModuleReporter.capturedContext();
            if (context == null) {
                return false;
            }
            dm = (android.hardware.display.DisplayManager)
                    context.getSystemService(android.content.Context.DISPLAY_SERVICE);
            if (dm == null) {
                return false;
            }
            mDisplayManager = dm;
        }
        try {
            android.view.Display display = dm.getDisplay(1);
            return display != null
                    && display.getState() == android.view.Display.STATE_ON;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 让面板立刻执行排队中的弹卡请求。必须在主线程调用。
     *
     * <p>不按背屏亮/灭来门控：背屏熄灭时也把卡片建出来（此时不可见但已实例化），
     * 等屏幕点亮时卡片已经就位，不用再等一轮创建。
     */
    private void ensurePanelVisible() {
        if (mPanelShown) {
            return;
        }
        java.lang.ref.WeakReference<Object> ref = mPanelRef;
        Object panel = ref == null ? null : ref.get();
        if (panel == null) {
            return;
        }
        // 优先直接调面板的 N(0)：它的作用就是把 op 队列排空（执行排队中的弹卡）。
        Method drain = mDrainQueue;
        if (drain != null) {
            try {
                drain.invoke(panel, 0);
                mPanelShown = true;
                AodLog.i("backscreen card auto: assistant panel drained (state->0)");
                return;
            } catch (Throwable t) {
                AodLog.w("backscreen card auto: drain failed: "
                        + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
        Method visible = mSetAssistantVisible;
        if (visible == null) {
            return;
        }
        try {
            visible.invoke(panel, true);
            mPanelShown = true;
            AodLog.i("backscreen card auto: assistant panel shown");
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: show panel failed: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    /** 背屏刚点亮时由桥调用（主线程）：把之前排队的那次弹卡立刻执行掉。 */
    void onRearDisplayOn() {
        // 屏幕熄灭期间面板可能已被系统收起，允许再弹一次。
        mPanelShown = false;
        if (mShown) {
            ensurePanelVisible();
        }
    }

    private void resolveManager(@NonNull XposedInterface xp, @NonNull ClassLoader loader) {
        Class<?> managerClass = loadFirst(loader, MANAGER_CLASSES, false);
        if (managerClass == null) {
            AodLog.w("backscreen card auto unavailable: manager class not found in "
                    + java.util.Arrays.toString(MANAGER_CLASSES));
            return;
        }
        Method create = null;
        Method dismiss = null;
        for (Method method : managerClass.getDeclaredMethods()) {
            if (method.getReturnType() != void.class) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length == 2 && params[0] == String.class
                    && params[1] == Bundle.class) {
                create = method;          // g(String, Bundle)
            } else if (params.length == 0 && "h".equals(method.getName())) {
                dismiss = method;         // h()
            }
        }
        if (create == null || dismiss == null) {
            AodLog.w("backscreen card auto unavailable on " + managerClass.getName()
                    + ": methods missing create=" + (create != null)
                    + " dismiss=" + (dismiss != null));
            return;
        }
        create.setAccessible(true);
        dismiss.setAccessible(true);
        mCreate = create;
        mDismiss = dismiss;

        // 主路径：hook 构造函数，系统创建单例时抓 this（不提前初始化任何类）。
        int hooked = 0;
        for (Constructor<?> ctor : managerClass.getDeclaredConstructors()) {
            try {
                AodLyricModule.buildHook(xp, ctor, "aodlyric-back-mgr-ctor-" + hooked)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            onManager(chain.getThisObject());
                            return result;
                        });
                hooked++;
            } catch (Throwable t) {
                AodLog.w("backscreen card auto: manager ctor hook failed: " + t);
            }
        }
        AodLog.i("backscreen card auto: manager=" + managerClass.getName()
                + " create=" + create.getName() + " dismiss=" + dismiss.getName()
                + " ctors hooked=" + hooked);
    }

    /** 拿到（或抓到）管理器实例后调用；重复调用只记第一次。 */
    private void onManager(@Nullable Object manager) {
        if (manager == null || mManager != null) {
            return;
        }
        mManager = manager;
        AodLog.i("backscreen card auto ready: " + manager.getClass().getName());
    }

    /**
     * 兜底：注入太晚、单例已经建好时，等 Application 起来后再读静态字段。
     * 读静态字段会触发类初始化，所以必须过了宽限期才敢做。
     */
    private void ensureManager() {
        if (mManager != null) {
            return;
        }
        if (SystemClock.elapsedRealtime() - mInstallAt < MANAGER_FALLBACK_MS) {
            return;
        }
        ClassLoader loader = mLoader;
        if (loader == null) {
            return;
        }
        for (String name : HOLDER_CLASSES) {
            try {
                Class<?> holder = Class.forName(name, true, loader);
                for (Field field : holder.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())
                            || !Modifier.isFinal(field.getModifiers())
                            || field.getType().isPrimitive()) {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(null);
                    if (value != null && value.getClass().getName()
                            .equals(mCreateOwner())) {
                        onManager(value);
                        return;
                    }
                }
            } catch (Throwable ignored) {
                // 换下一个候选类。
            }
        }
        if (!mWarnedMissing) {
            mWarnedMissing = true;
            AodLog.w("backscreen card auto: manager instance still missing");
        }
    }

    @NonNull
    private String mCreateOwner() {
        Method create = mCreate;
        return create == null ? "" : create.getDeclaringClass().getName();
    }

    @Nullable
    private static Class<?> loadFirst(@NonNull ClassLoader loader,
                                      @NonNull String[] names, boolean initialize) {
        for (String name : names) {
            try {
                return Class.forName(name, initialize, loader);
            } catch (Throwable ignored) {
                // 换下一个候选。
            }
        }
        return null;
    }

    /**
     * MAML 只绑定白名单里的包。返回「原列表 + 当前包」，否则卡片拿不到
     * MediaSession（没有歌名、没有播放状态，只剩我们写进去的歌词）。
     */
    private void hookMusicPackages(@NonNull XposedInterface xp,
                                   @NonNull ClassLoader loader) {
        try {
            Class<?> cls = Class.forName(MUSIC_CONTROLLER_CLASS, true, loader);
            Method get = cls.getDeclaredMethod("getMusicPackageList");
            AodLyricModule.buildHook(xp, get, "aodlyric-back-music-pkgs")
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        List<Object> out = new ArrayList<>();
                        if (result instanceof List) {
                            for (Object item : (List<?>) result) {
                                out.add(item);
                            }
                        }
                        String pkg = mPackage;
                        if (pkg != null && !pkg.isEmpty() && !out.contains(pkg)) {
                            out.add(pkg);
                        }
                        return out;
                    });
            AodLog.i("backscreen card auto: hooked MusicController#getMusicPackageList");
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: music package list hook failed: " + t);
        }
    }

    /** 音乐应用白名单（MiBackscreen 的同一个 hook 点，作为兜底）。 */
    private void hookWhitelist(@NonNull XposedInterface xp,
                               @NonNull ClassLoader loader) {
        Class<?> cls;
        try {
            cls = Class.forName(WHITELIST_CLASS, true, loader);
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: " + WHITELIST_CLASS
                    + " not found, whitelist hook skipped");
            return;
        }
        int hooked = 0;
        for (Method method : cls.getDeclaredMethods()) {
            if (!Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            try {
                if (method.getReturnType() == boolean.class
                        && params.length == 1 && params[0] == String.class) {
                    // c(String)：这个包算不算「音乐应用」。
                    AodLyricModule.buildHook(xp, method,
                            "aodlyric-back-music-gate-" + method.getName())
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                if (Boolean.TRUE.equals(result)) {
                                    return Boolean.TRUE;
                                }
                                Object arg = chain.getArgs().isEmpty()
                                        ? null : chain.getArgs().get(0);
                                String pkg = mPackage;
                                if (pkg != null && pkg.equals(arg)) {
                                    return Boolean.TRUE;
                                }
                                return result;
                            });
                    hooked++;
                } else if (method.getReturnType() == HashSet.class
                        && params.length == 0) {
                    // b()：白名单包集合（初始化 MAML 的 music package list）。
                    AodLyricModule.buildHook(xp, method,
                            "aodlyric-back-music-set-" + method.getName())
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                Set<Object> out = new HashSet<>();
                                if (result instanceof HashSet) {
                                    out.addAll((HashSet<?>) result);
                                }
                                String pkg = mPackage;
                                if (pkg != null && !pkg.isEmpty()) {
                                    out.add(pkg);
                                }
                                return out;
                            });
                    hooked++;
                }
            } catch (Throwable t) {
                AodLog.w("backscreen card auto: whitelist hook "
                        + method.getName() + " failed: " + t);
            }
        }
        mGateHooked = hooked > 0;
        if (hooked == 0) {
            AodLog.w("backscreen card auto: no whitelist method matched");
        }
    }

    // ── 状态 ────────────────────────────────────────────────────────

    /** 由桥每轮调用：更新当前播放器包名（也喂给两个 hook）。 */
    void setPackage(@Nullable String pkg) {
        mPackage = pkg == null || pkg.isEmpty() ? null : pkg;
    }

    boolean shown() {
        return mShown;
    }

    boolean gateHooked() {
        return mGateHooked;
    }

    // ── 弹出 / 收回 ─────────────────────────────────────────────────

    /**
     * 播放开始时调用（主线程）：没有卡片就让系统建一张并弹出来。
     * 已经是我们建的那张就不重复调用，避免每 600ms 刷系统日志。
     */
    void show(@Nullable String pkg, @Nullable String title, @Nullable String artist) {
        if (pkg == null || pkg.isEmpty()) {
            // 不要静默：拿不到播放器包名时卡片永远建不出来，
            // 这条日志是排查「卡片不出现」的唯一线索（限流 1 次/30s）。
            long now = SystemClock.elapsedRealtime();
            if (now - mLastNoPkgLogAt > 30000L) {
                mLastNoPkgLogAt = now;
                AodLog.w("backscreen card auto: no player package, card not created");
            }
            return;
        }
        if (mManager == null) {
            ensureManager();
        }
        Method create = mCreate;
        Object manager = mManager;
        if (create == null || manager == null) {
            return;
        }
        if (mShown && pkg.equals(mShownPackage)) {
            return;
        }
        Bundle media = new Bundle();
        media.putString("packageName", pkg);
        media.putBoolean("isPlaying", true);
        media.putBoolean("active", true);
        media.putString("notificationKey", KEY_PREFIX + pkg);
        if (title != null && !title.isEmpty()) {
            media.putString("title", title);
            media.putString("track", title);
        }
        if (artist != null && !artist.isEmpty()) {
            media.putString("artist", artist);
        }
        try {
            create.invoke(manager, pkg, media);
            mShown = true;
            mShownPackage = pkg;
            AodLog.i("backscreen card auto: showing music card for " + pkg);
            // 背屏亮着的话，顺手把排队中的弹卡请求立刻执行掉。
            ensurePanelVisible();
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: create failed: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    /** 播放结束 / 关闭开关时调用（主线程）：把我们弹出来的卡片收回。 */
    void dismiss() {
        dismiss(false);
    }

    /**
     * 收回卡片。
     *
     * @param force true 时不管 {@code mShown} 都调一次 {@code h()}：切到自绘浮层、
     *              关闭总开关这类场景必须把残留的卡片清掉，否则会出现「卡片 + 浮层」
     *              两份歌词叠在一起。系统里没有卡片时 {@code h()} 本身是空操作。
     */
    void dismiss(boolean force) {
        Method dismiss = mDismiss;
        Object manager = mManager;
        if (dismiss == null || manager == null || (!mShown && !force)) {
            return;
        }
        mShown = false;
        mPanelShown = false;
        String pkg = mShownPackage;
        mShownPackage = null;
        try {
            dismiss.invoke(manager);
            AodLog.i("backscreen card auto: music card dismissed"
                    + (pkg == null ? "" : " (" + pkg + ")"));
        } catch (Throwable t) {
            AodLog.w("backscreen card auto: dismiss failed: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    /**
     * 忘掉「已经弹过」的状态：下一次 {@link #show} 会重新调 {@code g()}。
     *
     * <p>系统在暂停超时后会自己把卡片删掉，而我们的 {@code mShown} 仍是 true，
     * 于是恢复播放时 {@code show()} 直接 return —— 表现就是「浮层切音乐卡有时不成功」。
     * 播放状态由停转播、或路线切回音乐卡时调这个，保证卡片一定会被重建。
     */
    void reset() {
        mShown = false;
        mShownPackage = null;
        mPanelShown = false;
    }
}