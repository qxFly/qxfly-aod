package cn.qxfly.aod.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.qxfly.aod.LyricStyle
import cn.qxfly.aod.R
import cn.qxfly.aod.ui.base.BackButton
import cn.qxfly.aod.ui.base.MiuixPage
import cn.qxfly.aod.ui.core.AppNavigator
import cn.qxfly.aod.ui.core.BackData
import cn.qxfly.aod.ui.core.LocalNavigator
import cn.qxfly.aod.ui.core.LocalUiHub
import cn.qxfly.aod.ui.core.Route
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 背屏歌词页（底部标签「背屏」）。
 *
 * 布局与「息屏」页一致：**总开关 + 三个分组入口（带当前值摘要）+ 二级页**，
 * 避免一屏堆三十个控件。
 */
@Composable
fun BackscreenPage(bottomPadding: Dp) {
    val data = LocalUiHub.current
    val back by data.back.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current

    MiuixPage(
        title = stringResource(R.string.tab_backscreen),
        subtitle = stringResource(R.string.backscreen_page_subtitle),
        bottomPadding = bottomPadding,
    ) {
        item {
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
            }
        }
        if (back.enabled) {
            item { BackGroupsCard(back, navigator) }
            item { BackStatusCard(back) }
        }
    }
}

@Composable
private fun BackGroupsCard(back: BackData, navigator: AppNavigator) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        insideMargin = PaddingValues(0.dp),
    ) {
        BackGroupRow(
            title = stringResource(R.string.back_group_text),
            summary = stringResource(
                R.string.back_group_text_value,
                back.textSize.toInt(),
                backTypefaceLabel(back.typefaceName),
            ),
        ) { navigator.push(Route.BackscreenText) }
        BackGroupDivider()
        BackGroupRow(
            title = stringResource(R.string.back_group_bg),
            summary = if (back.bgEnabled) {
                stringResource(R.string.back_group_bg_value, back.bgAlpha)
            } else {
                stringResource(R.string.back_group_bg_off)
            },
        ) { navigator.push(Route.BackscreenBg) }
        BackGroupDivider()
        BackGroupRow(
            title = stringResource(R.string.back_group_display),
            summary = stringResource(
                if (back.mode == 1) R.string.back_mode_overlay
                else R.string.back_mode_card,
            ),
        ) { navigator.push(Route.BackscreenDisplay) }
    }
}

// ── 二级页：文字 ───────────────────────────────────────────────────

@Composable
internal fun BackscreenTextPage(bottomPadding: Dp) {
    val data = LocalUiHub.current
    val navigator = LocalNavigator.current
    val back by data.back.collectAsStateWithLifecycle()
    var showTextColor by remember { mutableStateOf(false) }
    var showStrokeColor by remember { mutableStateOf(false) }

    MiuixPage(
        title = stringResource(R.string.back_group_text),
        navigationIcon = { BackButton { navigator.pop() } },
        bottomPadding = bottomPadding,
    ) {
        item { BackPreviewCard(back) }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                BackSlider(
                    label = stringResource(R.string.back_text_size),
                    value = back.textSize,
                    range = 12f..40f,
                    onChange = { data.setBack(back.copy(textSize = it)) },
                )
                BackFontChips(back) { data.setBack(it) }
                ColorRow(
                    title = stringResource(R.string.back_text_color),
                    color = back.textColor,
                    onClick = { showTextColor = true },
                )
                ColorSwatches(
                    selected = back.textColor,
                    onPick = { data.setBack(back.copy(textColor = it)) },
                    onCustom = { showTextColor = true },
                )
                BackSlider(
                    label = stringResource(R.string.back_stroke_width),
                    value = back.strokeWidth,
                    range = 0f..LyricStyle.STROKE_MAX_DP,
                    onChange = { data.setBack(back.copy(strokeWidth = it)) },
                )
                ColorRow(
                    title = stringResource(R.string.back_stroke_color),
                    color = back.strokeColor,
                    onClick = { showStrokeColor = true },
                )
            }
        }
    }

    if (showTextColor) {
        ColorPickerDialog(
            initial = back.textColor,
            onDismiss = { showTextColor = false },
            onConfirm = {
                showTextColor = false
                data.setBack(back.copy(textColor = it))
            },
        )
    }
    if (showStrokeColor) {
        ColorPickerDialog(
            initial = back.strokeColor,
            onDismiss = { showStrokeColor = false },
            onConfirm = {
                showStrokeColor = false
                data.setBack(back.copy(strokeColor = it))
            },
        )
    }
}

