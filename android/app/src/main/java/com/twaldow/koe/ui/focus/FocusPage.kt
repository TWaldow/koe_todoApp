package com.twaldow.koe.ui.focus

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.twaldow.koe.R
import androidx.compose.ui.platform.LocalContext
import com.twaldow.koe.data.settings.HeatmapSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.carriedHint
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.ui.common.floatingPress
import com.twaldow.koe.ui.common.floatingShadow
import com.twaldow.koe.ui.common.listPlacementSpec
import com.twaldow.koe.ui.common.quickSpec
import com.twaldow.koe.ui.common.spatialSpec
import com.twaldow.koe.ui.main.TodoCheckbox
import com.twaldow.koe.ui.main.deadlineLabelText
import com.twaldow.koe.ui.theme.LocalKoeDarkTheme
import com.twaldow.koe.ui.theme.colorHex
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.util.overdueLabelColorHex
import com.twaldow.koe.viewmodel.FocusUiState
import com.twaldow.koe.viewmodel.FocusViewModel
import kotlinx.coroutines.launch

private fun parseColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

private fun colorToHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

/**
 * Fokus-Seite (spec-v1.md §4 "Fokus-Ansicht"): Umschalter "Heute | Morgen", darunter je nach Modus
 * die ruhige Tagesliste oder der Planungsmodus. Kein eigener Ordner, sondern eine Ansicht.
 */
@Composable
fun FocusPage(
    state: FocusUiState,
    folders: List<Folder>,
    viewModel: FocusViewModel,
    snackbarHostState: SnackbarHostState,
    onEdit: (Todo) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val folderById = remember(folders) { folders.associateBy { it.id } }

    LaunchedEffect(state.actionError) {
        val message = state.actionError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearActionError()
    }
    LaunchedEffect(state.notice) {
        val message = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val modes = listOf(PlanDay.TODAY to "Heute", PlanDay.TOMORROW to "Morgen")
            modes.forEachIndexed { index, (day, label) ->
                SegmentedButton(
                    selected = state.mode == day,
                    onClick = { viewModel.setMode(day) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                ) { Text(label) }
            }
        }

        // Erledigt-Heatmap, in beiden Modi sichtbar (erst, wenn die Daten da sind).
        val context = LocalContext.current
        val heatmapEnabled = remember { HeatmapSettings.isEnabled(context) }
        val heatmapThresholds = remember { HeatmapSettings.thresholds(context) }
        state.heatmapToday?.takeIf { heatmapEnabled }?.let { today ->
            CompletionHeatmap(
                counts = state.completions,
                today = today,
                thresholds = heatmapThresholds,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            )
        }

        Crossfade(targetState = state.mode, animationSpec = quickSpec(), label = "focusMode", modifier = Modifier.weight(1f)) { mode ->
            when {
                state.error != null && state.today.isEmpty() && state.tomorrow.isEmpty() && state.suggestions.isEmpty() ->
                    FocusError(message = state.error, onRetry = { viewModel.refresh() })
                mode == PlanDay.TODAY -> TodayContent(
                    state = state,
                    folders = folders,
                    folderById = folderById,
                    viewModel = viewModel,
                    onEdit = onEdit,
                    onRemoved = { todo ->
                        viewModel.plan(todo, null)
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = "Aus Heute entfernt",
                                actionLabel = "Rückgängig",
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.plan(todo, PlanDay.TODAY)
                        }
                    },
                )
                else -> TomorrowContent(
                    state = state,
                    folders = folders,
                    folderById = folderById,
                    viewModel = viewModel,
                    onEdit = onEdit,
                    onRemoved = { todo ->
                        viewModel.plan(todo, null)
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = "Aus Morgen entfernt",
                                actionLabel = "Rückgängig",
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.plan(todo, PlanDay.TOMORROW)
                        }
                    },
                )
            }
        }
    }

    state.limitPrompt?.let {
        AlertDialog(
            onDismissRequest = { viewModel.dismissLimit() },
            title = { Text("Das ist schon viel für einen Tag – sicher?") },
            confirmButton = { TextButton(onClick = { viewModel.confirmLimit() }) { Text("Ja") } },
            dismissButton = { TextButton(onClick = { viewModel.dismissLimit() }) { Text("Doch nicht") } },
        )
    }
}

@Composable
private fun FocusError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) { Text("Erneut versuchen") }
    }
}

// ---------- Heute ----------

