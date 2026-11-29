package cn.qxfly.aod.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import cn.qxfly.aod.R
import cn.qxfly.aod.ui.base.MiuixPage
import cn.qxfly.aod.ui.core.BackData
import cn.qxfly.aod.ui.core.LocalUiHub
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 背屏歌词页（底部标签「背屏」）。
 *
 * 结构：总开关 → 显示方式（系统音乐卡 / 自绘浮层）→ 音乐卡说明 →
 * 浮层样式（位置 / 字号 / 文字颜色 / 背景 / 翻译 / 沉浸）→ 背屏进程状态。
 * 改动即时写入 provider，背屏进程按轮询生效，不需要「保存」按钮。
 */
@Composable
fun BackscreenPage(bottomPadding: Dp) {
    val data = LocalUiHub.current
    val back by data.back.collectAsStateWithLifecycle()
    var showTextColor by remember { mutableStateOf(false) }
    var showBgColor by remember { mutableStateOf(false) }
    var showStrokeColor by remember { mutableStateOf(false) }

    MiuixPage(
        title = stringResource(R.string.backscreen_page_title),
        subtitle = stringResource(R.string.backscreen_page_subtitle),
        bottomPadding = bottomPadding,
    ) {
        // ── 总开关 ──────────────────────────────────────────────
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
            // ── 显示方式 ────────────────────────────────────────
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
                    Text(
                        text = stringResource(
                            if (back.mode == 1) R.string.back_mode_overlay_summary
                            else R.string.back_mode_card_summary,
                        ),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    if (back.mode == 0) {
                        // 已经自动实现：播放 → 建卡并弹出，停止 → 收回。
                        Text(
                            text = stringResource(R.string.back_card_auto_summary),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // ── 样式（两种方式共用：浮层直接用它绘制；音乐卡模式只影响卡片外的浮层备用样式）──
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    // 预览放在最上面：改字号 / 颜色 / 背景时立刻看到效果（与外观页一致）。
                    Column(Modifier.padding(12.dp)) {
                        BackPreview(back)
                    }
                }
            }
            // ── 位置与字号 ──────────────────────────────────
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
                    BackSlider(
                        label = stringResource(R.string.back_text_size),
                        value = back.textSize,
                        range = 12f..40f,
                        suffix = "sp",
                        onChange = { data.setBack(back.copy(textSize = it)) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.back_show_sub),
                        summary = stringResource(R.string.back_show_sub_summary),
                        checked = back.showSub,
                        onCheckedChange = { data.setBack(back.copy(showSub = it)) },
                    )
                    ColorRow(
                        title = stringResource(R.string.back_text_color),
                        color = back.textColor,
                        onClick = { showTextColor = true },
                    )
                    // 与息屏歌词同一套颜色预设
                    ColorSwatches(
                        selected = back.textColor,
                        onPick = { data.setBack(back.copy(textColor = it)) },
                        onCustom = { showTextColor = true },
                    )
                }
            }
            // ── 背景底衬 ────────────────────────────────────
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
                            suffix = "%",
                            onChange = { data.setBack(back.copy(bgAlpha = it.toInt())) },
                        )
                        BackSlider(
                            label = stringResource(R.string.back_bg_radius),
                            value = back.bgRadius,
                            range = 0f..48f,
                            suffix = "dp",
                            onChange = { data.setBack(back.copy(bgRadius = it)) },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.back_fullscreen),
                        summary = stringResource(R.string.back_fullscreen_summary),
                        checked = back.fullScreen,
                        onCheckedChange = { data.setBack(back.copy(fullScreen = it)) },
                    )
                    SwitchPreference(
                        title = stringResource(R.string.back_immersive),
                        summary = stringResource(R.string.back_immersive_summary),
                        checked = back.immersive,
                        onCheckedChange = { data.setBack(back.copy(immersive = it)) },
                    )
                }
            }
            // ── 字体 / 描边（与息屏歌词同一套渲染代码，各存一份设置）──
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    BackLabel(stringResource(R.string.back_typeface))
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
                                onClick = { data.setBack(back.copy(typefaceName = value)) },
                            )
                        }
                        SelectableChip(
                            label = stringResource(R.string.font_custom),
                            selected = back.typefaceName == "custom",
                            modifier = Modifier.weight(1f),
                            onClick = { data.setBack(back.copy(typefaceName = "custom")) },
                        )
                    }
                    BackSlider(
                        label = stringResource(R.string.back_stroke_width),
                        value = back.strokeWidth,
                        range = 0f..4f,
                        suffix = "dp",
                        onChange = { data.setBack(back.copy(strokeWidth = it)) },
                    )
                    ColorRow(
                        title = stringResource(R.string.back_stroke_color),
                        color = back.strokeColor,
                        onClick = { showStrokeColor = true },
                    )
                }
            }

            // ── 背屏进程状态 ────────────────────────────────────
            item {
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
                                append('\n')
                                append(stringResource(R.string.back_status_detail, back.detail))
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

/** 「标签」小标题：页面内分组的轻量标题。 */
@Composable
private fun BackLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
    )
}

/** 简化的滑条行：标签 + 当前值，下面一条滑条（背屏页控件少，不需要输入框）。 */
@Composable
private fun BackSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    suffix: String,
    onChange: (Float) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 14.sp)
            Text(
                text = if (suffix == "%") "${value.toInt()}%" else "${value.toInt()} $suffix",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        top.yukonga.miuix.kmp.basic.Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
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

/**
 * 浮层预览：等比缩小的背屏（976×596），按当前设置画一帧歌词。
 * 背景用渐变模拟壁纸，方便看清底衬与文字颜色的对比。
 */
@Composable
private fun BackPreview(back: BackData) {
    val screenBg = Brush.verticalGradient(listOf(Color(0xFF3A4A5C), Color(0xFF7A8FA6)))
    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(screenBg),
    ) {
        if (back.immersive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(back.bgColor).copy(alpha = back.bgAlpha / 100f)),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = when (back.position) {
                0 -> Arrangement.Top
                2 -> Arrangement.Bottom
                else -> Arrangement.Center
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val textSize = (back.textSize * 0.55f).sp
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
                        fontSize = textSize,
                        fontWeight = FontWeight.Bold,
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
        // 右上的「时钟」占位，模拟真实背屏布局
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = "19:20",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}
