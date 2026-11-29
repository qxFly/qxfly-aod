package cn.qxfly.aod;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.widget.TextView;

import androidx.annotation.NonNull;

/**
 * 歌词「外观」的**唯一实现**：字体（复用 {@link LyricStyle} 的类型解析）、
 * 对齐、背景底衬、两行文字/副行的颜色换算。
 *
 * <p>息屏歌词与背屏浮层都调这里，避免两套代码各改各的：
 * <ul>
 *   <li>息屏：{@link AodOverlayController#applyStyle} → {@link #applyToText}；</li>
 *   <li>背屏浮层：{@link BackscreenOverlay} → {@link #styleOf} + {@link #applyToText}。</li>
 * </ul>
 * 样式值分别存储（息屏 {@link LyricStyle}、背屏 {@link BackscreenConfig}），渲染只有这一份。
 * 描边的绘制仍是 {@link LyricTextView} 自己做的（它要把描边层和 TextView 的
 * 排版逐像素重合），但描边参数也由这里的 {@link TextStyle} 统一换算。
 */
final class LyricRender {

    /** 渲染所需的全部样式（与存储格式解耦）。 */
    static final class TextStyle {
        @NonNull
        final android.graphics.Typeface typeface;
        float textSizeSp;
        int textColor;
        /** 0 居中 / 1 左 / 2 右。 */
        int align;
        boolean bgEnabled;
        int bgColor;
        float bgAlpha;
        float bgRadiusDp;
        float strokeWidthPx;
        int strokeColor;

        TextStyle(@NonNull android.graphics.Typeface typeface) {
            this.typeface = typeface;
        }
    }

    private LyricRender() {
    }

    /** 背屏设置 → 渲染样式（字体/字重/斜体/描边/背景语义与息屏一致）。 */
    @NonNull
    static TextStyle styleOf(@NonNull BackscreenConfig cfg, float density) {
        LyricStyle proxy = new LyricStyle();
        proxy.typefaceName = cfg.typefaceName;
        proxy.weight = cfg.weight;
        proxy.italic = cfg.italic;
        proxy.strokeWidth = cfg.strokeWidth;
        proxy.strokeColor = cfg.strokeColor;
        proxy.bgEnabled = cfg.bgEnabled;
        proxy.bgColor = cfg.bgColor;
        proxy.bgAlpha = cfg.bgAlpha();
        proxy.bgRadiusDp = cfg.bgRadiusDp;
        TextStyle style = new TextStyle(proxy.typeface());
        style.textSizeSp = cfg.textSizeSp;
        style.textColor = cfg.textColor;
        style.align = 0; // 背屏固定居中
        style.bgEnabled = cfg.bgEnabled;
        style.bgColor = cfg.bgColor;
        style.bgAlpha = cfg.bgAlpha();
        style.bgRadiusDp = cfg.bgRadiusDp;
        style.strokeWidthPx = cfg.strokeWidth * density;
        style.strokeColor = cfg.strokeColor;
        return style;
    }

    /** 息屏样式 → 渲染样式。 */
    @NonNull
    static TextStyle styleOf(@NonNull LyricStyle style, float density) {
        TextStyle out = new TextStyle(style.typeface());
        out.textSizeSp = style.textSizeSp;
        out.textColor = style.textColor;
        out.align = style.align;
        out.bgEnabled = style.bgEnabled;
        out.bgColor = style.bgColor;
        out.bgAlpha = style.bgAlpha;
        out.bgRadiusDp = style.resolvedBgRadiusDp();
        out.strokeWidthPx = style.resolvedStrokeDp() * density;
        out.strokeColor = style.strokeColor;
        return out;
    }

    /** 把文字样式套到 TextView 上（字体 / 字号 / 颜色 / 对齐 / 描边 / 背景）。 */
    static void applyToText(@NonNull TextView tv, @NonNull TextStyle style) {
        tv.setTextSize(style.textSizeSp);
        tv.setTextColor(style.textColor);
        tv.setTypeface(style.typeface);
        tv.setGravity(switch (style.align) {
            case 1 -> Gravity.CENTER_VERTICAL | Gravity.START;
            case 2 -> Gravity.CENTER_VERTICAL | Gravity.END;
            default -> Gravity.CENTER_HORIZONTAL;
        });
        if (tv instanceof LyricTextView) {
            ((LyricTextView) tv).setStroke(style.strokeWidthPx, style.strokeColor);
            ((LyricTextView) tv).setLyricBackground(
                    style.bgEnabled, style.bgColor, style.bgAlpha, style.bgRadiusDp);
        }
    }

    /** 背景底的包边（相对文字尺寸），与息屏一致。 */
    static int bgPad(@NonNull Paint textPaint) {
        return Math.max(1, Math.round(textPaint.getTextSize() * 0.32f));
    }
}