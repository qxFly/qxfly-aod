package cn.qxfly.aod.ui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * 应用路由表。
 *
 * miuix-nav 的 [NavKey] 是纯标记接口，配合 `@Serializable` 即可让回退栈
 * 在进程被杀后自动恢复。密封接口必须显式继承自 [Route]，否则序列化器只会捕获到
 * 单一子类型。
 *
 * [Home] / [Settings] / [About] 是底部标签的根页面；其余路由压入所在标签的栈中。
 */
@Serializable
sealed interface Route : NavKey {

    @Serializable
    data object Home : Route

    @Serializable
    data object Style : Route

    /** 背屏歌词（妙享背屏）：独立的底部标签。 */
    @Serializable
    data object Backscreen : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object About : Route

    /** 诊断页（从设置页压栈进入）。 */
    @Serializable
    data object Diagnostics : Route

    // ---- 外观页的二级页（从外观页压栈进入）----

    /** 文字样式：字号 / 字体 / 颜色 / 描边 / 翻译。 */
    @Serializable
    data object StyleText : Route

    /** 位置与对齐：对齐方式 / 垂直位置 / 组件锚点。 */
    @Serializable
    data object StyleLayout : Route

    /** 息屏沉浸：模式 / 九宫格定位 / 横屏。 */
    @Serializable
    data object StyleImmersive : Route

    // ---- 背屏歌词的二级页（从「背屏」标签压栈进入）----

    /** 文字：字号 / 字体 / 颜色 / 描边。 */
    @Serializable
    data object BackscreenText : Route

    /** 背景与位置：底衬 / 圆角 / 位置 / 翻译。 */
    @Serializable
    data object BackscreenBg : Route

    /** 显示方式：系统音乐卡 / 自绘浮层 / 沉浸 / 解除内容区限制。 */
    @Serializable
    data object BackscreenDisplay : Route
}

/** 标签根路由（与底部导航一一对应）。 */
val TabRootRoutes: List<Route> =
    listOf(Route.Home, Route.Style, Route.Backscreen, Route.Settings, Route.About)

/**
 * 多标签导航器：每个底部标签各自持有一个独立的 [NavBackStack]。
 *
 * - 切换标签只是切换 [activeTab]，各标签的页面栈互不干扰、切回时原样恢复；
 * - push / pop 都作用于当前激活标签的栈；
 * - 标签根页面（栈内只有一项）上按返回会穿透给系统，直接退出应用，
 *   符合 HyperOS「标签即顶层页面」的习惯。
 */
class AppNavigator(private val tabStacks: Map<Route, NavBackStack>) {

    /** 当前激活的标签根路由，切换时驱动 NavDisplay 与底栏。 */
    var activeTab: Route by mutableStateOf(Route.Home)

    /** 当前激活标签的页面栈，交给 NavDisplay 渲染。 */
    val activeStack: NavBackStack
        get() = tabStacks.getValue(activeTab)

    /** 在当前标签的栈顶压入一个新页面；重复目标会被忽略（避免 contentKey 冲突）。 */
    fun push(route: NavKey) {
        val stack = activeStack
        if (route !in stack) {
            stack.add(route)
        }
    }

    /** 在当前标签内出栈。标签根页面由系统返回手势直接退出应用，这里无需处理。 */
    fun pop() {
        val stack = activeStack
        if (stack.size > 1) {
            stack.removeLastOrNull()
        }
    }

    /** 切换底部标签；各标签的页面栈保持不变。 */
    fun selectTab(route: Route) {
        activeTab = route
    }
}

/** 全局导航器，可在任意组件中通过 `LocalNavigator.current` 访问。 */
val LocalNavigator = staticCompositionLocalOf<AppNavigator> {
    error("LocalNavigator 未提供，请在根界面中注入")
}
