package cn.qxfly.aod;

/**
 * Cross-process state contract between the hook processes (SystemUI / com.miui.aod)
 * and the module UI process. Values travel through AodStateProvider#call as
 * Bundles.
 *
 * <p>Data flow (1.7.0): the UI app process receives FULL lyrics from SuperLyric
 * (it holds superlyricapi_version_code=40, which unlocks full legacy payloads;
 * com.miui.aod has no such meta and would only get the current line). The app
 * writes the LRC into the provider; hook processes read it and inject. The hook
 * processes ALSO register their own SuperLyric listener and prefer a full
 * document from their own stream when one arrives.
 */
public final class StateKeys {

    private StateKeys() {
    }

    public static final String AUTHORITY = "cn.qxfly.aod.state";
    public static final String PATH_STATE = "state";

    /**
     * Snapshot schema version. Bumped whenever a key is renamed or removed so
     * the provider can drop stale records instead of carrying them forever
     * (e.g. the long-dead {@code styleShadowRadius}).
     */
    public static final String SCHEMA = "schema";
    public static final int SCHEMA_VERSION = 2;

    /** Keys that older builds wrote and nothing reads any more. */
    public static final String[] OBSOLETE_KEYS = {
            "styleShadowRadius",
    };

    /** Path segment serving the imported custom font file. */
    public static final String PATH_FONT = "font";
    public static final String METHOD_UPDATE = "update";
    public static final String METHOD_GET = "get";
    public static final String METHOD_CLEAR = "clear";
    /** UI -> provider: ask every hook process to push its log tail. */
    public static final String METHOD_DIAG_REQUEST = "diagRequest";

    public static final String TYPE = "type";
    public static final String TYPE_MODULE = "module";
    public static final String TYPE_STATUS = "status";
    public static final String TYPE_LYRIC = "lyric";
    public static final String TYPE_STYLE = "style";
    /**
     * UI -> hook: restart (kill) the listed scope packages so LSPosed reloads
     * the freshly installed module inside them. Executed by the hook because a
     * normal app may not stop other packages (SystemUI holds
     * FORCE_STOP_PACKAGES).
     */
    public static final String TYPE_RESTART = "restart";
    /**
     * UI -> hook: 背屏（妙享背屏）歌词设置。背屏进程
     * {@code com.xiaomi.subscreencenter} 读取后决定是否接管系统音乐卡
     * （路线 A）或自绘浮层（路线 B）。
     */
    public static final String TYPE_BACK = "back";
    /** 背屏进程 -> provider：注入状态 / 当前实现方式，供设置页显示。 */
    public static final String TYPE_BACK_STATUS = "backStatus";

    /** 背屏歌词总开关（"1"/"0"）。 */
    public static final String BACK_ENABLED = "backEnabled";
    /** 实现方式：0 = 系统音乐卡（写 MAML 变量），1 = 自绘浮层。 */
    public static final String BACK_MODE = "backMode";
    public static final int BACK_MODE_CARD = 0;
    public static final int BACK_MODE_OVERLAY = 1;
    /** 浮层垂直位置：0 上 / 1 中 / 2 下。 */
    public static final String BACK_POSITION = "backPosition";
    public static final int BACK_POS_TOP = 0;
    public static final int BACK_POS_CENTER = 1;
    public static final int BACK_POS_BOTTOM = 2;
    /** 浮层字号（sp）。 */
    public static final String BACK_TEXT_SIZE = "backTextSize";
    /** 是否在浮层里显示翻译/下一句（"1"/"0"）。 */
    public static final String BACK_SHOW_SUB = "backShowSub";