/** Unten bleibt Platz für den Hinzufügen-Button, damit die letzte Zeile nicht darunter liegt. */
private val ListPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayContent(
    state: FocusUiState,
    folders: List<Folder>,
    folderById: Map<Int, Folder>,
    viewModel: FocusViewModel,
    onEdit: (Todo) -> Unit,
    onRemoved: (Todo) -> Unit,
) {
    val placementSpec = listPlacementSpec()
    var routinesExpanded by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (state.routines.isNotEmpty()) {
            item(key = "routines-header") {
                CollapsibleHeader(
                    title = "Routinen (${state.openRoutineCount} offen)",
                    expanded = routinesExpanded,
                    onToggle = { routinesExpanded = !routinesExpanded },
                    modifier = Modifier.animateItem(placementSpec = placementSpec),
                )
            }
            if (routinesExpanded) {
                items(state.routines, key = { "routine-${it.id}" }) { todo ->
                    FocusTodoRow(
                        todo = todo,
                        folder = folderById[todo.folderId],
                        selectMode = false,
                        checked = todo.isDone,
                        onTap = { viewModel.toggleDone(todo) },
                        onEdit = { onEdit(todo) },
                        modifier = Modifier.animateItem(placementSpec = placementSpec),
                    )
                }
            }
        }

        if (state.today.isEmpty()) {
            item(key = "today-empty") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        if (state.isLoading) "" else "Noch nichts für heute geplant",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!state.isLoading) {
                        Button(onClick = { showSheet = true; viewModel.loadOpen() }) { Text("Planen") }
                    }
                }
            }
        } else {
            items(state.today, key = { "today-${it.id}" }) { todo ->
                SwipeToRemoveRow(
                    todo = todo,
                    label = "Aus Heute entfernen",
                    onRemove = { onRemoved(todo) },
                    modifier = Modifier.animateItem(placementSpec = placementSpec),
                ) {
                    FocusTodoRow(
                        todo = todo,
                        folder = folderById[todo.folderId],
                        selectMode = false,
                        checked = todo.isDone,
                        onTap = { viewModel.toggleDone(todo) },
                        onEdit = { onEdit(todo) },
                    )
                }
            }
            item(key = "today-add") {
                TextButton(
                    onClick = { showSheet = true; viewModel.loadOpen() },
                    modifier = Modifier.padding(top = 8.dp).animateItem(placementSpec = placementSpec),
                ) { Text("+ Aus Ordnern hinzufügen") }
            }
        }
    }

    if (showSheet) {
        AddFromFoldersSheet(
            state = state,
            folders = folders,
            folderById = folderById,
            viewModel = viewModel,
            onEdit = onEdit,
            onDismiss = { showSheet = false },
        )
    }
}

