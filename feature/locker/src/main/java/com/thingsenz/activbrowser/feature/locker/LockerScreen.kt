package com.thingsenz.activbrowser.feature.locker

import android.app.Activity
import android.content.ClipData
import android.graphics.Bitmap
import android.os.PersistableBundle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thingsenz.activbrowser.core.ui.EmptyState
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.ScreenFrame
import com.thingsenz.activbrowser.core.vault.LockerItem
import com.thingsenz.activbrowser.core.vault.LockerKind
import java.security.SecureRandom
import kotlinx.coroutines.launch

@Composable
fun LockerScreen(viewModel: LockerViewModel, onOpenPrivately: (url: String) -> Unit, onBack: () -> Unit) {
    val activity = LocalActivity.current ?: return
    // Not collectAsStateWithLifecycle: that pauses in the background, and old items could flash up on return.
    val items by viewModel.items.collectAsState()
    val unlocked = items
    var filter by remember { mutableStateOf<LockerKind?>(null) }
    var editing by remember { mutableStateOf<LockerItem?>(null) }
    var viewing by remember { mutableStateOf<LockerItem?>(null) }
    var destroying by remember { mutableStateOf(false) }

    // Asks for the fingerprint right away, and locks again however you leave this screen.
    DisposableEffect(Unit) {
        viewModel.onOpened(activity)
        onDispose { viewModel.onClosed() }
    }
    LaunchedEffect(unlocked == null) {
        if (unlocked == null) { editing = null; viewing = null } // locked: close everything readable
    }

    val filePicker = rememberLauncherForActivityResult(OpenDocument()) { file ->
        if (file != null) viewModel.addFile(activity, file)
    }

    ScreenFrame(
        title = "Safe Locker",
        onBack = onBack,
        actions = {
            if (viewModel.exists) {
                IconAction(Icons.Default.DeleteForever, "Destroy locker") { destroying = true }
            }
        },
        floatingButton = {
            if (unlocked != null) AddButton(
                onNew = { editing = LockerItem(it, "") },
                onFile = {
                    viewModel.onPickerOpened()
                    filePicker.launch(arrayOf("*/*"))
                },
            )
        },
    ) {
        if (unlocked == null) LockedView(onUnlock = { viewModel.unlock(activity) })
        else Column {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(filter == null, { filter = null }, { Text("All") })
                LockerKind.entries.forEach { FilterChip(filter == it, { filter = it }, { Text(it.label) }) }
            }
            val shown = unlocked.filter { filter == null || it.kind == filter }
            if (shown.isEmpty()) EmptyState(Icons.Default.Lock, "Nothing here yet. Use + to add something.")
            else LazyColumn {
                items(shown, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.title, maxLines = 1) },
                        supportingContent = { Text(item.user.ifEmpty { item.url.ifEmpty { item.kind.label } }, maxLines = 1) },
                        leadingContent = { Icon(iconOf(item.kind), null) },
                        modifier = Modifier.clickable { viewing = item },
                    )
                }
            }
        }
    }

    viewing?.let { item ->
        ItemDialog(
            viewModel, activity, item, onOpenPrivately,
            onClose = { viewing = null }, onEdit = { viewing = null; editing = item },
        )
    }
    editing?.let { item ->
        EditDialog(item, onCancel = { editing = null }) { changed ->
            editing = null
            viewModel.save(activity, changed)
        }
    }
    if (destroying) AlertDialog(
        onDismissRequest = { destroying = false },
        title = { Text("Destroy the Safe Locker?") },
        text = { Text("Every password, note, bookmark and file in it is lost forever. Nobody can bring them back.") },
        confirmButton = { TextButton(onClick = { destroying = false; viewModel.destroy(); onBack() }) { Text("Destroy") } },
        dismissButton = { TextButton(onClick = { destroying = false }) { Text("Cancel") } },
    )
}

private fun iconOf(kind: LockerKind) = when (kind) {
    LockerKind.PASSWORD -> Icons.Default.Key
    LockerKind.BOOKMARK -> Icons.Default.Star
    LockerKind.NOTE -> Icons.AutoMirrored.Filled.Notes
    LockerKind.FILE -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
private fun LockedView(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            "Everything in here is encrypted with a key inside this phone. If you remove the screen lock, " +
                    "reset the phone or uninstall the app, the contents are lost, so keep a copy of what matters.",
            textAlign = TextAlign.Center,
        )
        Button(onClick = onUnlock) { Text("Unlock") }
    }
}