    /** 浮层文字颜色（ARGB，8 位十六进制字符串，如 "ffffc8dd"）。 */
    public static final String BACK_TEXT_COLOR = "backTextColor";
    /** 浮层是否画背景底衬（"1"/"0"）。 */
    public static final String BACK_BG_ENABLED = "backBgEnabled";
    /** 底衬颜色（ARGB）。 */
    public static final String BACK_BG_COLOR = "backBgColor";
    /** 底衬不透明度（0–100）。 */
    public static final String BACK_BG_ALPHA = "backBgAlpha";
    /** 底衬圆角（dp）。 */
    public static final String BACK_BG_RADIUS = "backBgRadius";
    /** 沉浸歌词：整屏铺底、只留歌词（"1"/"0"）。 */
    public static final String BACK_IMMERSIVE = "backImmersive";
    /** 背屏歌词字体族（null/空 = 系统默认，"custom" = 导入的自定义字体）。 */
    public static final String BACK_TYPEFACE = "backTypeface";
    /** 字重：0 粗 / 1 正常 / 2 细。 */
    public static final String BACK_WEIGHT = "backWeight";
    /** 是否斜体（"1"/"0"）。 */
    public static final String BACK_ITALIC = "backItalic";
    /** 描边宽度（dp）。 */
    public static final String BACK_STROKE_WIDTH = "backStrokeWidth";
    /** 描边颜色（ARGB）。 */
    public static final String BACK_STROKE_COLOR = "backStrokeColor";
    /** 解除背屏内容区限制：浮层铺满整个背屏（"1"/"0"）。 */
    public static final String BACK_FULLSCREEN = "backFullscreen";

    /** 背屏进程是否已注入（"1"/"0"）。 */
    public static final String BACK_HOOKS = "backHooks";
    public static final String BACK_BUILD = "backBuild";
    public static final String BACK_PROCESS = "backProcess";
    public static final String BACK_DETAIL = "backDetail";
    public static final String BACK_AT = "backAt";

    /** 背屏设置键：provider 按组复制，UI 一次写全。 */
    public static final String[] BACK_KEYS = {
            BACK_ENABLED, BACK_MODE, BACK_POSITION, BACK_TEXT_SIZE, BACK_SHOW_SUB,
            BACK_TEXT_COLOR, BACK_BG_ENABLED, BACK_BG_COLOR, BACK_BG_ALPHA,
            BACK_BG_RADIUS, BACK_IMMERSIVE, BACK_TYPEFACE, BACK_WEIGHT,
            BACK_ITALIC, BACK_STROKE_WIDTH, BACK_STROKE_COLOR, BACK_FULLSCREEN,
    };
    /** Request stamp (ms); the hook acts once per distinct value. */
    public static final String RESTART_AT = "restartAt";
    /** Comma separated package names to restart. */
    public static final String RESTART_PACKAGES = "restartPackages";
    /**
     * Hook -> provider ack: the request stamped with this value was already
     * executed. Needed because the executing process kills ITSELF: after the
     * respawn its in-memory "last handled" value is gone, and without the ack
     * it would see the (still present) request again and restart in a loop.
     */
    public static final String RESTART_DONE_AT = "restartDoneAt";
    /** Hook -> app: enumerated AOD components with bounds (anchor picker data). */
    public static final String TYPE_COMPONENTS = "components";    /** "id|class|bounds" lines, one per candidate component. */
    public static final String COMPONENTS_LIST = "componentsList";
    public static final String COMPONENTS_AT = "componentsAt";

    /** Hook -> app: diagnostics answer (log tail + build identity). */
    public static final String TYPE_DIAG = "diag";
    public static final String LOG_BUILD = "logBuild";
    public static final String LOG_PROCESS = "logProcess";
    public static final String LOG_AT = "logAt";

    // ---- module ----
    /**
     * Master switch for every lyric feature. Written by the app UI, read by the
     * hook processes on each poll: when false, the overlay is force-cleared and
     * native LRC injection returns an empty document.
     */
    public static final String MODULE_ENABLED = "moduleEnabled";
    public static final String MODULE_API = "moduleApi";
    public static final String MODULE_FRAMEWORK = "moduleFramework";
    public static final String MODULE_READY_AT = "moduleReadyAt";
    /** true = hook processes record DEBUG lines too (diagnostics switch). */
    public static final String LOG_DEBUG = "logDebug";

