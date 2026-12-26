package dev.example.bbdroid.ui.components

import dev.example.bbdroid.ui.theme.LocalBBShapes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.R
import dev.example.bbdroid.ui.theme.BB

/** Icon ids. Most are from the Subway set (CC BY 4.0, see third_party/subway-icons); `overflow`, `attach` and `star` are original. */
object BBIcons {
    val phone = R.drawable.ic_bb_phone
    val search = R.drawable.ic_bb_search
    val camera = R.drawable.ic_bb_camera
    val wifi = R.drawable.ic_bb_wifi
    val bluetooth = R.drawable.ic_bb_bluetooth
    val airplane = R.drawable.ic_bb_airplane
    val flashlight = R.drawable.ic_bb_flashlight
    val rotate = R.drawable.ic_bb_rotate
    val dnd = R.drawable.ic_bb_dnd
    val volume = R.drawable.ic_bb_volume
    val settings = R.drawable.ic_bb_settings
    val brightness = R.drawable.ic_bb_brightness
    val close = R.drawable.ic_bb_close
    val left = R.drawable.ic_bb_left
    val right = R.drawable.ic_bb_right
    val add = R.drawable.ic_bb_add
    val done = R.drawable.ic_bb_done
    val markRead = R.drawable.ic_bb_mark_read
    val reply = R.drawable.ic_bb_reply
    val send = R.drawable.ic_bb_send
    val mail = R.drawable.ic_bb_mail
    val hub = R.drawable.ic_bb_hub
    val delete = R.drawable.ic_bb_delete
    val message = R.drawable.ic_bb_message
    val other = R.drawable.ic_bb_other
    val contact = R.drawable.ic_bb_contact
    val web = R.drawable.ic_bb_web
    val widget = R.drawable.ic_bb_widget
    val palette = R.drawable.ic_bb_palette
    val overflow = R.drawable.ic_bb_overflow
    val attach = R.drawable.ic_bb_attach   // original
    val star = R.drawable.ic_bb_star       // original
}

@Composable
fun BBIcon(@DrawableRes id: Int, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = BB.Text, size: Dp = 22.dp) {
    Icon(painterResource(id), contentDescription, modifier.size(size), tint = tint)
}

/** Icon-only button with a 48 dp touch target. */
@Composable
fun IconAction(
    @DrawableRes id: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = BB.Text,
    size: Dp = 20.dp,
    onClick: () -> Unit,
) {
    Box(modifier.size(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        BBIcon(id, contentDescription, tint = tint, size = size)
    }
}

/** BB10 action-bar item: icon over a small label. Use inside a Row with weight for even spacing. */
@Composable
fun ActionItem(
    @DrawableRes id: Int,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = BB.Text,
    onClick: () -> Unit,
) {
    Column(
        modifier.clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BBIcon(id, null, tint = tint, size = 20.dp)
        Text(
            label, color = tint, fontSize = 10.sp, letterSpacing = 0.5.sp, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/** Flat BB10-style slider: thin track, cyan fill, small rounded-square thumb. Value in 0..1. */
@Composable
fun BBSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, description: String) {
    val onChange by rememberUpdatedState(onValueChange)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { onChange(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                fun at(x: Float) = ((x - 9.dp.toPx()) / (size.width - 18.dp.toPx())).coerceIn(0f, 1f)
                detectTapGestures { onChange(at(it.x)) }
            }
            .pointerInput(Unit) {
                fun at(x: Float) = ((x - 9.dp.toPx()) / (size.width - 18.dp.toPx())).coerceIn(0f, 1f)
                detectHorizontalDragGestures { change, _ -> change.consume(); onChange(at(change.position.x)) }
            },
    ) {
        val pad = 9.dp.toPx()
        val track = 3.dp.toPx()
        val cy = size.height / 2
        val x = pad + (size.width - 2 * pad) * value.coerceIn(0f, 1f)
        drawRect(BB.PanelBorder, Offset(pad, cy - track / 2), Size(size.width - 2 * pad, track))
        drawRect(BB.Accent, Offset(pad, cy - track / 2), Size(x - pad, track))
        val thumb = 18.dp.toPx()
        drawRoundRect(Color.White, Offset(x - thumb / 2, cy - thumb / 2), Size(thumb, thumb), CornerRadius(3.dp.toPx()))
        drawRoundRect(BB.Accent, Offset(x - thumb / 2 + 5.dp.toPx(), cy - 1.dp.toPx()), Size(thumb - 10.dp.toPx(), 2.dp.toPx()))
    }
}

/**
 * BB10-style text field: flat dark well, thin inner border that turns cyan with focus, optional leading icon.
 * Replaces Material's outlined field (floating label, pill corners), which looked stock.
 */
@Composable
fun BBTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    @DrawableRes leadingIcon: Int? = null,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
    singleLine: Boolean = true,
    minLines: Int = 1,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    /** Puts the cursor after text set from outside, instead of keeping it where it was (at the start for a new field). */
    cursorAtEnd: Boolean = false,
) {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // Same as BasicTextField's own String version, plus the cursor position.
    var field by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value))
    }
    val shown = when {
        field.text == value && !(cursorAtEnd && !focused) -> field
        cursorAtEnd -> field.copy(text = value, selection = androidx.compose.ui.text.TextRange(value.length))
        else -> field.copy(text = value)
    }
    androidx.compose.runtime.SideEffect { if (shown != field) field = shown }
    var lastText by androidx.compose.runtime.remember(value) { androidx.compose.runtime.mutableStateOf(value) }
    androidx.compose.foundation.text.BasicTextField(
        value = shown,
        onValueChange = {
            field = it
            if (lastText != it.text) { lastText = it.text; onValueChange(it.text) }
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = if (singleLine) 1 else 8,
        visualTransformation = visualTransformation,
        textStyle = androidx.compose.ui.text.TextStyle(color = BB.Text, fontSize = 16.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(BB.Accent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Row(
                Modifier
                    .background(BB.Background, LocalBBShapes.current.control)
                    .border(1.dp, if (focused) BB.Accent else BB.PanelBorder, LocalBBShapes.current.control)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (leadingIcon != null) {
                    BBIcon(leadingIcon, null, tint = if (focused) BB.Accent else BB.Muted, size = 18.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = BB.Muted, fontSize = 16.sp, maxLines = 1)
                    inner()
                }
            }
        },
    )
}
