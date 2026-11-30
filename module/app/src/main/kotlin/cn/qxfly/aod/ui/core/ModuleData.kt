package cn.qxfly.aod.ui.core

import cn.qxfly.aod.LyricStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 「运行状态」卡片内容，字段与 MainActivity.refreshStateInner 生成的展示文案对应。
 *
 * [moduleOk] 用于给模块状态上色。
 */
data class CardsData @JvmOverloads constructor(
    /** 模块状态正文；为空时 UI 显示「读取中…」。 */
    val module: String = "",
    val moduleOk: Boolean? = null,
    /** 投喂记录正文；为空时 UI 显示「暂无投喂记录」。 */
    val hook: String = "",
    /** Hook 状态原始值：null=尚未上报，false=未注入，true=已注入。 */
    val hooksInstalled: Boolean? = null,
    /** Hook 进程上报的框架 API 版本。 */
    val moduleApi: String = "",
    /** Hook 进程上报的框架实现名。 */
    val framework: String = "",
    /** 最近投喂的曲目；空 = 暂无投喂。 */
    val track: String = "",
    /** 最近投喂的歌词行。 */
    val lyricLine: String = "",
    /** 最近一次投喂的时间（已格式化）；空 = 暂无投喂。 */
    val feedTime: String = "",
    /** 息屏歌词总开关；false 时 Hook 侧停止一切歌词显示与注入。 */
    val moduleEnabled: Boolean = true,
    /** 本应用是否成功接入 SuperLyric；null = 尚未尝试 / 状态未知。 */
    val superLyricOk: Boolean? = null,
    /** SuperLyric 接入详情（服务端 API 版本或失败原因）；空 = 无。 */
    val superLyricDetail: String = "",
)

/** 可作为歌词锚点的息屏组件（Hook 进程枚举经 Provider 转发）。 */
data class AnchorComponent(
    val id: String,
    val label: String,
)

/**
 * 妙享背屏歌词设置 + 背屏进程上报的注入状态。
 *
 * 字段与 Java 侧 [cn.qxfly.aod.BackscreenConfig] / [cn.qxfly.aod.StateKeys]
 * 一一对应；Compose 只读写这里，不直接碰 Provider。
 */
data class BackData @JvmOverloads constructor(
    /** 背屏歌词总开关。 */
    val enabled: Boolean = false,
    /** 实现方式：0 = 系统音乐卡，1 = 自绘浮层。 */
    val mode: Int = 0,
    /** 浮层垂直位置：0 上 / 1 中 / 2 下。 */
    val position: Int = 1,
    /** 浮层字号（sp）。 */
    val textSize: Float = 20f,
    /** 浮层里是否显示翻译/下一句。 */
    val showSub: Boolean = true,
    /** 浮层文字颜色（ARGB）。 */
    val textColor: Int = 0xFFFFFFFF.toInt(),
    /** 浮层是否画背景底衬。 */
    val bgEnabled: Boolean = true,
    /** 底衬颜色（ARGB，不含 alpha）。 */
    val bgColor: Int = 0xFF000000.toInt(),
    /** 底衬不透明度 0–100。 */
    val bgAlpha: Int = 32,
    /** 底衬圆角（dp）。 */
    val bgRadius: Float = 16f,
    /** 沉浸歌词：整屏铺底、只留歌词。 */
    val immersive: Boolean = false,
    /** 字体族名（null = 系统默认，"custom" = 导入字体）。 */
    val typefaceName: String? = null,
    /** 字重：0 粗 / 1 正常 / 2 细。 */
    val weight: Int = 1,
    /** 斜体。 */
    val italic: Boolean = false,
    /** 描边宽度（dp）。 */
    val strokeWidth: Float = 0f,
    /** 描边颜色（ARGB）。 */
    val strokeColor: Int = 0xFF000000.toInt(),
    /** 解除内容区限制：浮层铺满整个背屏。 */
    val fullScreen: Boolean = false,
    /** 背屏进程是否已注入；null = 尚未上报。 */
    val hooksInstalled: Boolean? = null,
    /** 注入详情（"card: 12 chars" / "card: no element" 等）。 */
    val detail: String = "",
    /** 背屏进程实际运行的构建号。 */
    val build: String = "",
    /** 上报进程名。 */
    val process: String = "",
    /** 最近一次上报时间。 */
    val reportedAt: Long = 0L,
)

