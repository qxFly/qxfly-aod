package cn.qxfly.aod;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 路线 B：背屏自绘歌词浮层。
 *
 * <p>在副屏（妙享背屏，display 1）上放一个透明窗口，文字交给
 * {@link LyricTextView} 绘制——与息屏歌词**同一套渲染代码**
 * （{@link LyricRender}），所以字体、颜色、描边、背景底衬、方向都与息屏一致，
 * 息屏那边改了这边自动跟上；设置值则各存一份（{@link BackscreenConfig}）。
 *
 * <p><b>内容区限制</b>：正常窗口只能覆盖应用内容区（本机实测
 * {@code frame=[296,0][976,596]}，摄像头占位那 296px 在窗口之外，画不到）。
 * 打开 {@link BackscreenConfig#fullScreen}（或沉浸模式）时，窗口横向扩展到
 * {@code -contentLeft} 起、宽度取整个背屏，这样黑色底衬与文字都能覆盖到
 * 摄像头区域；歌词仍然按可见内容区居中，避免被摄像头挡住。
 *
 * <p><b>为什么不用 {@code Presentation}</b>：它的窗口类型
 * {@code TYPE_PRESENTATION}（2037）被 HyperOS 4 的 WMS 直接拒绝
 * （{@code Attempted to add presentation window to a non-suitable display}）。
 * 背屏进程持有 {@code INTERNAL_SYSTEM_WINDOW}，所以按
 * {@code TYPE_DISPLAY_OVERLAY}(2026) → {@code TYPE_SYSTEM_OVERLAY}(2006) →
 * {@code TYPE_SYSTEM_ALERT}(2003) → {@code TYPE_APPLICATION_OVERLAY}(2038)
 * 依次尝试。
 *
 * <p>所有方法都必须在主线程调用（由 {@link BackscreenBridge} 负责 post）。
 */
final class BackscreenOverlay {

    /** {@code TYPE_DISPLAY_OVERLAY} 是 @hide 常量，公开 SDK 里没有，写成字面量。 */
    private static final int TYPE_DISPLAY_OVERLAY = 2026;

    /** 候选窗口类型，按优先级依次尝试，第一个成功的会被记住。 */
    private static final int[] TYPES = {
            TYPE_DISPLAY_OVERLAY,
            WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY,
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    };

    @Nullable
    private WindowManager mWm;
    @Nullable
    private FrameLayout mRoot;
    @Nullable
    private LyricTextView mLyric;
    @Nullable
    private android.widget.TextView mSub;
    private int mType;
    private long mLastFailureAt;
    /** 窗口当前是否铺满整个背屏（用于判断要不要重建窗口）。 */
    private boolean mWindowFull;
    /** 窗口是否按沉浸模式建（黑底不透明）。 */
    private boolean mImmersive;
    /** 背屏可见内容区左侧被摄像头占掉的宽度（px）。 */
    private int mContentLeft;
    private int mScreenWidth;
    private int mScreenHeight;

    /** 显示或更新浮层；line 为空时自动隐藏。 */
    void update(@NonNull Context context, @NonNull BackscreenConfig cfg,
                @Nullable String line, @Nullable String sub) {
        if (line == null || line.isEmpty()) {
            hide();
            return;
        }
        // 副屏被移除 / 窗口被系统回收后 isAttachedToWindow 会变 false。
        if (mRoot != null && !mRoot.isAttachedToWindow()) {
            AodLog.w("backscreen overlay lost its window, recreating");
            hide();
        }
        // 沉浸时黑底必须铺满整个背屏；解除限制只决定歌词能不能越过内容区。
        // 所以「窗口是否整屏」= 沉浸 || 解除限制。
        boolean wantWindowFull = cfg.immersive || cfg.fullScreen;
        if (mRoot != null && (wantWindowFull != mWindowFull || cfg.immersive != mImmersive)) {
            // 黑底范围 / 窗口格式刚变化：必须重建。
            hide();
        }
        if (mRoot == null) {
            if (!show(context, cfg)) {
                return;
            }
        }
        applyContent(cfg, line, sub);
    }

    void hide() {
        WindowManager wm = mWm;
        FrameLayout root = mRoot;
        int type = mType;
        mWm = null;
        mRoot = null;
        mLyric = null;
        mSub = null;
        mType = 0;
        mWindowFull = false;
        mImmersive = false;
        if (wm != null && root != null) {
            try {
                wm.removeViewImmediate(root);
                AodLog.i("backscreen overlay removed (type=" + type + ")");
            } catch (Throwable t) {
                // 副屏已被移除 / 窗口已不在：忽略。
                AodLog.w("backscreen overlay remove failed: " + t);
            }
        }
    }

    private boolean show(@NonNull Context context, @NonNull BackscreenConfig cfg) {
        long now = SystemClock.elapsedRealtime();
        // 失败后 5s 内不重试：副屏未就绪时避免每 600ms 刷一条异常日志。
        if (now - mLastFailureAt < 5000L) {
            return false;
        }
        Display display = pickDisplay(context);
        if (display == null) {
            mLastFailureAt = now;
            AodLog.w("backscreen overlay: no secondary display found");
            return false;
        }
        Context displayContext;
        try {
            displayContext = context.createDisplayContext(display);
        } catch (Throwable t) {
            displayContext = context;
        }
        WindowManager wm = (WindowManager) displayContext
                .getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            mLastFailureAt = now;
            AodLog.w("backscreen overlay: no WindowManager for display "
                    + display.getDisplayId());
            return false;
        }
        Point size = new Point();
        try {
            display.getRealSize(size);
        } catch (Throwable t) {
            display.getSize(size);
        }
        mScreenWidth = size.x;
        mScreenHeight = size.y;
        // 摄像头那一列在系统里是 DisplayCutout（本机左 inset = 296px），
        // 窗口默认会被它裁掉——这就是「黑底盖不到摄像头区域」的真正原因。
        // 这里取到真实的安全区偏移，供歌词定位使用；窗口本身会显式穿过 cutout。
        int cutLeft = 0;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.view.DisplayCutout cutout = display.getCutout();
                if (cutout != null) {
                    cutLeft = cutout.getSafeInsetLeft();
                }
            }
        } catch (Throwable ignored) {
            // 取不到就退回下面的宽度差推断。
        }
        if (cutLeft <= 0) {
            int contentWidth = mScreenWidth;
            try {
                android.graphics.Point app = new android.graphics.Point();
                display.getSize(app);
                if (app.x > 0 && app.x < mScreenWidth) {
                    contentWidth = app.x;
                }
            } catch (Throwable ignored) {
                // 保持整屏宽度。
            }
            cutLeft = Math.max(0, mScreenWidth - contentWidth);
        }
        mContentLeft = Math.max(0, cutLeft);
        // 沉浸：黑底铺满整个背屏（不论是否解除限制）；解除限制：窗口也要整屏。
        mWindowFull = cfg.immersive || cfg.fullScreen;
        mImmersive = cfg.immersive;

        for (int type : TYPES) {
            FrameLayout root = buildRoot(displayContext, cfg);
            root.setBackgroundColor(cfg.immersive ? 0xFF000000 : 0x00000000);
            try {
                wm.addView(root, params(type, cfg));
                mWm = wm;
                mRoot = root;
                mType = type;
                AodLog.i("backscreen overlay shown on display " + display.getDisplayId()
                        + " (" + display.getName() + ") type=" + type
                        + " full=" + cfg.fullScreen + " screen=" + mScreenWidth + "x"
                        + mScreenHeight + " cutoutLeft=" + mContentLeft);
                return true;
            } catch (Throwable t) {
                AodLog.w("backscreen overlay type=" + type + " failed: "
                        + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
        mLastFailureAt = now;
        return false;
    }

    /** 容器：主歌词（LyricTextView，与息屏同一套渲染）+ 可选的翻译/下一句。 */
    @NonNull
    private FrameLayout buildRoot(@NonNull Context context, @NonNull BackscreenConfig cfg) {
        FrameLayout root = new FrameLayout(context);
        LyricTextView lyric = new LyricTextView(context);
        lyric.setIncludeFontPadding(false);
        lyric.setLineSpacing(0f, 1.08f);
        lyric.setSingleLine(false);
        root.addView(lyric, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL));

        android.widget.TextView sub = new android.widget.TextView(context);
        sub.setIncludeFontPadding(false);
        root.addView(sub, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        mSub = sub;
        mLyric = lyric;
        return root;
    }

    /** 把当前歌词与样式画到已有窗口上。 */
    private void applyContent(@NonNull BackscreenConfig cfg,
                              @NonNull String line, @Nullable String sub) {
        LyricTextView lyric = mLyric;
        FrameLayout root = mRoot;
        if (lyric == null || root == null) {
            return;
        }
        float density = lyric.getResources().getDisplayMetrics().density;
        LyricRender.TextStyle style = LyricRender.styleOf(cfg, density);
        style.align = 0;
        LyricRender.applyToText(lyric, style);

        boolean withSub = cfg.showSub && sub != null && !sub.isEmpty();
        lyric.setText(line);
        lyric.setShadowLayer(0f, 0f, 0f, 0x00000000);

        // 两个开关互相独立：
        //  - 沉浸（cfg.immersive）：整块黑底，铺满整个窗口（窗口已穿透 cutout）；
        //  - 解除限制（cfg.fullScreen）：歌词能不能越过摄像头那一列。
        // 没开沉浸时，窗口保持透明，只画圆角底衬。
        boolean black = cfg.immersive;
        root.setBackgroundColor(black ? 0xFF000000 : 0x00000000);

        int pad = Math.round(Math.max(12f, cfg.textSizeSp * density * 0.6f));
        // 窗口现在从 x=0 铺到整屏宽，可用的「内容区」是 [cutoutLeft, 屏宽]，
        // 所以只在左边让出 cutout 那一列，右边正常留 pad。之前两侧都让，
        // 等于把歌词又挤掉了一半宽度（表现为「全挤在一起」）。
        int leftPad = (cfg.fullScreen ? 0 : mContentLeft) + pad;
        int rightPad = pad;
        int bottomPad = withSub ? Math.round(cfg.textSizeSp * density * 2.2f) : pad;
        lyric.setPadding(leftPad, pad, rightPad, bottomPad);

        android.widget.TextView subView = mSub;
        if (subView != null) {
            subView.setVisibility(withSub ? android.view.View.VISIBLE : android.view.View.GONE);
            if (withSub) {
                subView.setText(sub);
                subView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                        Math.max(10f, cfg.textSizeSp * 0.62f));
                subView.setTextColor((cfg.textColor & 0x00FFFFFF) | 0xCC000000);
                subView.setTypeface(style.typeface);
                subView.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                subView.setPadding(leftPad, 0, rightPad, pad);
            }
        }
        // 位置：按上/中/下调整主行重力。
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) lyric.getLayoutParams();
        lp.gravity = switch (cfg.position) {
            case StateKeys.BACK_POS_TOP -> Gravity.TOP;
            case StateKeys.BACK_POS_BOTTOM -> Gravity.BOTTOM;
            default -> Gravity.CENTER_VERTICAL;
        };
        if (lp.gravity == Gravity.BOTTOM && withSub && subView != null) {
            // 副行占住底部，主行往上让一点。
            lp.bottomMargin = Math.round(cfg.textSizeSp * density * 1.8f);
        } else {
            lp.bottomMargin = 0;
        }
        lyric.setLayoutParams(lp);
    }

    @NonNull
    private WindowManager.LayoutParams params(int type, @NonNull BackscreenConfig cfg) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                // 透明 + 不拦截触摸：浮层只负责画字，底下的卡片/手势继续工作。
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("qxfly-backscreen-lyric");
        // 背屏的摄像头列是一个 DisplayCutout（本机左 inset 296px）。不清掉 inset 的话，
        // 窗口会被裁到内容区，黑底永远盖不到摄像头那一条——「解除内容区域限制」也就形同虚设。
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            try {
                lp.setFitInsetsTypes(0);
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } catch (Throwable t) {
                AodLog.w("backscreen overlay: cutout flags failed: " + t);
            }
        }
        if (cfg.immersive) {
            // 沉浸：黑底不透明。窗口本身多大就黑多大——没解除限制时黑底只在内容区，
            // 解除限制时（上面已把窗口铺满）黑底覆盖整个背屏。
            lp.format = PixelFormat.OPAQUE;
            lp.alpha = 1f;
        }
        return lp;
    }

    /**
     * 选副屏：优先「presentation display + 横向」，也就是妙享背屏；
     * 找不到时退回任意非默认的横向/演示屏。主屏永远排除。
     */
    @Nullable
    private static Display pickDisplay(@NonNull Context context) {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) {
            return null;
        }
        Display fallback = null;
        for (Display d : dm.getDisplays()) {
            if (d.getDisplayId() == Display.DEFAULT_DISPLAY) {
                continue;
            }
            Point size = new Point();
            try {
                d.getSize(size);
            } catch (Throwable t) {
                continue;
            }
            boolean landscape = size.x > size.y;
            boolean presentation = (d.getFlags() & Display.FLAG_PRESENTATION) != 0;
            if (presentation && landscape) {
                return d;
            }
            if (fallback == null && (presentation || landscape)) {
                fallback = d;
            }
        }
        return fallback;
    }
}