// ── 二级页：背景与位置 ─────────────────────────────────────────────

@Composable
internal fun BackscreenBgPage(bottomPadding: Dp) {
    val data = LocalUiHub.current
    val navigator = LocalNavigator.current
    val back by data.back.collectAsStateWithLifecycle()
    var showBgColor by remember { mutableStateOf(false) }

    MiuixPage(
        title = stringResource(R.string.back_group_bg),
        navigationIcon = { BackButton { navigator.pop() } },
        bottomPadding = bottomPadding,
    ) {
        item { BackPreviewCard(back) }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.back_bg_enabled),
                    summary = stringResource(R.string.back_bg_enabled_summary),
                    checked = back.bgEnabled,
                    onCheckedChange = { data.setBack(back.copy(bgEnabled = it)) },
                )
                if (back.bgEnabled) {
                    ColorRow(
                        title = stringResource(R.string.back_bg_color),
                        color = back.bgColor,
                        onClick = { showBgColor = true },
                    )
                    ColorSwatches(
                        selected = back.bgColor,
                        onPick = { data.setBack(back.copy(bgColor = it)) },
                        onCustom = { showBgColor = true },
                    )
                    BackSlider(
                        label = stringResource(R.string.back_bg_alpha),
                        value = back.bgAlpha.toFloat(),
                        range = 0f..100f,
                        onChange = { data.setBack(back.copy(bgAlpha = it.toInt())) },
                    )
                    BackSlider(
                        label = stringResource(R.string.back_bg_radius),
                        value = back.bgRadius,
                        range = 0f..48f,
                        onChange = { data.setBack(back.copy(bgRadius = it)) },
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.back_position),
                    items = listOf(
                        stringResource(R.string.back_pos_top),
                        stringResource(R.string.back_pos_center),
                        stringResource(R.string.back_pos_bottom),
                    ),
                    selectedIndex = back.position.coerceIn(0, 2),
                    onSelectedIndexChange = { data.setBack(back.copy(position = it)) },
                )
                SwitchPreference(
                    title = stringResource(R.string.back_show_sub),
                    summary = stringResource(R.string.back_show_sub_summary),
                    checked = back.showSub,
                    onCheckedChange = { data.setBack(back.copy(showSub = it)) },
                )
            }
        }
    }

    if (showBgColor) {
        ColorPickerDialog(
            initial = back.bgColor,
            onDismiss = { showBgColor = false },
            onConfirm = {
                showBgColor = false
                data.setBack(back.copy(bgColor = it))
            },
        )
    }
}

// ── 二级页：显示方式 ───────────────────────────────────────────────

@Composable
internal fun BackscreenDisplayPage(bottomPadding: Dp) {
    val data = LocalUiHub.current
    val back by data.back.collectAsStateWithLifecycle()

    MiuixPage(
        title = stringResource(R.string.back_group_display),
        bottomPadding = bottomPadding,
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                OverlayDropdownPreference(
                    title = stringResource(R.string.back_mode),
                    items = listOf(
                        stringResource(R.string.back_mode_card),
                        stringResource(R.string.back_mode_overlay),
                    ),
                    selectedIndex = back.mode.coerceIn(0, 1),
                    onSelectedIndexChange = { data.setBack(back.copy(mode = it)) },
                )
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SwitchPreference(
                    title = stringResource(R.string.back_immersive),
                    summary = stringResource(R.string.back_immersive_summary),
                    checked = back.immersive,
                    onCheckedChange = { data.setBack(back.copy(immersive = it)) },
                )
                SwitchPreference(
                    title = stringResource(R.string.back_fullscreen),
                    summary = stringResource(R.string.back_fullscreen_summary),
                    checked = back.fullScreen,
                    onCheckedChange = { data.setBack(back.copy(fullScreen = it)) },
                )
            }
        }
        item { BackStatusCard(back) }
    }
}