/** 保存背屏设置（Java lambda 可直接实现 fun interface）。 */
fun interface BackSetter {
    fun set(config: BackData)
}

/** 保存歌词外观（Java lambda 可直接实现 fun interface）。 */
fun interface StyleSaver {
    fun save(style: LyricStyle)
}

/** 读取当前外观。 */
fun interface StyleReader {
    fun read(): LyricStyle
}

/** 写入息屏歌词总开关（Java lambda 可直接实现 fun interface）。 */
fun interface ModuleEnabledSetter {
    fun set(enabled: Boolean)
}

/**
 * Java（Provider）与 Compose 界面之间的数据桥。
 *
 * MainActivity 在 onCreate 时创建实例、注册回调并发布数据；
 * Compose 页面通过 [UiHub.LocalUiHub] 读取状态、调用动作。
 *
 * 回调使用普通 Java 接口而不是 Kotlin 函数类型：javac 生成 lambda 时不必
 * 适配 Function0/Function1 的 Unit 返回值，避免类型不匹配。
 */
class ModuleData(val settings: AppSettings) {

    // ---- 状态流 ----
    private val _cards = MutableStateFlow(CardsData())
    val cards: StateFlow<CardsData> = _cards.asStateFlow()

    private val _components = MutableStateFlow<List<AnchorComponent>>(emptyList())
    val components: StateFlow<List<AnchorComponent>> = _components.asStateFlow()

    private val _back = MutableStateFlow(BackData())
    val back: StateFlow<BackData> = _back.asStateFlow()

    // ---- 由 Java 侧注入的动作（Provider 调用只存在于 Java 侧）----
    var saveStyle: StyleSaver? = null
    var readStyle: StyleReader? = null
    var moduleEnabledSetter: ModuleEnabledSetter? = null
    var backSetter: BackSetter? = null

    /** Java 侧注入：重新读取 Provider 状态（对应主页右上角刷新按钮）。 */
    var refresher: Runnable? = null

    // ---- Java 侧调用的发布方法 ----
    fun publishCards(c: CardsData) {
        _cards.value = c
    }

    fun publishComponents(c: List<AnchorComponent>) {
        _components.value = c
    }

    /** Java 侧调用：发布背屏设置 + 注入状态。 */
    fun publishBack(c: BackData) {
        _back.value = c
    }

    // ---- Compose 侧调用的动作 ----
    fun save(style: LyricStyle) {
        saveStyle?.save(style)
    }

    fun currentStyle(): LyricStyle = readStyle?.read() ?: LyricStyle()

    /** Compose 侧调用：写总开关到 Provider（缺实现时静默忽略）。 */
    fun setModuleEnabled(enabled: Boolean) {
        moduleEnabledSetter?.set(enabled)
    }

    /** Compose 侧调用：写背屏歌词设置到 Provider。 */
    fun setBack(config: BackData) {
        // 只在真的变了才写。Miuix 的 Slider / Dropdown 在重新布局时也会回调
        // onValueChange / onSelectedIndexChange，如果无脑写，就会把 provider 里
        // 的值（例如刚切过去的模式）覆盖成界面里的旧快照，表现为「设置自己变回去」。
        if (config == _back.value) {
            return
        }
        backSetter?.set(config)
    }

    /** Compose 侧调用：重新读取 Provider 状态。 */
    fun refresh() {
        refresher?.run()
    }
}

/** 进程级单例入口，MainActivity 设置；Compose 根界面读取。 */
object UiHub {

    @Volatile
    var data: ModuleData? = null
}

/** Compose 内访问 [ModuleData] 的入口，根界面 provide。 */
val LocalUiHub = androidx.compose.runtime.staticCompositionLocalOf<ModuleData> {
    error("UiHub 未提供，请在根界面中注入")
}
