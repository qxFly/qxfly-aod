package cn.qxfly.aod.ui.pages

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.qxfly.aod.KeepAliveService
import cn.qxfly.aod.R
import cn.qxfly.aod.ui.base.MiuixPage
import cn.qxfly.aod.ui.core.LocalAppSettings
import cn.qxfly.aod.ui.core.LocalNavigator
import cn.qxfly.aod.ui.core.LocalUiHub
import cn.qxfly.aod.ui.core.Route
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text

/** 配色模式选项，顺序与 [ColorSchemeMode] 一致。 */
private val ColorModeOptions = listOf(
    ColorSchemeMode.System,
    ColorSchemeMode.Light,
    ColorSchemeMode.Dark,
    ColorSchemeMode.MonetSystem,
    ColorSchemeMode.MonetLight,
    ColorSchemeMode.MonetDark,
)

/** 可选的主题种子色（ARGB），第一个为 null =「跟随壁纸」。 */
private val KeyColorChoices = listOf(
    null,
    0xFF3482FF.toInt(),
    0xFF36D167.toInt(),
    0xFF7C4DFF.toInt(),
    0xFFFFB21D.toInt(),
    0xFFFF5722.toInt(),
    0xFFE91E63.toInt(),
)

private fun colorModeLabel(mode: ColorSchemeMode, labels: Map<ColorSchemeMode, String>): String =
    labels[mode] ?: mode.name

@Composable
private fun keyColorLabel(argb: Int?): String = when (argb) {
    null -> stringResource(R.string.key_color_wallpaper)
    0xFF3482FF.toInt() -> stringResource(R.string.key_color_blue)
    0xFF36D167.toInt() -> stringResource(R.string.key_color_green)
    0xFF7C4DFF.toInt() -> stringResource(R.string.key_color_purple)
    0xFFFFB21D.toInt() -> stringResource(R.string.key_color_yellow)
    0xFFFF5722.toInt() -> stringResource(R.string.key_color_orange)
    0xFFE91E63.toInt() -> stringResource(R.string.key_color_pink)
    else -> "#${Integer.toHexString(argb)}"
}

