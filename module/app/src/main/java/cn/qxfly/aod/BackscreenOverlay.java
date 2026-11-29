package cn.qxfly.aod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 路线 B：背屏自绘歌词浮层。
 *
 * <p>在副屏（妙享背屏，display 1）上放一个**全屏透明**窗口，只画歌词本身，
 * 底下的系统音乐卡 / 时钟照常显示。
 *
 * <p><b>为什么不用 {@code Presentation}</b>：它的窗口类型是
 * {@code TYPE_PRESENTATION}（2037），HyperOS 4 的 WMS 会直接拒绝——
 * {@code Attempted to add presentation window to a non-suitable display}，
 * 客户端表现为 {@code InvalidDisplayException}（2026-11-28 实测，背屏进程
 * uid 10213）。虽然背屏 DisplayInfo 明明带 {@code FLAG_TRUSTED |
 * FLAG_PRESENTATION}，HyperOS 仍然把这条路封了。
 *
 * <p><b>改用什么</b>：背屏进程 {@code com.xiaomi.subscreencenter} 被授予了
 * {@code INTERNAL_SYSTEM_WINDOW}（{@code dumpsys package} 实测
 * {@code granted=true}），因此可以直接用「内部系统窗口」类型：
 *
 * <ul>
 *   <li>{@code TYPE_DISPLAY_OVERLAY}（2026）：语义上就是「叠在某个显示上的
 *       浮层」，层级高于应用窗口，首选；</li>
 *   <li>{@code TYPE_SYSTEM_OVERLAY} / {@code TYPE_SYSTEM_ALERT}：老类型，
 *       同样只需要 INTERNAL_SYSTEM_WINDOW，作为备选；</li>
 *   <li>{@code TYPE_APPLICATION_OVERLAY}：需要 SYSTEM_ALERT_WINDOW，
 *       背屏进程没有，放最后碰运气。</li>
 * </ul>
 *
 * <p>窗口通过 {@code context.createDisplayContext(display)} 拿到的
 * {@link WindowManager} 添加，才会落在 display 1 上（用应用自己的
 * WindowManager 会跑到主屏）。所有方法都必须在主线程调用（由
 * {@link BackscreenBridge} 负责 post）。
 */
final class BackscreenOverlay {

    /**
     * {@code WindowManager.LayoutParams.TYPE_DISPLAY_OVERLAY} 是 @hide 常量，
     * 公开 SDK 里没有，只能写字面量 2026（FIRST_SYSTEM_WINDOW + 26）。
     */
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
    private LyricView mView;
    private int mType;
    private long mLastFailureAt;

    /** 显示或更新浮层；line 为空时自动隐藏。 */
    void update(@NonNull Context context, @NonNull BackscreenConfig cfg,
                @Nullable String line, @Nullable String sub) {
        if (line == null || line.isEmpty()) {
            hide();
            return;
        }
        // 副屏被移除 / 窗口被系统回收后 isAttachedToWindow 会变 false，
        // 这里重建，否则会一直往一个死 View 上写字。
        if (mView != null && !mView.isAttachedToWindow()) {
            AodLog.w("backscreen overlay lost its window, recreating");
            hide();
        }
        if (mView == null) {
            if (!show(context)) {
                return;
            }
        }
        LyricView view = mView;
        if (view != null) {
            view.setContent(line, sub, cfg);
        }
    }

    void hide() {
        WindowManager wm = mWm;
        View view = mView;
        int type = mType;
        mWm = null;
        mView = null;
        mType = 0;
        if (wm != null && view != null) {
            try {
                wm.removeViewImmediate(view);
                AodLog.i("backscreen overlay removed (type=" + type + ")");
            } catch (Throwable t) {
                // 副屏已被移除 / 窗口已不在：忽略。
                AodLog.w("backscreen overlay remove failed: " + t);
            }
        }
    }

