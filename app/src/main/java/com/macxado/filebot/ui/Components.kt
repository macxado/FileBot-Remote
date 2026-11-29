package com.macxado.filebot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.macxado.filebot.R
import com.macxado.filebot.ui.theme.LocalLook

// ================================================================ small helpers

@Composable fun icon(id: Int) = painterResource(id)

fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

fun copyText(c: Context, label: String, text: String) {
    (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
    if (Build.VERSION.SDK_INT < 33) toast(c, c.getString(R.string.copied))
}

fun pasteText(c: Context): String? = try {
    val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    if (cm.hasPrimaryClip() && cm.primaryClip!!.itemCount > 0) cm.primaryClip!!.getItemAt(0).coerceToText(c)?.toString() else null
} catch (_: Exception) { null }

/** Blurs what is behind a dialog window (Android 12+ compositor blur, only when the system allows it). */
@Composable
fun BlurBehind(radiusDp: Int = 22) {
    val glass = LocalLook.current.glass
    val view = LocalView.current
    LaunchedEffect(glass) {
        if (!glass || Build.VERSION.SDK_INT < 31) return@LaunchedEffect
        val w = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        val wm = view.context.getSystemService(WindowManager::class.java)
        if (wm?.isCrossWindowBlurEnabled != true) return@LaunchedEffect
        w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        w.attributes = w.attributes.apply { blurBehindRadius = (radiusDp * view.resources.displayMetrics.density).toInt() }
        w.setDimAmount(0.3f)
    }
}

// ================================================================ containers

/** M3 card; with the glass effect it is translucent with a thin light edge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: PaddingValues = PaddingValues(16.dp), art: String? = null, backdrop: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val glass = LocalLook.current.glass
    val i = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressScale(i, 0.985f).combinedClickable(i, androidx.compose.material3.ripple(), onClick = onClick) else Modifier),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (glass) BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)) else null,
    ) {
        if (art == null && backdrop == null) Column(Modifier.padding(padding), content = content)
        else Box { CardArt(backdrop, art, Modifier.matchParentSize()); Column(Modifier.padding(padding), content = content) }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

/** Squircle tonal icon badge used in list rows. */
@Composable
fun Badge(iconId: Int, bg: Color = MaterialTheme.colorScheme.secondaryContainer, tint: Color = MaterialTheme.colorScheme.onSecondaryContainer, size: Int = 40) {
    Box(Modifier.size(size.dp).background(bg, RoundedCornerShape((size * 0.3f).dp)), contentAlignment = Alignment.Center) {
        Icon(icon(iconId), null, Modifier.size((size * 0.55f).dp), tint = tint)
    }
}

/** List row: leading badge, overline/title/subtitle, trailing content. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    sub: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    titleLines: Int = 2,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val glass = LocalLook.current.glass
    val i = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val clickable = onClick != null || onLongClick != null
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).then(if (clickable) Modifier.pressScale(i, 0.98f) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (glass && !selected) BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)) else null,
    ) {
        Row(
            Modifier.then(if (clickable) Modifier.combinedClickable(i, androidx.compose.material3.ripple(), onLongClick = onLongClick, onClick = onClick ?: {}) else Modifier)
                .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                if (overline != null) Text(overline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
}

@Composable
fun ToggleRow(title: String, sub: String?, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange)
    }
}

/** Empty / error state with icon, title, message and optional action. */
@Composable
fun EmptyState(iconId: Int, title: String, msg: String? = null, action: String? = null, modifier: Modifier = Modifier, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        // hero icon: accent gradient disc with a soft glow
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.size(120.dp).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), Color.Transparent)), CircleShape))
            Box(Modifier.size(76.dp).background(accentBrush(), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon(iconId), null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (!msg.isNullOrEmpty()) Text(msg, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            androidx.compose.material3.FilledTonalButton(onAction) { Text(action) }
        }
    }
}