// ── 共用小组件 ─────────────────────────────────────────────────────

@Composable
private fun BackPreviewCard(back: BackData) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        insideMargin = PaddingValues(12.dp),
    ) {
        BackPreview(back)
    }
}

@Composable
private fun BackSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    SliderPreference(
        title = label,
        value = value,
        valueRange = range,
        onValueChange = onChange,
    )
}

@Composable
private fun BackFontChips(back: BackData, onPick: (BackData) -> Unit) {
    Text(
        text = stringResource(R.string.back_typeface),
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StyleFonts.forEach { (labelRes, value) ->
            SelectableChip(
                label = stringResource(labelRes),
                selected = back.typefaceName == value,
                modifier = Modifier.weight(1f),
                onClick = { onPick(back.copy(typefaceName = value)) },
            )
        }
        SelectableChip(
            label = stringResource(R.string.font_custom),
            selected = back.typefaceName == "custom",
            modifier = Modifier.weight(1f),
            onClick = { onPick(back.copy(typefaceName = "custom")) },
        )
    }
}

/** 字体名 → 展示文案（与 StyleEditor 的 textStyleSummary 保持一致）。 */
@Composable
private fun backTypefaceLabel(name: String?): String = when (name) {
    "sans-serif" -> stringResource(R.string.font_sans)
    "serif" -> stringResource(R.string.font_serif)
    "monospace" -> stringResource(R.string.font_mono)
    "custom" -> stringResource(R.string.font_custom)
    else -> stringResource(R.string.font_system)
}

@Composable
private fun BackGroupRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(
                text = summary,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun BackGroupDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)),
    )
}

/** 「标题 + 色块」一行，点击打开取色器。 */
@Composable
private fun ColorRow(title: String, color: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 14.sp)
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(color)),
        )
    }
}

@Composable
private fun BackStatusCard(back: BackData) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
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
                    append(" · ")
                    append(back.detail)
                }
            }
        }
        Text(
            text = status,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(16.dp),
        )
    }
}

// ── 预览 ───────────────────────────────────────────────────────────

@Composable
private fun BackPreview(back: BackData) {
    val screenBg = Brush.verticalGradient(listOf(Color(0xFF3A4A5C), Color(0xFF7A8FA6)))
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .let {
                if (back.immersive) it.background(Color.Black) else it.background(screenBg)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 未解除限制时歌词从摄像头安全区之后开始（左边让出一列），右边照常留白。
                .padding(
                    start = if (back.fullScreen) 12.dp else 34.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
            verticalArrangement = when (back.position) {
                0 -> Arrangement.Top
                2 -> Arrangement.Bottom
                else -> Arrangement.Center
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(back.bgRadius.dp))
                    .background(
                        if (back.immersive || !back.bgEnabled) Color.Transparent
                        else Color(back.bgColor).copy(alpha = back.bgAlpha / 100f),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.back_preview_line),
                        fontSize = (back.textSize * 0.55f).sp,
                        fontWeight = when (back.weight) {
                            0 -> FontWeight.Bold
                            2 -> FontWeight.Light
                            else -> FontWeight.Normal
                        },
                        color = Color(back.textColor),
                        textAlign = TextAlign.Center,
                    )
                    if (back.showSub) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.back_preview_sub),
                            fontSize = (back.textSize * 0.35f).sp,
                            color = Color(back.textColor).copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = "19:20",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}