/** Zur Seite wischen = "Aus Heute entfernen" (plan → null), die Snackbar mit "Rückgängig" kommt vom Aufrufer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemoveRow(
    todo: Todo,
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onRemove()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RowShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        },
    ) { content() }
}

/** "Alle offenen", gruppiert nach Ordner: Antippen plant für heute ein bzw. wieder aus. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFromFoldersSheet(
    state: FocusUiState,
    folders: List<Folder>,
    folderById: Map<Int, Folder>,
    viewModel: FocusViewModel,
    onEdit: (Todo) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var collapsed by remember { mutableStateOf(emptySet<Int>()) }
    val groups = remember(state.open, folders) { groupByFolder(state.open, folders) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier.navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "sheet-title") {
                Text("Alle offenen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (groups.isEmpty()) {
                item(key = "sheet-empty") {
                    Text(
                        if (state.openLoaded) "Nichts offen" else "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            folderGroups(
                groups = groups,
                collapsed = collapsed,
                keyPrefix = "sheet",
                onToggleGroup = { id -> collapsed = if (id in collapsed) collapsed - id else collapsed + id },
            ) { todo, folder, modifier ->
                FocusTodoRow(
                    todo = todo,
                    folder = folder,
                    selectMode = true,
                    checked = todo.plannedDay == PlanDay.TODAY,
                    hint = if (todo.plannedDay == PlanDay.TOMORROW) "für morgen geplant" else null,
                    onTap = { viewModel.toggleToday(todo) },
                    onEdit = { onEdit(todo) },
                    modifier = modifier,
                )
            }
        }
    }
}

// ---------- Morgen (Planungsmodus) ----------

@Composable
private fun TomorrowContent(
    state: FocusUiState,
    folders: List<Folder>,
    folderById: Map<Int, Folder>,
    viewModel: FocusViewModel,
    onEdit: (Todo) -> Unit,
    onRemoved: (Todo) -> Unit,
) {
    val placementSpec = listPlacementSpec()
    var allExpanded by remember { mutableStateOf(false) }
    var todayExpanded by remember { mutableStateOf(false) }
    var collapsed by remember { mutableStateOf(emptySet<Int>()) }
    // Für morgen Geplantes steht oben in "Für morgen geplant", nicht mehr in Vorschlägen und "Alle offenen".
    val groups = remember(state.open, folders) { groupByFolder(state.open.filter { it.plannedDay != PlanDay.TOMORROW }, folders) }
    val suggestions = remember(state.suggestions) { state.suggestions.filter { it.plannedDay != PlanDay.TOMORROW } }
    val plannedToday = remember(state.today) { state.today.filter { !it.isDone } }

    LaunchedEffect(allExpanded) { if (allExpanded) viewModel.loadOpen() }

    @Composable
    fun LazyItemScope.selectRow(todo: Todo, modifier: Modifier = Modifier) {
        FocusTodoRow(
            todo = todo,
            folder = folderById[todo.folderId],
            selectMode = true,
            planMarker = true,
            checked = false,
            hint = when {
                todo.plannedDay == PlanDay.TODAY -> "für heute geplant"
                todo.carriedOver -> "gestern geplant"
                else -> null
            },
            onTap = { viewModel.toggleTomorrow(todo) },
            onEdit = { onEdit(todo) },
            modifier = modifier,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "routines-hint") {
            // Dezent und blass, nicht wählbar: Routinen laufen von selbst weiter.
            Text(
                "Routinen laufen morgen automatisch weiter",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
        }

        item(key = "tomorrow-label") { SectionTitle("Für morgen geplant (${state.tomorrow.size})") }
        if (state.tomorrow.isEmpty()) {
            item(key = "tomorrow-empty") {
                Text(
                    if (state.isLoading) "" else "Noch nichts gewählt",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
        }
        items(state.tomorrow, key = { "tomorrow-${it.id}" }) { todo ->
            SwipeToRemoveRow(
                todo = todo,
                label = "Aus Morgen entfernen",
                onRemove = { onRemoved(todo) },
                modifier = Modifier.animateItem(placementSpec = placementSpec),
            ) {
                // Normale Abhak-Checkbox (erledigen); Entfernen aus Morgen per Wischen.
                FocusTodoRow(
                    todo = todo,
                    folder = folderById[todo.folderId],
                    selectMode = false,
                    checked = todo.isDone,
                    onTap = { viewModel.toggleDone(todo) },
                    onEdit = { onEdit(todo) },
                )
            }
        }

        if (suggestions.isNotEmpty()) {
            item(key = "suggestions-label") { SectionTitle("Vorschläge") }
            items(suggestions, key = { "suggestion-${it.id}" }) { todo ->
                selectRow(todo, Modifier.animateItem(placementSpec = placementSpec))
            }
        }

        item(key = "all-header") {
            CollapsibleHeader(
                title = "Alle offenen",
                expanded = allExpanded,
                onToggle = { allExpanded = !allExpanded },
                modifier = Modifier.padding(top = 8.dp).animateItem(placementSpec = placementSpec),
            )
        }
        if (allExpanded) {
            folderGroups(
                groups = groups,
                collapsed = collapsed,
                keyPrefix = "all",
                onToggleGroup = { id -> collapsed = if (id in collapsed) collapsed - id else collapsed + id },
            ) { todo, _, modifier -> selectRow(todo, modifier) }
        }

        // Nur die OFFENEN für heute Geplanten (Erledigte sind hier nicht wählbar); Antippen verschiebt auf morgen.
        if (plannedToday.isNotEmpty()) {
            item(key = "today-header") {
                CollapsibleHeader(
                    title = "Schon für heute geplant (${plannedToday.size})",
                    expanded = todayExpanded,
                    onToggle = { todayExpanded = !todayExpanded },
                    modifier = Modifier.padding(top = 4.dp).animateItem(placementSpec = placementSpec),
                )
            }
            if (todayExpanded) {
                items(plannedToday, key = { "planned-today-${it.id}" }) { todo ->
                    selectRow(todo, Modifier.animateItem(placementSpec = placementSpec))
                }
            }
        }
    }
}

// ---------- Gemeinsame Bausteine ----------

private val RowShape = RoundedCornerShape(14.dp)

private fun groupByFolder(todos: List<Todo>, folders: List<Folder>): List<Pair<Folder, List<Todo>>> {
    val byFolder = todos.groupBy { it.folderId }
    return folders.sortedBy { it.position }.mapNotNull { folder ->
        byFolder[folder.id]?.takeIf { it.isNotEmpty() }?.let { folder to it }
    }
}

/**
 * Ordner als einklappbare Gruppen: Überschrift in Ordnerfarbe (Textfarbe per Helligkeitsberechnung),
 * darunter die Zeilen. [row] bekommt den Modifier mit Platzierungs-Animation.
 */