@Composable
fun Loading(label: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        if (label != null) Text(label, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Search bar with paste and clear buttons. */
@Composable
fun SearchField(value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onSearch: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // searching closes the keyboard so the results are visible
    fun search(q: String) { kb?.hide(); focus.clearFocus(); onSearch?.invoke(q) }
    TextField(
        value, onValue, modifier.fillMaxWidth(),
        placeholder = { Text(hint, maxLines = 1) },
        leadingIcon = { Icon(icon(R.drawable.ic_search), null) },
        trailingIcon = {
            Row {
                IconButton({ pasteText(ctx)?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }?.let { onValue(it); if (onSearch != null) search(it) } }) {
                    Icon(icon(R.drawable.ic_paste), stringResource(R.string.paste))
                }
                IconButton({ onValue("") }, enabled = value.isNotEmpty(), modifier = Modifier.alpha(if (value.isEmpty()) 0.4f else 1f)) {
                    Icon(icon(R.drawable.ic_close), stringResource(R.string.clear))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
        keyboardOptions = KeyboardOptions(imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Done),
        keyboardActions = KeyboardActions(onSearch = { search(value) }),
    )
}

/** Single-choice chips in a horizontal row. */
@Composable
fun ChoiceChips(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected == value, { onSelect(value) }, { Text(label) },
                leadingIcon = if (selected == value) ({ Icon(icon(R.drawable.ic_check), null, Modifier.size(18.dp)) }) else null)
        }
    }
}

/** Action button: icon in a tonal circle with a short label below (shared width). */
@Composable
fun RowScope.ActionTile(iconId: Int, label: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).bounceClick(onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp, 40.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
            Icon(icon(iconId), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
    }
}


// ================================================================ dialogs

/** Simple message dialog (symmetric: centered title/text, equal-width buttons). */
@Composable
fun MessageDialog(title: String, text: String, onDismiss: () -> Unit, confirm: String = stringResource(R.string.ok), onConfirm: () -> Unit = onDismiss,
                  dismiss: String? = null, neutral: String? = null, onNeutral: (() -> Unit)? = null, iconId: Int? = null, danger: Boolean = false) {
    val btns = mutableListOf<DlgBtn>()
    if (dismiss != null) btns += DlgBtn(dismiss) { onDismiss() }
    btns += DlgBtn(confirm, if (danger) 2 else 1) { onDismiss(); onConfirm() }
    GlassDialog(onDismiss, title, iconId, btns, neutral = if (neutral != null && onNeutral != null) DlgBtn(neutral, 3) { onDismiss(); onNeutral() } else null) {
        DialogText(text)
    }
}

/** Dialog with one text field; the keyboard opens and the name (without extension) is preselected. onConfirm must close it. */
@Composable
fun TextFieldDialog(title: String, label: String, initial: String, confirm: String, onDismiss: () -> Unit, selectUntilDot: Boolean = false,
                    supporting: String? = null, iconId: Int? = R.drawable.ic_edit, onConfirm: (String) -> Unit) {
    val dot = if (selectUntilDot) initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length else initial.length
    var v by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, dot))) }
    val focus = remember { FocusRequester() }
    GlassDialog(onDismiss, title, iconId, listOf(
        DlgBtn(stringResource(R.string.cancel)) { onDismiss() },
        DlgBtn(confirm, 1, enabled = v.text.isNotBlank()) { onConfirm(v.text.trim()) },
    ), scroll = false) {
        if (supporting != null) DialogText(supporting, Modifier.padding(bottom = 12.dp))
        OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text(label) }, shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (v.text.isNotBlank()) onConfirm(v.text.trim()) }))
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Small tag ("TV show" / "Movie"). */
@Composable
fun Tag(text: String, movie: Boolean) {
    val bg = if (movie) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (movie) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Text(text, Modifier.background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Medium)
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun FullCenter(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }

/** Squircle tile with a vivid gradient and a white icon (folders, videos…). */
@Composable
fun GradientTile(iconId: Int, a: Color, b: Color, size: Int = 42) {
    Box(Modifier.size(size.dp).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(a, b)), RoundedCornerShape((size * 0.3f).dp)),
        contentAlignment = Alignment.Center) { Icon(icon(iconId), null, Modifier.size((size * 0.52f).dp), tint = Color.White) }
}
