package com.twaldow.koe.ui.folders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.ui.theme.LocalKoeTheme
import com.twaldow.koe.ui.theme.colorHex
import com.twaldow.koe.util.describeError
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private fun parseColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

private fun colorToHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

private const val TAG = "FolderManagementScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderManagementScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    folderRepository: FolderRepository = FolderRepository(),
    todoRepository: TodoRepository = TodoRepository(),
) {
    val uiState by mainViewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var editingFolder by remember { mutableStateOf<Folder?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // null = kein Dialog offen. openTodoCount == 0 -> einfache Ja/Nein-Rückfrage,
    // sonst der Verschieben/Löschen/Abbrechen-Dialog (spec-v1.md Abschnitt 5 Nr. 4).
    var deleteCandidate by remember { mutableStateOf<Pair<Folder, Int>?>(null) }

    fun refresh() = mainViewModel.refresh()

    // Reihenfolge: lokale Kopie, die beim Ziehen sofort mitwandert; beim Loslassen speichert das
    // ViewModel (Fehler: alte Reihenfolge zurück, die Kopie folgt dem ViewModel-Stand).
    val haptic = LocalHapticFeedback.current
    var orderedFolders by remember { mutableStateOf(uiState.folders) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.folders) { if (!dragging) orderedFolders = uiState.folders }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        orderedFolders = orderedFolders.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    val onDragStart: (Offset) -> Unit = {
        dragging = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val onDragEnd: () -> Unit = {
        dragging = false
        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
        mainViewModel.reorderFolders(orderedFolders) { message ->
            error = message
            orderedFolders = mainViewModel.uiState.value.folders
        }
    }

    fun performDelete(folder: Folder, todos: String) {
        scope.launch {
            try {
                folderRepository.deleteFolder(folder.id, todos)
                deleteCandidate = null
                refresh()
            } catch (e: Exception) {
                deleteCandidate = null
                error = describeError(TAG, e)
            }
        }
    }

    fun requestDelete(folder: Folder) {
        scope.launch {
            try {
                val openTodos = todoRepository.getTodosForFolder(folder.id).count { !it.isDone }
                val openUrgent = todoRepository.getUrgentTodos(folder.id).count { !it.isDone }
                deleteCandidate = folder to (openTodos + openUrgent)
            } catch (e: Exception) {
                error = describeError(TAG, e)
            }
        }
    }

    // Kein farbiger Header hier - Statusleisten-Icons richten sich nach dem Theme-Hintergrund.
    SystemBarIcons(useDarkIcons = needsDarkText(colorToHex(MaterialTheme.colorScheme.background)))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ordner") },
                navigationIcon = {
                    TextButton(onClick = {
                        if (navController.previousBackStackEntry != null) navController.popBackStack()
                    }) { Text("Zurück") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Ordner anlegen")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            LazyColumn(state = lazyListState) {
                items(orderedFolders, key = { it.id }) { folder ->
                    ReorderableItem(reorderableState, key = folder.id) { isDragging ->
                        val lift by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "folderLift")
                        val scale by animateFloatAsState(if (isDragging) 1.03f else 1f, label = "folderScale")
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            shadowElevation = lift,
                            modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingFolder = folder }
                                    // Langes Drücken auf die Zeile zieht ebenfalls (Tippen bleibt Bearbeiten).
                                    .longPressDraggableHandle(onDragStarted = onDragStart, onDragStopped = onDragEnd)
                                    .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .background(parseColor(folder.colorHex), CircleShape)
                                )
                                Text(folder.name, modifier = Modifier.weight(1f))
                                if (!folder.isSystem) {
                                    IconButton(onClick = { requestDelete(folder) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Löschen")
                                    }
                                }
                                // Griff rechts: sofort ziehen, ohne langes Drücken.
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(onDragStarted = onDragStart, onDragStopped = onDragEnd),
                                ) {
                                    Icon(
                                        Icons.Filled.Menu,
                                        contentDescription = "Ordner verschieben",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingFolder?.let { folder ->
        FolderEditDialog(
            initialName = folder.name,
            initialColorSlot = folder.colorSlot,
            initialColorShade = folder.colorShade,
            title = "Ordner bearbeiten",
            onDismiss = { editingFolder = null },
            onSave = { name, colorSlot, colorShade ->
                scope.launch {
                    try {
                        folderRepository.updateFolder(
                            folder.id, name = name, colorSlot = colorSlot, colorShade = colorShade
                        )
                        editingFolder = null
                        refresh()
                    } catch (e: Exception) {
                        error = describeError(TAG, e)
                    }
                }
            },
        )
    }

    if (showCreateDialog) {
        FolderEditDialog(
            initialName = "",
            initialColorSlot = 3,
            initialColorShade = 1,
            title = "Neuer Ordner",
            onDismiss = { showCreateDialog = false },
            onSave = { name, colorSlot, colorShade ->
                scope.launch {
                    try {
                        folderRepository.createFolder(name, colorSlot, colorShade)
                        showCreateDialog = false
                        refresh()
                    } catch (e: Exception) {
                        error = describeError(TAG, e)
                    }
                }
            },
        )
    }

    deleteCandidate?.let { (folder, openCount) ->
        if (openCount > 0) {
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                title = { Text("Ordner löschen?") },
                text = { Text("$openCount offene Todos in diesem Ordner. Was soll damit passieren?") },
                confirmButton = {
                    TextButton(onClick = { performDelete(folder, "delete") }) {
                        Text("Löschen", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { deleteCandidate = null }) { Text("Abbrechen") }
                        TextButton(onClick = { performDelete(folder, "move") }) { Text("Nach Allgemein verschieben") }
                    }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                title = { Text("Ordner löschen?") },
                text = { Text("\"${folder.name}\" wird gelöscht.") },
                confirmButton = {
                    TextButton(onClick = { performDelete(folder, "move") }) {
                        Text("Löschen", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteCandidate = null }) { Text("Abbrechen") }
                },
            )
        }
    }
}

/** Öffentlich (nicht `private`), weil die neue Navigation ("Kapsel als Tor", siehe
 * spec-v1.md §4 "Kapsel"/"Hub") dieselbe Bearbeiten-/Anlegen-Logik aus dem Hub und von einem
 * Long-Press auf die Kapsel heraus wiederverwendet (MainScreen.kt), statt sie zu duplizieren. */
@Composable
fun FolderEditDialog(
    initialName: String,
    initialColorSlot: Int,
    initialColorShade: Int,
    title: String,
    onDismiss: () -> Unit,
    onSave: (name: String, colorSlot: Int, colorShade: Int) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var colorSlot by remember { mutableStateOf(initialColorSlot) }
    val theme = LocalKoeTheme.current
    var colorShade by remember { mutableStateOf(initialColorShade) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    theme.slots.forEachIndexed { index, family ->
                        val slot = index + 1
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (shade in 1..5) {
                                val hex = family.hex(shade)
                                val selected = colorSlot == slot && colorShade == shade
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(parseColor(hex), CircleShape)
                                        .clickable { colorSlot = slot; colorShade = shade }
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            } else Modifier
                                        )
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name, colorSlot, colorShade) }) { Text("Speichern") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        },
    )
}
