package app.shopping.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.shopping.ui.theme.LocalAppColors

/** Shrinks slightly while pressed. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.92f else 1f, spring(stiffness = 900f), label = "press")
    return this.scale(s)
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(48.dp)
            .pressScale(source)
            .clickable(source, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = LocalAppColors.current.text, modifier = Modifier.size(26.dp))
    }
}

/** Outlined pill button in the text colour. No fill, shadow or elevation. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    val c = LocalAppColors.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .heightIn(min = 52.dp)
            .pressScale(source)
            .border(BorderStroke(1.5.dp, if (enabled) c.text else c.divider), shape)
            .then(if (filled) Modifier.drawBehind { drawRoundRect(c.text, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) } else Modifier)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> c.secondary
                filled -> c.background
                else -> c.text
            },
            textAlign = TextAlign.Center,
        )
    }
}

/** Plain text link-style action with a 48dp target. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .sizeIn(minHeight = 48.dp, minWidth = 48.dp)
            .pressScale(source)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = c.text)
    }
}

/** Underlined text field drawn in the theme colours. */
@Composable
fun LineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    onSubmit: () -> Unit = {},
    singleLine: Boolean = true,
    testTag: String? = null,
) {
    val c = LocalAppColors.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 4,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
        cursorBrush = SolidColor(c.text),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(imeAction = imeAction, keyboardType = keyboardType, autoCorrectEnabled = !password),
        keyboardActions = KeyboardActions(onAny = { onSubmit() }),
        modifier = modifier
            .heightIn(min = 52.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        decorationBox = { inner ->
            Column {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                    inner()
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 1.dp)
                        .drawBehind { drawLine(c.secondary, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
                )
            }
        },
    )
}

/**
 * Circle with an animated tick. [progress] 0 = empty circle, 1 = tick fully drawn.
 */
@Composable
fun TickCircle(progress: Float, color: Color, modifier: Modifier = Modifier, diameter: Dp = 26.dp) {
    Canvas(modifier.size(diameter)) {
        val stroke = 2.dp.toPx()
        val r = size.minDimension / 2 - stroke / 2
        drawCircle(color, radius = r, style = Stroke(width = stroke))
        if (progress > 0f) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.28f, h * 0.53f)
                lineTo(w * 0.44f, h * 0.68f)
                lineTo(w * 0.73f, h * 0.36f)
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val seg = Path()
            measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), seg, true)
            drawPath(seg, color, style = Stroke(width = stroke * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
