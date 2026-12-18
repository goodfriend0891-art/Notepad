package com.example.notepad.ui

import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notepad.FileDraft
import com.example.notepad.Incoming
import com.example.notepad.LoadResult
import com.example.notepad.data.Note
import com.example.notepad.loadDraft
import com.example.notepad.suggestedFileName
import com.example.notepad.writeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

val noteColors = listOf(
    Color(0xFFFFFFFF), // Default White
    Color(0xFFFFF9C4), // Soft Yellow
    Color(0xFFC8E6C9), // Mint Green
    Color(0xFFBBDEFB), // Sky Blue
    Color(0xFFF8BBD0), // Pastel Pink
    Color(0xFFE1BEE7)  // Lavender
)

// Show every file in the picker; unsupported (binary) files are rejected after picking.
private val openMimeTypes = arrayOf("*/*")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotepadApp(
    viewModel: NoteViewModel,
    incoming: Incoming? = null,
    onIncomingHandled: () -> Unit = {}
) {
    val notes by viewModel.notes.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var draft by remember { mutableStateOf<FileDraft?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun openUri(uri: Uri) {
        scope.launch {
            when (val result = withContext(Dispatchers.IO) { loadDraft(context, uri) }) {
                is LoadResult.Success -> {
                    editingNote = null
                    draft = result.draft
                    isCreatingNew = true
                }
                LoadResult.Unsupported ->
                    snackbarHostState.showSnackbar("Unsupported file type (not a text file)")
                LoadResult.TooLarge ->
                    snackbarHostState.showSnackbar("File is too large (max 5 MB)")
                LoadResult.Failed ->
                    snackbarHostState.showSnackbar("Couldn't open that file")
            }
        }
    }

    // File opened via "Open with" / share from another app
    LaunchedEffect(incoming) {
        val inc = incoming ?: return@LaunchedEffect
        onIncomingHandled()
        when {
            inc.uri != null -> openUri(inc.uri)
            inc.text != null -> {
                editingNote = null
                draft = FileDraft(title = inc.title.orEmpty(), content = inc.text)
                isCreatingNew = true
            }
        }
    }

    // File picked from inside the app
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) { /* read-only or not persistable: fine */ }
            openUri(uri)
        }
    }

    if (editingNote != null || isCreatingNew) {
        key(editingNote?.id, draft) {
            NoteEditorScreen(
                note = editingNote,
                draft = draft,
                onSave = { id, title, content, isPinned, colorIndex ->
                    viewModel.saveNote(id, title, content, isPinned, colorIndex)
                    editingNote = null
                    draft = null
                    isCreatingNew = false
                },
                onDelete = { noteToDelete ->
                    viewModel.deleteNote(noteToDelete)
                    editingNote = null
                    draft = null
                    isCreatingNew = false
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = "Note deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.restoreNote(noteToDelete)
                        }
                    }
                },
                onBack = {
                    editingNote = null
                    draft = null
                    isCreatingNew = false
                }
            )
        }
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("Notepad", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { openLauncher.launch(openMimeTypes) }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Open file")
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { draft = null; isCreatingNew = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Note")
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    placeholder = { Text("Search notes...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    singleLine = true
                )

                if (notes.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isEmpty()) "Tap + to create a note" else "No matching notes",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        verticalItemSpacing = 10.dp,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(notes, key = { it.id }) { note ->
                            NoteCard(
                                note = note,
                                onClick = { editingNote = note },
                                onTogglePin = { viewModel.togglePin(note) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoteCard(
    note: Note,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val bgColor = noteColors.getOrElse(note.colorIndex) { noteColors[0] }
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = note.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = "Pin Note",
                        tint = if (note.isPinned) Color.Black else Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (note.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.DarkGray,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = dateFormat.format(Date(note.updatedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    note: Note?,
    draft: FileDraft? = null,
    onSave: (Int, String, String, Boolean, Int) -> Unit,
    onDelete: (Note) -> Unit,
    onBack: () -> Unit
) {
    var title by remember { mutableStateOf(note?.title ?: draft?.title ?: "") }
    var content by remember { mutableStateOf(note?.content ?: draft?.content ?: "") }
    var isPinned by remember { mutableStateOf(note?.isPinned ?: false) }
    var colorIndex by remember { mutableIntStateOf(note?.colorIndex ?: 0) }
    // File this text was opened from / last saved to (null = never saved to a file)
    var sourceUri by remember { mutableStateOf(draft?.sourceUri) }
    val fileName = draft?.fileName // keeps the original extension (.py, .md, ...) for Save as
    var menuOpen by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bgColor = noteColors.getOrElse(colorIndex) { noteColors[0] }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    fun suggestedName() = fileName ?: suggestedFileName(title)

    val saveAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { writeText(context, uri, content) }
                if (ok) {
                    sourceUri = uri
                    toast("Saved to file")
                } else {
                    toast("Couldn't save file")
                }
            }
        }
    }

    fun saveToFile() {
        val target = sourceUri
        if (target == null) {
            saveAsLauncher.launch(suggestedName())
        } else {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { writeText(context, target, content) }
                if (ok) {
                    toast("Saved to file")
                } else {
                    toast("Can't write to the original file. Choose where to save.")
                    saveAsLauncher.launch(suggestedName())
                }
            }
        }
    }

    // True when editing a real file (opened from storage), not a database note
    val isFileMode = sourceUri != null && note == null

    fun saveFileAndClose() {
        val target = sourceUri ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { writeText(context, target, content) }
            if (ok) {
                toast("File saved")
                onBack()
            } else {
                toast("Can't write to this file. Use Save as…")
            }
        }
    }

    Scaffold(
        containerColor = bgColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bgColor),
                navigationIcon = {
                    IconButton(onClick = {
                        when {
                            isFileMode -> saveFileAndClose()
                            title.isNotBlank() || content.isNotBlank() ->
                                onSave(note?.id ?: 0, title, content, isPinned, colorIndex)
                            else -> onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save & Back", tint = Color.Black)
                    }
                },
                title = {},
                actions = {
                    IconButton(onClick = { isPinned = !isPinned }) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "Pin",
                            tint = Color.Black
                        )
                    }
                    IconButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, title)
                            putExtra(Intent.EXTRA_TEXT, "$title\n\n$content".trim())
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Note"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.Black)
                    }
                    IconButton(onClick = { saveToFile() }) {
                        Icon(Icons.Default.Save, contentDescription = "Save to file", tint = Color.Black)
                    }
                    IconButton(onClick = {
                        if (isFileMode) saveFileAndClose()
                        else onSave(note?.id ?: 0, title, content, isPinned, colorIndex)
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Save note", tint = Color.Black)
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = Color.Black)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Save as…") },
                                leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    saveAsLauncher.launch(suggestedName())
                                }
                            )
                            if (note != null) {
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete(note)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bgColor)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                noteColors.forEachIndexed { index, color ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable { colorIndex = index }
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (colorIndex == index) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Selected Color",
                                tint = Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (!isFileMode) {
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall, color = Color.Gray) },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Color.Black),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            TextField(
                value = content,
                onValueChange = { content = it },
                placeholder = { Text("Start typing...", color = Color.Gray) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.Black),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}