    // ---- status ----
    public static final String HOOKS_INSTALLED = "hooksInstalled";
    public static final String HOOK_DETAIL = "hookDetail";
    public static final String REGISTER_RESULT = "registerResult";
    public static final String STATUS_AT = "statusAt";

    // ---- lyric ----
    public static final String LYRIC_TRACK = "lyricTrack";
    public static final String LYRIC_LINE = "lyricLine";
    public static final String LYRIC_INDEX = "lyricIndex";
    public static final String LYRIC_TOTAL = "lyricTotal";
    public static final String LYRIC_CHARS = "lyricChars";
    public static final String LYRIC_AT = "lyricAt";

    /**
     * Full LRC text for injection. Written by whichever source first obtains a
     * complete document (UI app via V4/legacy-full, or the hook's own stream).
     */
    public static final String LYRIC_LRC = "lyricLrc";
    public static final String LYRIC_ID = "lyricId";

    // ---- now playing metadata (published by the UI app's v4 stream) ----
    /** Song title, as reported by the publisher. */
    public static final String LYRIC_TITLE = "lyricTitle";
    /** Artist / singer. */
    public static final String LYRIC_ARTIST = "lyricArtist";
    /** Text of the line AFTER the current one, for the "next line" preview. */
    public static final String LYRIC_NEXT = "lyricNext";

    /**
     * 正在播放的播放器包名（本应用进程从 MediaSession 里挑出来的那个）。
     * 背屏进程用它来决定「自动弹出背屏音乐卡」要按哪个应用创建。
     */
    public static final String LYRIC_PACKAGE = "lyricPackage";
    /** Playback position in ms at the instant {@link #LYRIC_POS_AT} was taken. */
    public static final String LYRIC_POSITION = "lyricPosition";
    /** Track duration in ms (0 / absent = unknown). */
    public static final String LYRIC_DURATION = "lyricDuration";
    /** Wall clock of the position sample: SystemClock.elapsedRealtime(). */
    public static final String LYRIC_POS_AT = "lyricPosAt";
    /** playing / paused / buffering / stopped. */
    public static final String LYRIC_PLAY_STATE = "lyricPlayState";

    /** Play-state values for {@link #LYRIC_PLAY_STATE}. */
    public static final String PLAY_PLAYING = "playing";
    public static final String PLAY_PAUSED = "paused";
    public static final String PLAY_BUFFERING = "buffering";
    public static final String PLAY_STOPPED = "stopped";

    /**
     * Diagnostics handshake: the UI bumps this counter, the hook processes
     * notice the change on their next poll and push a fresh status report
     * (including their log tail) back into the same snapshot.
     */
    public static final String DIAG_REQUEST = "diagRequest";
    /** Last N log lines from the hook process (newline separated). */
    public static final String LOG_TAIL = "logTail";

    // ---- appearance (mirrors the original module's customisation) ----
    /** Text size in sp. */
    public static final String STYLE_TEXT_SIZE = "styleTextSize";
    /** ARGB colour. */
    public static final String STYLE_TEXT_COLOR = "styleTextColor";
    /** Font family name, or null for the system default. */
    public static final String STYLE_TYPEFACE = "styleTypeface";
    /** Outline thickness in dp, outside the glyph (0 disables it). */
    public static final String STYLE_STROKE_WIDTH = "styleStrokeWidth";
    /** ARGB stroke colour. */
    public static final String STYLE_STROKE_COLOR = "styleStrokeColor";
    /** 0 = bold, 1 = normal, 2 = light. */
    public static final String STYLE_WEIGHT = "styleWeight";
    /** true = italic. */
    public static final String STYLE_ITALIC = "styleItalic";
    /** Vertical offset as a fraction of the clock container height. */
    public static final String STYLE_OFFSET_RATIO = "styleOffsetRatio";
    /** Horizontal alignment: 0 centre, 1 left, 2 right. */
    public static final String STYLE_ALIGN = "styleAlign";
    /**
     * Anchor component's resource entry name (e.g. "gradient_layout").
     * Empty/absent = legacy percentage offset (STYLE_OFFSET_RATIO).
     */
    public static final String STYLE_ANCHOR_ID = "styleAnchorId";
    /** 0 = place the lyric ABOVE the anchor, 1 = BELOW. */
    public static final String STYLE_ANCHOR_POS = "styleAnchorPos";
    /** Gap between the anchor edge and the lyric, in px. */
    public static final String STYLE_ANCHOR_GAP = "styleAnchorGap";
    /**
     * true = insert the lyric INTO the component tree at the anchor's slot
     * (participates in the layout flow, like a native component) instead of
     * offsetting with translationY.
     */
    public static final String STYLE_TREE_INSERT = "styleTreeInsert";