    private boolean show(@NonNull Context context) {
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
        for (int type : TYPES) {
            LyricView view = new LyricView(displayContext);
            try {
                wm.addView(view, params(type));
                mWm = wm;
                mView = view;
                mType = type;
                AodLog.i("backscreen overlay shown on display "
                        + display.getDisplayId() + " (" + display.getName()
                        + ") type=" + type);
                return true;
            } catch (Throwable t) {
                AodLog.w("backscreen overlay type=" + type + " failed: "
                        + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
        mLastFailureAt = now;
        return false;
    }

    @NonNull
    private static WindowManager.LayoutParams params(int type) {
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

    /** 只画歌词的透明 View：主行 + 翻译/下一句，带轻量圆角底衬。 */
    private static final class LyricView extends View {

        private final TextPaint mMainPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint mSubPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mScrimRect = new RectF();

        private String mLine = "";
        private String mSub = "";
        private float mSizeSp = BackscreenConfig.SIZE_DEFAULT;
        private int mPosition = StateKeys.BACK_POS_CENTER;
        private boolean mShowSub = true;
        private int mTextColor = BackscreenConfig.COLOR_TEXT_DEFAULT;
        private boolean mBgEnabled = true;
        private int mBgColor = BackscreenConfig.COLOR_BG_DEFAULT;
        private int mBgAlphaPercent = BackscreenConfig.ALPHA_DEFAULT;
        private float mBgRadiusDp = BackscreenConfig.RADIUS_DEFAULT;
        private boolean mImmersive;

        LyricView(@NonNull Context context) {
            super(context);
            mMainPaint.setColor(0xFFFFFFFF);
            mMainPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            mMainPaint.setShadowLayer(7f, 0f, 2f, 0xB3000000);
            mSubPaint.setColor(0xCCFFFFFF);
            mSubPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            mSubPaint.setShadowLayer(5f, 0f, 1f, 0xB3000000);
            mScrimPaint.setColor(0x52000000);
        }

        void setContent(@NonNull String line, @Nullable String sub,
                        @NonNull BackscreenConfig cfg) {
            String nextSub = sub == null ? "" : sub;
            boolean changed = !line.equals(mLine)
                    || !nextSub.equals(mSub)
                    || mSizeSp != cfg.textSizeSp
                    || mPosition != cfg.position
                    || mShowSub != cfg.showSub
                    || mTextColor != cfg.textColor
                    || mBgEnabled != cfg.bgEnabled
                    || mBgColor != cfg.bgColor
                    || mBgAlphaPercent != cfg.bgAlphaPercent
                    || mBgRadiusDp != cfg.bgRadiusDp
                    || mImmersive != cfg.immersive;
            mLine = line;
            mSub = nextSub;
            mSizeSp = cfg.textSizeSp;
            mPosition = cfg.position;
            mShowSub = cfg.showSub;
            mTextColor = cfg.textColor;
            mBgEnabled = cfg.bgEnabled;
            mBgColor = cfg.bgColor;
            mBgAlphaPercent = cfg.bgAlphaPercent;
            mBgRadiusDp = cfg.bgRadiusDp;
            mImmersive = cfg.immersive;
            if (changed) {
                invalidate();
            }
        }

        /** 按当前不透明度把 ARGB 颜色压成实际绘制色。 */
        private int withAlpha(int color, int percent) {
            int alpha = Math.round(255f * Math.max(0, Math.min(100, percent)) / 100f);
            return (color & 0x00FFFFFF) | (alpha << 24);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            if (mLine.isEmpty() || getWidth() <= 0 || getHeight() <= 0) {
                return;
            }
            // 文字颜色：主行用设置色，副行按 80% 不透明度。
            mMainPaint.setColor(mTextColor | 0xFF000000);
            mSubPaint.setColor(withAlpha(mTextColor, 80));
            mScrimPaint.setColor(withAlpha(mBgColor, mBgAlphaPercent));

            float scaled = getResources().getDisplayMetrics().scaledDensity;
            float mainPx = mSizeSp * scaled;
            float subPx = mainPx * 0.62f;
            int textWidth = Math.max(1, Math.round(getWidth() * 0.92f));

            Layout main = buildLayout(mLine, mMainPaint, mainPx, textWidth);
            boolean withSub = mShowSub && !mSub.isEmpty();
            Layout sub = withSub ? buildLayout(mSub, mSubPaint, subPx, textWidth) : null;

            float gap = mainPx * 0.30f;
            float blockHeight = main.getHeight()
                    + (sub == null ? 0f : gap + sub.getHeight());
            float margin = getHeight() * 0.08f;
            float top;
            if (mPosition == StateKeys.BACK_POS_TOP) {
                top = margin;
            } else if (mPosition == StateKeys.BACK_POS_BOTTOM) {
                top = getHeight() - margin - blockHeight;
            } else {
                top = (getHeight() - blockHeight) / 2f;
            }
            float left = (getWidth() - textWidth) / 2f;
            float pad = mainPx * 0.42f;

            if (mImmersive) {
                // 沉浸：整屏铺底，只留歌词（卡片/壁纸全部被盖住）。
                canvas.drawRect(0f, 0f, getWidth(), getHeight(), mScrimPaint);
            } else if (mBgEnabled) {
                float radius = mBgRadiusDp
                        * getResources().getDisplayMetrics().density;
                mScrimRect.set(left - pad, top - pad,
                        left + textWidth + pad, top + blockHeight + pad);
                canvas.drawRoundRect(mScrimRect, radius, radius, mScrimPaint);
            }

            canvas.save();
            canvas.translate(left, top);
            main.draw(canvas);
            if (sub != null) {
                canvas.translate(0f, main.getHeight() + gap);
                sub.draw(canvas);
            }
            canvas.restore();
        }

        @NonNull
        private static Layout buildLayout(@NonNull String text, @NonNull TextPaint paint,
                                          float sizePx, int width) {
            paint.setTextSize(sizePx);
            return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setIncludePad(false)
                    .setLineSpacing(0f, 1.08f)
                    .build();
        }
    }
}