private fun LazyListScope.folderGroups(
    groups: List<Pair<Folder, List<Todo>>>,
    collapsed: Set<Int>,
    keyPrefix: String,
    onToggleGroup: (Int) -> Unit,
    row: @Composable LazyItemScope.(Todo, Folder, Modifier) -> Unit,
) {
    groups.forEach { (folder, todos) ->
        val isCollapsed = folder.id in collapsed
        item(key = "$keyPrefix-folder-${folder.id}") {
            val contentColor = if (needsDarkText(folder.colorHex)) Color.Black else Color.White
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(parseColor(folder.colorHex))
                    .clickable { onToggleGroup(folder.id) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("${folder.name} (${todos.size})", style = MaterialTheme.typography.labelLarge, color = contentColor)
                Icon(
                    painter = painterResource(if (isCollapsed) R.drawable.ic_chevron_down else R.drawable.ic_chevron_up),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (!isCollapsed) {
            items(todos, key = { "$keyPrefix-${it.id}" }) { todo ->
                row(todo, folder, Modifier.animateItem(placementSpec = listPlacementSpec()))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
    )
}

@Composable
private fun CollapsibleHeader(title: String, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Icon(
            painter = painterResource(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down),
            contentDescription = if (expanded) "Einklappen" else "Aufklappen",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Plus im Kreis (Umriss): "für morgen einplanen", bewusst ohne Häkchen. */
@Composable
private fun PlanMarker(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val stroke = 2.dp.toPx()
        drawCircle(color = color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
        val c = size.width / 2
        val arm = size.width * 0.22f
        drawLine(color, androidx.compose.ui.geometry.Offset(c - arm, c), androidx.compose.ui.geometry.Offset(c + arm, c), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
        drawLine(color, androidx.compose.ui.geometry.Offset(c, c - arm), androidx.compose.ui.geometry.Offset(c, c + arm), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
    }
}

/**
 * Zeile der Fokus-Seite. [selectMode] = Planungsmarker (gefüllter Kreis in Akzentfarbe, Spring),
 * sonst die normale Abhak-Checkbox (Morph + Haptik wie in den Ordnern). Wichtig = schmaler Balken in
 * Ordnerfarbe; der Ordnername steht dezent darunter, damit man die Herkunft sieht.
 */
@Composable
private fun FocusTodoRow(
    todo: Todo,
    folder: Folder?,
    selectMode: Boolean,
    checked: Boolean,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    /** Morgen-Modus: neutraler Plus-Kreis statt Häkchen (Einplanen ist kein Erledigen). */
    planMarker: Boolean = false,
) {
    val folderColorHex = folder?.colorHex ?: colorToHex(MaterialTheme.colorScheme.primary)
    val rowBackground = MaterialTheme.colorScheme.surfaceVariant
    val contentColor = MaterialTheme.colorScheme.onSurface
    val haptics = LocalHapticFeedback.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (selectMode) spatialSpec() else quickSpec(),
        label = "focusCheck",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .floatingShadow(shape = RowShape, elevation = 3.dp, darkTheme = LocalKoeDarkTheme.current)
            .background(rowBackground, RowShape)
            .floatingPress(
                onTap = {
                    haptics.performHapticFeedback(if (checked) HapticFeedbackType.SegmentTick else HapticFeedbackType.Confirm)
                    onTap()
                },
                onHeld = onEdit,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(if (todo.important) parseColor(folderColorHex) else Color.Transparent),
        )
        if (planMarker) {
            PlanMarker(color = MaterialTheme.colorScheme.primary)
        } else TodoCheckbox(
            progress = progress,
            color = if (selectMode) MaterialTheme.colorScheme.primary else contentColor,
            checkColor = if (selectMode) MaterialTheme.colorScheme.onPrimary else rowBackground,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = todo.text,
                color = contentColor,
                textDecoration = if (!selectMode && todo.isDone) TextDecoration.LineThrough else null,
            )
            todo.daysUntilDue?.let { days ->
                val labelColor = if (days < 0) {
                    parseColor(overdueLabelColorHex(folderColorHex, colorToHex(rowBackground)))
                } else {
                    contentColor
                }
                Text(text = deadlineLabelText(days), style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
            val sub = listOfNotNull(folder?.name, hint ?: todo.carriedHint()).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
        }
    }
}
