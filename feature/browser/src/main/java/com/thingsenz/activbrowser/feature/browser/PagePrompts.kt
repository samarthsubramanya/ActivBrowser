package com.thingsenz.activbrowser.feature.browser

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thingsenz.activbrowser.core.data.PagePrompt
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.LinkMenu
import com.thingsenz.activbrowser.core.ui.MenuItem
import kotlinx.coroutines.launch

/** One dialog for every kind of question: alert, confirm, text, list and login. */
@Composable
fun PromptDialog(prompt: PagePrompt, onClosed: () -> Unit) {
    var text by remember(prompt) { mutableStateOf(prompt.input.orEmpty()) }
    var password by remember(prompt) { mutableStateOf("") }
    var picked by remember(prompt) { mutableStateOf(prompt.choices.filter { it.selected }.map { it.id }.toSet()) }

    fun finish(answer: PagePrompt.Answer?) {
        prompt.answer(answer)
        onClosed()
    }

    AlertDialog(
        onDismissRequest = { finish(null) },
        title = { Text(prompt.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (prompt.message.isNotEmpty()) Text(prompt.message)
                if (prompt.input != null) {
                    val label = if (prompt.asksPassword) "User name" else null
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = label?.let { { Text(it) } })
                }
                if (prompt.asksPassword) {
                    OutlinedTextField(
                        password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    )
                }
                prompt.choices.forEach { choice ->
                    ChoiceRow(choice, choice.id in picked, prompt.multipleChoice) {
                        if (prompt.multipleChoice) {
                            picked = if (choice.id in picked) picked - choice.id else picked + choice.id
                        } else finish(PagePrompt.Answer(choiceIds = listOf(choice.id)))
                    }
                }
            }
        },
        confirmButton = {
            // A single-choice list answers as soon as you tap a row.
            if (prompt.choices.isEmpty() || prompt.multipleChoice) {
                TextButton(onClick = { finish(PagePrompt.Answer(text, password, picked.toList())) }) {
                    Text(prompt.confirmLabel)
                }
            }
        },
        dismissButton = if (!prompt.canCancel) null else {
            { TextButton(onClick = { finish(null) }) { Text(prompt.cancelLabel) } }
        },
    )
}

@Composable
private fun ChoiceRow(choice: PagePrompt.Choice, selected: Boolean, multiple: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(choice.enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multiple) Checkbox(selected, null, enabled = choice.enabled)
        else RadioButton(selected, null, enabled = choice.enabled)
        Text(choice.label, Modifier.padding(start = 12.dp))
    }
}

/** Long-press menu for links and images. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkSheet(browser: BrowserState, menu: LinkMenu, onClose: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val incognito = browser.current?.incognito == true

    fun copy(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Link", text)))
            onClose()
        }
    }

    ModalBottomSheet(onDismissRequest = onClose) {
        Text(
            menu.link ?: menu.image.orEmpty(), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
        )
        menu.link?.let { link ->
            MenuItem(Icons.Default.Add, "Open in new tab") { onClose(); browser.newTab(link) }
            if (!incognito) MenuItem(Icons.Default.VisibilityOff, "Open in incognito tab") {
                onClose()
                browser.newTab(link, incognito = true)
            }
            MenuItem(Icons.Default.ContentCopy, "Copy link") { copy(link) }
            MenuItem(Icons.Default.Share, "Share link") { onClose(); share(context, link) }
        }
        menu.image?.let { image ->
            MenuItem(Icons.Default.Image, "Open image in new tab") { onClose(); browser.newTab(image) }
            MenuItem(Icons.Default.ContentCopy, "Copy image address") { copy(image) }
        }
    }
}