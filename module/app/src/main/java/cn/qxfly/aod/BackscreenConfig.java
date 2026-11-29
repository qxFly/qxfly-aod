package cn.qxfly.aod;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 背屏（妙享背屏）歌词设置。
 *
 * <p>由模块 UI 通过 provider 的 {@link StateKeys#TYPE_BACK} 写入，背屏进程
 * {@code com.xiaomi.subscreencenter} 的 {@link BackscreenBridge} 每次轮询时读取。
 * 字段全部带默认值：旧版本没有这些键时，背屏歌词保持关闭，不影响任何现有行为。
 */
public final class BackscreenConfig {

    /** 路线 A：把歌词写进系统音乐卡（MAML 变量）。 */
    public static final int MODE_CARD = StateKeys.BACK_MODE_CARD;
    /** 路线 B：在背屏上层自绘浮层。 */
    public static final int MODE_OVERLAY = StateKeys.BACK_MODE_OVERLAY;

    public static final float SIZE_MIN = 12f;
    public static final float SIZE_MAX = 40f;
    public static final float SIZE_DEFAULT = 20f;

    public static final float RADIUS_MAX = 48f;
    public static final float RADIUS_DEFAULT = 16f;

    /** 默认文字颜色：纯白。 */
    public static final int COLOR_TEXT_DEFAULT = 0xFFFFFFFF;
    /** 默认底衬颜色：纯黑。 */
    public static final int COLOR_BG_DEFAULT = 0xFF000000;
    /** 默认底衬不透明度（0–100）。 */
    public static final int ALPHA_DEFAULT = 32;

    public final boolean enabled;
    public final int mode;
    public final int position;
    public final float textSizeSp;
    public final boolean showSub;

    /** 浮层文字颜色（ARGB）。 */
    public final int textColor;
    /** 是否画背景底衬。 */
    public final boolean bgEnabled;
    /** 底衬颜色（ARGB，不含 alpha）。 */
    public final int bgColor;
    /** 底衬不透明度 0–100。 */
    public final int bgAlphaPercent;
    /** 底衬圆角（dp）。 */
    public final float bgRadiusDp;
    /** 沉浸歌词：整屏铺底、只留歌词。 */
    public final boolean immersive;

    // ---- 文字样式（与息屏歌词共用一套渲染代码，但值各存一份）----
    /** 字体族名（null = 系统默认，"custom" = 导入的自定义字体）。 */
    @Nullable
    public final String typefaceName;
    /** 字重：0 粗 / 1 正常 / 2 细。 */
    public final int weight;
    /** 是否斜体。 */
    public final boolean italic;
    /** 描边宽度（dp，0 = 无）。 */
    public final float strokeWidth;
    /** 描边颜色（ARGB）。 */
    public final int strokeColor;
    /** 是否铺满整个背屏（忽略内容区限制）。沉浸与它各自独立： */
    public final boolean fullScreen;

    public BackscreenConfig(boolean enabled, int mode, int position,
                            float textSizeSp, boolean showSub) {
        this(enabled, mode, position, textSizeSp, showSub,
                COLOR_TEXT_DEFAULT, true, COLOR_BG_DEFAULT, ALPHA_DEFAULT,
                RADIUS_DEFAULT, false,
                null, 0, false, 0f, 0xFF000000, false);
    }

    public BackscreenConfig(boolean enabled, int mode, int position,
                            float textSizeSp, boolean showSub,
                            int textColor, boolean bgEnabled, int bgColor,
                            int bgAlphaPercent, float bgRadiusDp,
                            boolean immersive,
                            @Nullable String typefaceName, int weight, boolean italic,
                            float strokeWidth, int strokeColor, boolean fullScreen) {
        this.enabled = enabled;
        this.mode = mode == MODE_OVERLAY ? MODE_OVERLAY : MODE_CARD;
        this.position = position < 0 || position > 2
                ? StateKeys.BACK_POS_CENTER : position;
        this.textSizeSp = Math.max(SIZE_MIN, Math.min(SIZE_MAX, textSizeSp));
        this.showSub = showSub;
        this.textColor = textColor | 0xFF000000;
        this.bgEnabled = bgEnabled;
        this.bgColor = bgColor;
        this.bgAlphaPercent = Math.max(0, Math.min(100, bgAlphaPercent));
        this.bgRadiusDp = Math.max(0f, Math.min(RADIUS_MAX, bgRadiusDp));
        this.immersive = immersive;
        this.typefaceName = typefaceName == null || typefaceName.isEmpty()
                ? null : typefaceName;
        this.weight = weight < 0 || weight > 2 ? 1 : weight;
        this.italic = italic;
        this.strokeWidth = LyricStyle.clampStrokeDp(strokeWidth);
        this.strokeColor = strokeColor;
        // 黑底是否覆盖整个背屏：由「沉浸」与「解除内容区域限制」各自决定，互不绑定。
        this.fullScreen = fullScreen;
    }

    /** 底衬实际透明度（0–1）。 */
    public float bgAlpha() {
        return bgAlphaPercent / 100f;
    }

    /** 默认值：关闭，路线 A，居中，20sp，显示翻译/下一句，白字+半透明黑底衬。 */
    @NonNull
    public static BackscreenConfig defaults() {
        return new BackscreenConfig(false, MODE_CARD,
                StateKeys.BACK_POS_CENTER, SIZE_DEFAULT, true);
    }

    /** 从 provider 快照解析；缺失键回落默认值。 */
    @NonNull
    public static BackscreenConfig fromSnapshot(@Nullable Bundle snap) {
        if (snap == null) {
            return defaults();
        }
        boolean enabled = isTrue(snap.getString(StateKeys.BACK_ENABLED));
        int mode = parseInt(snap.getString(StateKeys.BACK_MODE), MODE_CARD);
        int position = parseInt(snap.getString(StateKeys.BACK_POSITION),
                StateKeys.BACK_POS_CENTER);
        float size = parseFloat(snap.getString(StateKeys.BACK_TEXT_SIZE), SIZE_DEFAULT);
        // 缺键时默认显示翻译/下一句；显式写 "0" 才关闭。
        String showSub = snap.getString(StateKeys.BACK_SHOW_SUB);
        boolean sub = showSub == null || isTrue(showSub);
        int textColor = parseColor(snap.getString(StateKeys.BACK_TEXT_COLOR),
                COLOR_TEXT_DEFAULT);
        String bgEnabledRaw = snap.getString(StateKeys.BACK_BG_ENABLED);
        boolean bgEnabled = bgEnabledRaw == null || isTrue(bgEnabledRaw);
        int bgColor = parseColor(snap.getString(StateKeys.BACK_BG_COLOR),
                COLOR_BG_DEFAULT);
        int alpha = parseInt(snap.getString(StateKeys.BACK_BG_ALPHA), ALPHA_DEFAULT);
        float radius = parseFloat(snap.getString(StateKeys.BACK_BG_RADIUS),
                RADIUS_DEFAULT);
        boolean immersive = isTrue(snap.getString(StateKeys.BACK_IMMERSIVE));
        String typeface = snap.getString(StateKeys.BACK_TYPEFACE);
        int weight = parseInt(snap.getString(StateKeys.BACK_WEIGHT), 1);
        boolean italic = isTrue(snap.getString(StateKeys.BACK_ITALIC));
        float strokeWidth = parseFloat(snap.getString(StateKeys.BACK_STROKE_WIDTH), 0f);
        int strokeColor = parseColor(snap.getString(StateKeys.BACK_STROKE_COLOR),
                0xFF000000);
        boolean fullScreen = isTrue(snap.getString(StateKeys.BACK_FULLSCREEN));
        return new BackscreenConfig(enabled, mode, position, size, sub,
                textColor, bgEnabled, bgColor, alpha, radius, immersive,
                typeface, weight, italic, strokeWidth, strokeColor, fullScreen);
    }

    static boolean isTrue(@Nullable String raw) {
        return "1".equals(raw) || "true".equalsIgnoreCase(raw);
    }

    private static int parseInt(@Nullable String raw, int fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static float parseFloat(@Nullable String raw, float fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        try {
            return Float.parseFloat(raw.trim());
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** 解析 "#AARRGGBB" / "AARRGGBB" / "#RRGGBB"；失败回落 fallback。 */
    private static int parseColor(@Nullable String raw, int fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        String value = raw.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        try {
            if (value.length() == 6) {
                return (int) (0xFF000000L | Long.parseLong(value, 16));
            }
            if (value.length() == 8) {
                return (int) Long.parseLong(value, 16);
            }
        } catch (Throwable ignored) {
            // 落到 fallback
        }
        return fallback;
    }
}