@Composable
private fun AddButton(onNew: (LockerKind) -> Unit, onFile: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FloatingActionButton(onClick = { open = true }) { Icon(Icons.Default.Add, "Add") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Password") }, { open = false; onNew(LockerKind.PASSWORD) })
            DropdownMenuItem({ Text("Bookmark") }, { open = false; onNew(LockerKind.BOOKMARK) })
            DropdownMenuItem({ Text("Note") }, { open = false; onNew(LockerKind.NOTE) })
            DropdownMenuItem({ Text("File") }, { open = false; onFile() })
        }
    }
}

@Composable
private fun ItemDialog(
    viewModel: LockerViewModel, activity: Activity, item: LockerItem,
    onOpenPrivately: (String) -> Unit, onClose: () -> Unit, onEdit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var reveal by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(CreateDocument(item.mimeType.ifEmpty { "application/octet-stream" })) { target ->
        if (target != null) viewModel.exportFile(activity, item, target)
    }
    if (item.kind == LockerKind.FILE) LaunchedEffect(item.id) { picture = viewModel.preview(activity, item) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (item.url.isNotEmpty()) Text(item.url)
                if (item.user.isNotEmpty()) Text("User: ${item.user}")
                if (item.kind == LockerKind.PASSWORD) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (reveal) item.secret else "••••••••", Modifier.weight(1f))
                    IconAction(Icons.Default.Visibility, if (reveal) "Hide password" else "Show password") { reveal = !reveal }
                }
                if (item.kind == LockerKind.NOTE) Text(item.secret)
                picture?.let { Image(it.asImageBitmap(), item.title, Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = {
            when (item.kind) {
                LockerKind.PASSWORD -> TextButton(onClick = {
                    scope.launch {
                        clipboard.setClipEntry(secretClip(item.secret))
                        onClose()
                    }
                }) { Text("Copy password") }
                LockerKind.BOOKMARK -> TextButton(onClick = { onOpenPrivately(item.url) }) { Text("Open privately") }
                LockerKind.FILE -> TextButton(onClick = {
                    viewModel.onPickerOpened()
                    exporter.launch(item.title)
                }) { Text("Export") }
                LockerKind.NOTE -> TextButton(onClick = onClose) { Text("Close") }
            }
        },
        dismissButton = {
            TextButton(onClick = { onClose(); viewModel.delete(activity, item) }) { Text("Delete") }
            if (item.kind != LockerKind.FILE) TextButton(onClick = onEdit) { Text("Edit") }
        },
    )
}

/** Marked as sensitive, so Android 13+ hides it in the clipboard preview. */
private fun secretClip(text: String): ClipEntry {
    val clip = ClipData.newPlainText("Password", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    return ClipEntry(clip)
}

@Composable
private fun EditDialog(item: LockerItem, onCancel: () -> Unit, onSave: (LockerItem) -> Unit) {
    var draft by remember { mutableStateOf(item) }
    var reveal by remember { mutableStateOf(false) }
    val isPassword = item.kind == LockerKind.PASSWORD
    val isComplete = draft.title.isNotBlank() && (item.kind != LockerKind.BOOKMARK || draft.url.isNotBlank())

    @Composable
    fun Field(label: String, value: String, onChange: (String) -> Unit) =
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(item.kind.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Field("Title", draft.title) { draft = draft.copy(title = it) }
                if (item.kind != LockerKind.NOTE) Field("Address", draft.url) { draft = draft.copy(url = it) }
                if (isPassword) {
                    Field("User name", draft.user) { draft = draft.copy(user = it) }
                    OutlinedTextField(
                        draft.secret, { draft = draft.copy(secret = it) }, Modifier.fillMaxWidth(),
                        label = { Text("Password") }, singleLine = true,
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconAction(Icons.Default.Casino, "Create a strong password") {
                                draft = draft.copy(secret = strongPassword())
                                reveal = true
                            }
                        },
                    )
                }
                if (item.kind == LockerKind.NOTE) {
                    OutlinedTextField(
                        draft.secret, { draft = draft.copy(secret = it) }, Modifier.fillMaxWidth(),
                        label = { Text("Note") }, minLines = 5,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }, enabled = isComplete) { Text("Save") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

private fun strongPassword(): String {
    // Without look-alikes such as l, 1, O and 0.
    val letters = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789-_!%+"
    val random = SecureRandom() // Kotlin's normal Random is predictable
    return String(CharArray(20) { letters[random.nextInt(letters.length)] })
}