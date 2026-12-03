package app.shopping.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.shopping.ThemeState
import app.shopping.ui.theme.LocalAppColors
import app.shopping.ui.theme.LocalMotionScale
import app.shopping.ui.theme.Palette
import app.shopping.ui.theme.ms

@Composable
fun SettingsPanel(
    visible: Boolean,
    theme: ThemeState,
    listTitle: String?,
    providerLabel: String,
    version: String,
    onClose: () -> Unit,
    onPreset: (String) -> Unit,
    onCustomText: (Long?) -> Unit,
    onSwitchList: () -> Unit,
    onSwitchProvider: () -> Unit,
    onSignOut: () -> Unit,
) {
    val c = LocalAppColors.current
    val scale = LocalMotionScale.current
    if (visible) BackHandler(onBack = onClose)

    AnimatedVisibility(visible, enter = fadeIn(tween(scale.ms(200))), exit = fadeOut(tween(scale.ms(200)))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(c.background.copy(alpha = 0.7f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val maxH = maxHeight
        AnimatedVisibility(
            visible,
            enter = slideInVertically(
                if (scale == 0f) tween(0) else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { it },
            exit = slideOutVertically(tween(scale.ms(220))) { it },
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxH * 0.92f)
                    .background(c.background)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .testTag("settings"),
            ) {
                HorizontalDivider(color = c.divider)
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, color = c.text, modifier = Modifier.weight(1f))
                    IconAction(Icons.Filled.Close, "Close settings", onClose, Modifier.testTag("close_settings"))
                }
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ThemeSection(theme, onPreset, onCustomText)
                    HorizontalDivider(color = c.divider)
                    Section("List") {
                        Text(listTitle ?: "No list selected", style = MaterialTheme.typography.bodyLarge, color = c.text)
                        TextAction("Switch or create list", onSwitchList, Modifier.testTag("switch_list"))
                    }
                    HorizontalDivider(color = c.divider)
                    Section("Service") {
                        Text(providerLabel, style = MaterialTheme.typography.bodyLarge, color = c.text)
                        TextAction("Switch service", onSwitchProvider, Modifier.testTag("switch_provider"))
                        TextAction("Sign out", onSignOut, Modifier.testTag("sign_out"))
                    }
                    HorizontalDivider(color = c.divider)
                    Text("Version $version", style = MaterialTheme.typography.bodyMedium, color = c.secondary,
                        modifier = Modifier.padding(bottom = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val c = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = c.secondary)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSection(theme: ThemeState, onPreset: (String) -> Unit, onCustomText: (Long?) -> Unit) {
    val haptics = rememberHaptics()
    Section("Theme") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Palette.presets.forEach { p ->
                SplitSwatch(
                    background = Color(p.background),
                    text = Color(p.text),
                    selected = p.id == theme.presetId,
                    label = p.name,
                    tag = "preset_${p.id}",
                ) {
                    haptics.tick()
                    onPreset(p.id)
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Section("Text colour") {
        val bg = theme.background
        val options = remember(bg) { Palette.swatchesFor(bg) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SplitSwatch(
                background = Color(bg), text = Color(theme.preset.text), selected = theme.customText == null,
                label = "Theme default", tag = "text_default",
            ) {
                haptics.tick()
                onCustomText(null)
            }
            options.filter { it != theme.preset.text }.forEach { argb ->
                SplitSwatch(
                    background = Color(bg), text = Color(argb), selected = theme.customText == argb,
                    label = "Text colour #%06X".format(argb and 0xFFFFFF), tag = "text_%06X".format(argb and 0xFFFFFF),
                    full = true,
                ) {
                    haptics.tick()
                    onCustomText(argb)
                }
            }
        }
    }
}

/**
 * A circle split diagonally: top-left the background colour, bottom-right the text colour.
 * [full] draws a text-colour dot on the background instead (custom text swatches).
 * Selected: an outer ring and a small check.
 */
@Composable
private fun SplitSwatch(
    background: Color,
    text: Color,
    selected: Boolean,
    label: String,
    tag: String,
    full: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalAppColors.current
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(52.dp)
            .pressScale(source)
            .clickable(source, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(52.dp)) {
            val r = size.minDimension / 2 - 6.dp.toPx()
            val center = Offset(size.width / 2, size.height / 2)
            if (full) {
                drawCircle(background, r, center)
                drawCircle(text, r * 0.55f, center)
            } else {
                val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
                clipPath(circle) {
                    drawRect(background)
                    val tri = Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(tri, text)
                }
            }
            // Thin outline so the background half is visible on the same background.
            drawCircle(c.divider, r, center, style = Stroke(1.dp.toPx()))
            if (selected) {
                drawCircle(c.text, r + 4.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                // Small check badge, bottom-right.
                val bc = Offset(center.x + r * 0.72f, center.y + r * 0.72f)
                val br = 8.dp.toPx()
                drawCircle(c.text, br, bc)
                val p = Path().apply {
                    moveTo(bc.x - br * 0.45f, bc.y + br * 0.02f)
                    lineTo(bc.x - br * 0.1f, bc.y + br * 0.36f)
                    lineTo(bc.x + br * 0.48f, bc.y - br * 0.32f)
                }
                drawPath(p, c.background, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}
