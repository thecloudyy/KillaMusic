package com.killa.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.killa.music.ui.components.Divider
import com.killa.music.ui.components.KText
import com.killa.music.ui.theme.LocalKillaColors
import com.killa.music.ui.theme.OpenSans
import kotlinx.coroutines.launch

/** Renders the dialog that [DialogService] is currently waiting on, if any. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogHost(service: DialogService) {
    val request by service.request.collectAsStateWithLifecycle()
    val colors = LocalKillaColors.current

    when (val current = request) {
        null -> Unit

        is DialogRequest.ActionSheet -> {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val scope = rememberCoroutineScope()
            val finish: (String?) -> Unit = { value ->
                scope.launch {
                    sheetState.hide()
                    service.resolve(current, current.result, value)
                }
            }
            ModalBottomSheet(
                onDismissRequest = { service.resolve(current, current.result, null) },
                sheetState = sheetState,
                containerColor = colors.surface,
            ) {
                Column(Modifier.navigationBarsPadding()) {
                    KText(
                        current.title,
                        modifier = Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 12.dp),
                        size = 16.sp,
                        semibold = true,
                        maxLines = 2,
                    )
                    Divider()
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(current.options) { option ->
                            KText(
                                option,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { finish(option) }
                                    .padding(horizontal = 20.dp, vertical = 15.dp),
                                size = 16.sp,
                            )
                        }
                    }
                    Divider()
                    KText(
                        current.cancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { finish(null) }
                            .padding(horizontal = 20.dp, vertical = 15.dp),
                        size = 16.sp,
                        semibold = true,
                        color = colors.textMuted,
                    )
                }
            }
        }

        is DialogRequest.Confirm -> {
            AlertDialog(
                onDismissRequest = { service.resolve(current, current.result, false) },
                containerColor = colors.surface,
                title = { KText(current.title, size = 18.sp, semibold = true) },
                text = { KText(current.message, size = 15.sp, color = colors.textMuted) },
                confirmButton = {
                    DialogButton(current.accept) { service.resolve(current, current.result, true) }
                },
                dismissButton = {
                    DialogButton(current.cancel, muted = true) { service.resolve(current, current.result, false) }
                },
            )
        }

        is DialogRequest.Prompt -> {
            var text by remember(current) { mutableStateOf(current.initialValue.orEmpty()) }
            val focus = remember(current) { FocusRequester() }
            LaunchedEffect(current) { focus.requestFocus() }
            val submit = { service.resolve(current, current.result, text) }
            AlertDialog(
                onDismissRequest = { service.resolve(current, current.result, null) },
                containerColor = colors.surface,
                title = { KText(current.title, size = 18.sp, semibold = true) },
                text = {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= current.maxLength) text = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        label = { KText(current.message, size = 13.sp, color = colors.textMuted) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = OpenSans, fontSize = 15.sp, color = colors.text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.outline,
                            cursorColor = colors.accent,
                        ),
                    )
                },
                confirmButton = { DialogButton(current.accept) { submit() } },
                dismissButton = {
                    DialogButton(current.cancel, muted = true) { service.resolve(current, current.result, null) }
                },
            )
        }
    }
}

@Composable
private fun DialogButton(text: String, muted: Boolean = false, onClick: () -> Unit) {
    val colors = LocalKillaColors.current
    KText(
        text,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        size = 15.sp,
        semibold = true,
        color = if (muted) colors.textMuted else colors.accent,
    )
}
