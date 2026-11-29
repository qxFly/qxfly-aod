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

/** 閰嶈壊妯″紡閫夐」锛岄『搴忎笌 [ColorSchemeMode] 涓€鑷淬€?*/
private val ColorModeOptions = listOf(
    ColorSchemeMode.System,
    ColorSchemeMode.Light,
    ColorSchemeMode.Dark,
    ColorSchemeMode.MonetSystem,
    ColorSchemeMode.MonetLight,
    ColorSchemeMode.MonetDark,
)

/** 鍙€夌殑涓婚绉嶅瓙鑹诧紙ARGB锛夛紝绗竴涓负 null =銆岃窡闅忓绾搞€嶃€?*/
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

/** 璁剧疆椤碉細鍙繚鐣?App 鑷韩鐨勮缃紙涓婚澶栬锛夈€傛瓕璇嶅瑙傚湪姝岃瘝椤点€?*/
@Composable
fun SettingsPage(bottomPadding: Dp) {
    val settings = LocalAppSettings.current
    val state by settings.state.collectAsStateWithLifecycle()

    val isMonet = state.colorSchemeMode in setOf(
        ColorSchemeMode.MonetSystem,
        ColorSchemeMode.MonetLight,
        ColorSchemeMode.MonetDark,
    )

    // RuntimeShader 闇€瑕?Android 13锛圓PI 33锛夛紱浣庣増鏈笅璇ュ紑鍏虫棤瀹為檯鏁堟灉
    val blurSupported = Build.VERSION.SDK_INT >= 33

    // 涓嬫媺妗嗙殑閫夐」鏂囨锛氬湪缁勫悎鏈熶竴娆℃€цВ鏋愶紝閬垮厤鍦ㄩ潪 Composable 鐨?map 閲岃皟鐢?
    val colorModeLabels = mapOf(
        ColorSchemeMode.System to stringResource(R.string.color_mode_system),
        ColorSchemeMode.Light to stringResource(R.string.color_mode_light),
        ColorSchemeMode.Dark to stringResource(R.string.color_mode_dark),
        ColorSchemeMode.MonetSystem to stringResource(R.string.color_mode_monet_system),
        ColorSchemeMode.MonetLight to stringResource(R.string.color_mode_monet_light),
        ColorSchemeMode.MonetDark to stringResource(R.string.color_mode_monet_dark),
    )

    // 鍥炶皟锛堥潪 Composable锛夐噷涓嶈兘璋冪敤 isSystemInDarkTheme()锛屾彁鍓嶅湪缁勫悎鏈熷彇濂?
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

/** 鍙偣鍑荤殑鍙岃璁剧疆椤癸細鏍囬 + 璇存槑锛屾暣琛屽搷搴斻€?*/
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