    /**
     * true = when the publisher supplies a translation for the current line,
     * render it under the original text (secondary, dimmer, smaller).
     */
    public static final String STYLE_SHOW_TRANSLATION = "styleShowTranslation";

    /**
     * Change marker for the imported custom font (mtime + size of the served
     * file). Not interpreted by the hook: it only rides in the style stamp so
     * a re-import triggers {@code setStyle} even though {@code typefaceName}
     * stays "custom".
     */
    public static final String STYLE_FONT_STAMP = "styleFontStamp";

    /** true = draw a rounded background pill behind every lyric line. */
    public static final String STYLE_BG_ENABLED = "styleBgEnabled";
    /** ARGB background colour for the pill. */
    public static final String STYLE_BG_COLOR = "styleBgColor";
    /** Background opacity multiplier, 0..1. */
    public static final String STYLE_BG_ALPHA = "styleBgAlpha";
    /**
     * Background corner radius in dp, 0..{@link LyricStyle#BG_RADIUS_MAX_DP}.
     * Absent on older payloads: the hook then uses the 24 dp default.
     */
    public static final String STYLE_BG_RADIUS = "styleBgRadius";

    // ---- extra lines around the lyric ----
    /** true = show "title - artist" above the lyric. */
    public static final String STYLE_SHOW_TRACK = "styleShowTrack";
    /** true = show the next line below the lyric (dimmed). */
    public static final String STYLE_SHOW_NEXT = "styleShowNext";
    /** true = show the playback position/duration under the lyric. */
    public static final String STYLE_SHOW_PROGRESS = "styleShowProgress";
    /** true = keep the current line visible (dimmed) while playback is paused. */
    public static final String STYLE_PAUSE_KEEP = "stylePauseKeep";

    // ---- immersive (息屏只剩歌词) ----
    /**
     * 沉浸模式：
     * <ul>
     *   <li>{@link #IMMERSIVE_OFF} 关闭，沿用普通放置；</li>
     *   <li>{@link #IMMERSIVE_BLACK} 整屏纯黑遮罩，只留歌词；</li>
     *   <li>{@link #IMMERSIVE_WALLPAPER} 保留息屏背景，只隐藏时钟/日期/通知等组件。</li>
     * </ul>
     */
    public static final String STYLE_IMMERSIVE = "styleImmersive";
    /** 值：关闭。 */
    public static final int IMMERSIVE_OFF = 0;
    /** 值：纯黑沉浸（遮罩整屏，OLED 上最省电）。 */
    public static final int IMMERSIVE_BLACK = 1;
    /** 值：保留壁纸的沉浸（只隐藏组件）。 */
    public static final int IMMERSIVE_WALLPAPER = 2;
    /** true = 设备横放时把歌词转 90°（AOD 窗口本身不旋转时生效）。 */
    public static final String STYLE_LANDSCAPE = "styleLandscape";
    /**
     * 沉浸模式下的九宫格定位，0..8 行优先：
     * <pre>
     * 0 左上   1 中上   2 右上
     * 3 左中   4 居中   5 右中
     * 6 左下   7 中下   8 右下
     * </pre>
     * 行决定垂直（上/中/下），列决定水平（左/中/右）。只在沉浸模式下生效，
     * 普通模式仍用 {@link #STYLE_OFFSET_RATIO} + {@link #STYLE_ALIGN}。
     */
    public static final String STYLE_IMMERSIVE_GRID = "styleImmersiveGrid";
    /** 九宫格下标范围与默认值（居中）。 */
    public static final int IMMERSIVE_GRID_MIN = 0;
    public static final int IMMERSIVE_GRID_DEFAULT = 4;
    public static final int IMMERSIVE_GRID_MAX = 8;