/** 设置页：只保留 App 自身的设置（主题外观）。歌词外观在歌词页。 */
@Composable
fun SettingsPage(bottomPadding: Dp) {
    val settings = LocalAppSettings.current
    val state by settings.state.collectAsStateWithLifecycle()

    val isMonet = state.colorSchemeMode in setOf(
        ColorSchemeMode.MonetSystem,
        ColorSchemeMode.MonetLight,
        ColorSchemeMode.MonetDark,
    )

    // RuntimeShader 需要 Android 13（API 33）；低版本下该开关无实际效果
    val blurSupported = Build.VERSION.SDK_INT >= 33

    // 下拉框的选项文案：在组合期一次性解析，避免在非 Composable 的 map 里调用
    val colorModeLabels = mapOf(
        ColorSchemeMode.System to stringResource(R.string.color_mode_system),
        ColorSchemeMode.Light to stringResource(R.string.color_mode_light),
        ColorSchemeMode.Dark to stringResource(R.string.color_mode_dark),
        ColorSchemeMode.MonetSystem to stringResource(R.string.color_mode_monet_system),
        ColorSchemeMode.MonetLight to stringResource(R.string.color_mode_monet_light),
        ColorSchemeMode.MonetDark to stringResource(R.string.color_mode_monet_dark),
    )

    // 回调（非 Composable）里不能调用 isSystemInDarkTheme()，提前在组合期取好
    val systemInDark = isSystemInDarkTheme()

    MiuixPage(
        title = stringResource(R.string.tab_settings),
        subtitle = stringResource(R.string.settings_subtitle),
        bottomPadding = bottomPadding,
    ) {
        item { SmallTitle(text = stringResource(R.string.settings_section_theme)) }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.settings_monet),
                    summary = stringResource(R.string.settings_monet_summary),
                    checked = isMonet,
                    onCheckedChange = { enabled ->
                        settings.update { current ->
                            current.copy(
                                colorSchemeMode = if (enabled) {
                                    ColorSchemeMode.MonetSystem
                                } else if (systemInDark) {
                                    ColorSchemeMode.Dark
                                } else {
                                    ColorSchemeMode.Light
                                },
                            )
                        }
                    },
                )
                OverlayDropdownPreference(
                    title = stringResource(R.string.settings_color_mode),
                    items = ColorModeOptions.map { colorModeLabel(it, colorModeLabels) },
                    selectedIndex = ColorModeOptions.indexOf(state.colorSchemeMode).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        settings.update { current ->
                            current.copy(colorSchemeMode = ColorModeOptions[index])
                        }
                    },
                )
                if (isMonet) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.settings_key_color),
                        items = KeyColorChoices.map { keyColorLabel(it) },
                        selectedIndex = KeyColorChoices.indexOf(state.keyColor?.toArgb()).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            settings.update { current ->
                                current.copy(
                                    keyColor = KeyColorChoices[index]?.let { Color(it) },
                                )
                            }
                        },
                    )
                }
                SwitchPreference(
                    title = stringResource(R.string.settings_blur),
                    summary = if (blurSupported) {
                        stringResource(R.string.settings_blur_summary)
                    } else {
                        stringResource(R.string.settings_blur_summary_unsupported)
                    },
                    checked = state.blurEnabled,
                    onCheckedChange = { enabled ->
                        settings.update { current -> current.copy(blurEnabled = enabled) }
                    },
                )
            }
        }

        item { SmallTitle(text = stringResource(R.string.settings_section_back)) }
        item {
            val data = LocalUiHub.current
            val back by data.back.collectAsStateWithLifecycle()
            val modes = listOf(
                stringResource(R.string.back_mode_card),
                stringResource(R.string.back_mode_overlay),
            )
            val positions = listOf(
                stringResource(R.string.back_pos_top),
                stringResource(R.string.back_pos_center),
                stringResource(R.string.back_pos_bottom),
            )
            val sizes = listOf(16f, 20f, 24f, 28f, 32f)
            val sizeLabels = sizes.map { stringResource(R.string.back_size_sp, it.toInt()) }
            val sizeIndex = sizes.indexOfFirst { it == back.textSize }
                .takeIf { it >= 0 }
                ?: sizes.indices.minByOrNull { kotlin.math.abs(sizes[it] - back.textSize) }
                ?: 1
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.back_enabled),
                    summary = stringResource(R.string.back_enabled_summary),
                    checked = back.enabled,
                    onCheckedChange = { data.setBack(back.copy(enabled = it)) },
                )
                if (back.enabled) {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.back_mode),
                        items = modes,
                        selectedIndex = back.mode.coerceIn(0, modes.lastIndex),
                        onSelectedIndexChange = { data.setBack(back.copy(mode = it)) },
                    )
                    Text(
                        text = stringResource(
                            if (back.mode == 1) R.string.back_mode_overlay_summary
                            else R.string.back_mode_card_summary,
                        ),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                    if (back.mode == 1) {
                        OverlayDropdownPreference(
                            title = stringResource(R.string.back_position),
                            items = positions,
                            selectedIndex = back.position.coerceIn(0, positions.lastIndex),
                            onSelectedIndexChange = { data.setBack(back.copy(position = it)) },
                        )
                        OverlayDropdownPreference(
                            title = stringResource(R.string.back_text_size),
                            items = sizeLabels,
                            selectedIndex = sizeIndex,
                            onSelectedIndexChange = {
                                data.setBack(back.copy(textSize = sizes[it]))
                            },
                        )
                        SwitchPreference(
                            title = stringResource(R.string.back_show_sub),
                            summary = stringResource(R.string.back_show_sub_summary),
                            checked = back.showSub,
                            onCheckedChange = { data.setBack(back.copy(showSub = it)) },
                        )
                    }
                    val status = when (back.hooksInstalled) {
                        null -> stringResource(R.string.back_status_pending)
                        false -> stringResource(R.string.back_status_fail)
                        true -> buildString {
                            append(
                                stringResource(
                                    R.string.back_status_ok,
                                    back.build.ifEmpty { back.process.ifEmpty { "?" } },
                                ),
                            )
                            if (back.detail.isNotEmpty()) {
                                append('\n')
                                append(stringResource(R.string.back_status_detail, back.detail))
                            }
                        }
                    }
                    Text(
                        text = status,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        item { SmallTitle(text = stringResource(R.string.settings_section_service)) }
        item {
            val context = LocalContext.current
            var keepAlive by remember { mutableStateOf(KeepAliveService.isEnabled(context)) }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.settings_keepalive),
                    summary = stringResource(R.string.settings_keepalive_summary),
                    checked = keepAlive,
                    onCheckedChange = { enabled ->
                        keepAlive = enabled
                        KeepAliveService.setEnabled(context, enabled)
                    },
                )
                ActionRow(
                    title = stringResource(R.string.settings_battery),
                    summary = stringResource(R.string.settings_battery_summary),
                ) {
                    val ok = runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:" + context.packageName),
                            ),
                        )
                        true
                    }.getOrDefault(false)
                    if (!ok) {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.settings_battery_unavailable),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }

        item {
            val navigator = LocalNavigator.current
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                ActionRow(
                    title = stringResource(R.string.diag_title),
                    summary = stringResource(R.string.diag_subtitle),
                ) { navigator.push(Route.Diagnostics) }
            }
        }
    }
}

/** 可点击的双行设置项：标题 + 说明，整行响应。 */
@Composable
private fun ActionRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(
                text = summary,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
