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

    public final boolean enabled;
    public final int mode;
    public final int position;
    public final float textSizeSp;
    public final boolean showSub;

    public BackscreenConfig(boolean enabled, int mode, int position,
                            float textSizeSp, boolean showSub) {
        this.enabled = enabled;
        this.mode = mode == MODE_OVERLAY ? MODE_OVERLAY : MODE_CARD;
        this.position = position < 0 || position > 2
                ? StateKeys.BACK_POS_CENTER : position;
        this.textSizeSp = Math.max(SIZE_MIN, Math.min(SIZE_MAX, textSizeSp));
        this.showSub = showSub;
    }

    /** 默认值：关闭，路线 A，居中，20sp，显示翻译/下一句。 */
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
        return new BackscreenConfig(enabled, mode, position, size, sub);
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
}
