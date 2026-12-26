package com.blushstudio.draw.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.ProjectStore
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.ListRow
import com.blushstudio.draw.ui.kit.Sheet
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt

private enum class Step { Menu, Rename, Delete }

/** What you can do with one drawing: open its time-lapse, favorite, rename, copy or delete it. */
@Composable
fun ProjectMenu(
    info: ProjectStore.Info,
    onDismiss: () -> Unit,
    onTimelapse: () -> Unit,
    onFavorite: () -> Unit,
    onRename: (String) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = Blush.colors
    var step by remember { mutableStateOf(Step.Menu) }
    // the old name starts selected, so typing replaces it
    var name by remember { mutableStateOf(TextFieldValue(info.name, TextRange(0, info.name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(step) { if (step == Step.Rename) runCatching { focus.requestFocus() } }
    BackHandler { if (step == Step.Menu) onDismiss() else step = Step.Menu }
    Sheet(onDismiss, bottom = false) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.l).widthIn(max = 380.dp).fillMaxWidth()
                .panel(RoundedCornerShape(Corner.l)).pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState()).padding(vertical = Space.xs),
        ) {
            Txt(info.name, BlushType.d3, Modifier.padding(horizontal = Space.m, vertical = Space.s), maxLines = 1)
            when (step) {
                Step.Menu -> {
                    ListRow(BlushIcons.Eye, "Watch time-lapse", onClick = onTimelapse, trailing = {})
                    ListRow(if (info.favorite) BlushIcons.Heart else BlushIcons.HeartFilled, if (info.favorite) "Remove from favorites" else "Add to favorites", onClick = onFavorite, trailing = {})
                    ListRow(BlushIcons.Text, "Rename", onClick = { step = Step.Rename }, trailing = {})
                    ListRow(BlushIcons.Copy, "Make a copy", onClick = onDuplicate, trailing = {})
                    ListRow(BlushIcons.Trash, "Delete", onClick = { step = Step.Delete }, tint = c.danger, trailing = {})
                }
                Step.Rename -> Column(Modifier.padding(horizontal = Space.m, vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(Corner.m)).background(c.field).padding(Space.m)) {
                        BasicTextField(
                            value = name, onValueChange = { if (it.text.length <= 40) name = it }, singleLine = true,
                            textStyle = BlushType.t1.copy(color = c.ink), cursorBrush = SolidColor(c.acc),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onRename(name.text) }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Btn("Cancel", onDismiss, Modifier.weight(1f), ButtonKind.Secondary)
                        Btn("Save", { onRename(name.text) }, Modifier.weight(1f), description = "Save name")
                    }
                }
                Step.Delete -> Column(Modifier.padding(horizontal = Space.m, vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Txt("This deletes the drawing and its time-lapse for good. It can't be undone.", BlushType.t3)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Btn("Keep it", onDismiss, Modifier.weight(1f), ButtonKind.Secondary)
                        Btn("Delete", onDelete, Modifier.weight(1f), ButtonKind.Danger)
                    }
                }
            }
        }
    }
}