    /**
     * 沉浸模式的旋转方式：0 = 自动（重力传感器），1 = 固定 0°（不转），
     * 2 = 固定 90°，3 = 固定 180°，4 = 固定 270°（= -90°）。
     * 缺键（旧配置）由 {@link LyricStyle} 记为 -1，按旧的
     * {@link #STYLE_LANDSCAPE} 开关推断，保证老配置行为不变。
     */
    public static final String STYLE_IMMERSIVE_ROT = "styleImmersiveRot";
    public static final int IMMERSIVE_ROT_AUTO = 0;
    public static final int IMMERSIVE_ROT_NONE = 1;
    public static final int IMMERSIVE_ROT_90 = 2;
    public static final int IMMERSIVE_ROT_180 = 3;
    public static final int IMMERSIVE_ROT_270 = 4;
    public static final int IMMERSIVE_ROT_MIN = 0;
    public static final int IMMERSIVE_ROT_MAX = 4;
    /** 旧配置：没有这个键时的哨兵值（由 landscape 推断）。 */
    public static final int IMMERSIVE_ROT_UNSET = -1;

    /**
     * Live translation of the current line, pushed alongside {@link #LYRIC_LINE}.
     * Not a style key: it changes with every line.
     */
    public static final String LYRIC_TRANSLATION = "lyricTranslation";

    /** Every appearance key, used by the provider to copy them as a group. */
    public static final String[] STYLE_KEYS = {
            STYLE_TEXT_SIZE, STYLE_TEXT_COLOR,
            STYLE_TYPEFACE, STYLE_STROKE_WIDTH, STYLE_STROKE_COLOR, STYLE_WEIGHT,
            STYLE_ITALIC, STYLE_OFFSET_RATIO, STYLE_ALIGN,
            STYLE_ANCHOR_ID, STYLE_ANCHOR_POS, STYLE_ANCHOR_GAP, STYLE_TREE_INSERT,
            STYLE_SHOW_TRANSLATION, STYLE_FONT_STAMP,
            STYLE_BG_ENABLED, STYLE_BG_COLOR, STYLE_BG_ALPHA, STYLE_BG_RADIUS,
            STYLE_SHOW_TRACK, STYLE_SHOW_NEXT, STYLE_SHOW_PROGRESS, STYLE_PAUSE_KEEP,
            STYLE_IMMERSIVE, STYLE_LANDSCAPE, STYLE_IMMERSIVE_GRID, STYLE_IMMERSIVE_ROT,
    };

    public static android.net.Uri stateUri() {
        return new android.net.Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(PATH_STATE)
                .build();
    }

    /**
     * Value of {@link #STYLE_TYPEFACE} selecting the imported custom font.
     * The actual file lives in the app's private storage and is served to the
     * hook process through {@link #fontUri()}.
     */
    public static final String FONT_CUSTOM = "custom";

    /** File served for the custom font (fixed slot, overwritten on import). */
    public static final String FONT_FILE = "custom.ttf";

    /** Uri of the custom font: content://authority/font/custom.ttf */
    public static android.net.Uri fontUri() {
        return new android.net.Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(PATH_FONT)
                .appendPath(FONT_FILE)
                .build();
    }
}
