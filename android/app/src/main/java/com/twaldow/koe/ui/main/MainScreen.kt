package com.twaldow.koe.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.twaldow.koe.ui.common.DevBadge
import com.twaldow.koe.ui.common.hubEnter
import com.twaldow.koe.ui.common.hubExit
import com.twaldow.koe.ui.common.listPlacementSpec
import com.twaldow.koe.ui.common.quickSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.focus.FocusPage
import com.twaldow.koe.viewmodel.FocusViewModel
import androidx.compose.material.icons.filled.Star
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.ui.common.floatingPress
import com.twaldow.koe.ui.common.floatingShadow
import com.twaldow.koe.ui.folders.FolderEditDialog
import com.twaldow.koe.ui.voice.VoiceAddButton
import com.twaldow.koe.util.ObserveNetworkAvailability
import com.twaldow.koe.util.describeError
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.ui.theme.LocalKoeTheme
import com.twaldow.koe.ui.theme.colorHex
import com.twaldow.koe.ui.theme.colorHexIn
import com.twaldow.koe.ui.theme.LocalKoeDarkTheme
import com.twaldow.koe.util.overdueLabelColorHex
import com.twaldow.koe.viewmodel.MainUiState
import com.twaldow.koe.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun parseColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

private fun colorToHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

private const val TAG = "MainScreen"

/** Debounce gegen Mehrfach-Tippen auf Hub-Eintraege, die navigieren oder den Ordner wechseln
 * (spec-v1.md §4 "Robustheit") - hatten wir schon einmal beim Hamburger-Icon (weisser Screen
 * durch doppelte Navigation). */
private const val NAV_DEBOUNCE_MS = 400L

@Composable
fun MainScreen(
    navController: NavHostController,
    viewModel: MainViewModel,
    focusViewModel: FocusViewModel,
    modifier: Modifier = Modifier,
    folderRepository: FolderRepository = FolderRepository(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusState by focusViewModel.state.collectAsState()
    val folders = uiState.folders
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Fuer den "Tailscale oeffnen"-Button im Fehlerzustand (siehe unten) - braucht den
    // <queries>-Eintrag in AndroidManifest.xml, sonst liefert PackageManager ab API 30 nichts.
    val tailscaleInstalled = remember {
        runCatching { context.packageManager.getPackageInfo("com.tailscale.ipn", 0) }.isSuccess
    }

    val openTailscale: () -> Unit = {
        context.packageManager.getLaunchIntentForPackage("com.tailscale.ipn")?.let { context.startActivity(it) }
    }

    // Sidebar ist weg (spec-v1.md §4 "Kapsel"/"Hub") - die Kapsel ist jetzt der einzige
    // Zugang zu allem ausser der Liste selbst.
    var hubOpen by remember { mutableStateOf(false) }
    // Ob der Pager gerade auf der Fokus-Seite (Seite 0) steht - der Hinzufügen-Button richtet sich danach.
    var focusPageActive by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<Folder?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    // Schuetzt gegen schnelles Doppel-Tippen auf Hub-Eintraege (Navigation/Ordnerwechsel) -
    // siehe NAV_DEBOUNCE_MS.
    var isNavBusy by remember { mutableStateOf(false) }

    fun navigateOnce(route: String) {
        if (isNavBusy) return
        isNavBusy = true
        hubOpen = false
        navController.navigate(route) { launchSingleTop = true }
        scope.launch {
            delay(NAV_DEBOUNCE_MS)
            isNavBusy = false
        }
    }

    // Laedt nur dann automatisch neu, wenn die Liste im Fehlerzustand ist und die Verbindung
    // wiederkommt (z. B. Tailscale kommt nach dem App-Start hoch) - siehe spec-v1.md
    // Abschnitt 3 "Fehlerfall". Kein Auto-Reload ausserhalb des Fehlerzustands.
    ObserveNetworkAvailability(
        onAvailable = { if (uiState.error != null) viewModel.refresh() },
    )

    // Kein Undo-Snackbar mehr: Rueckgaengig geht durch erneutes Antippen der Checkbox
    // (spec-v1.md Abschnitt 4). Die Snackbar unten zeigt nur noch Fehler einer Aktion.
    fun onToggle(todo: Todo) {
        if (todo.isDone) viewModel.uncompleteTodo(todo) else viewModel.completeTodo(todo)
    }

    LaunchedEffect(uiState.actionError) {
        val message = uiState.actionError
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearActionError()
        }
    }

    fun onEdit(todo: Todo) {
        viewModel.pendingEditTodo = todo
        viewModel.pendingPlan = null
        navController.navigate("edit_todo") { launchSingleTop = true }
    }

    fun onAdd(plan: PlanDay? = null) {
        viewModel.pendingEditTodo = null
        viewModel.pendingPlan = plan
        navController.navigate("edit_todo") { launchSingleTop = true }
    }

    fun saveFolderEdit(folder: Folder, name: String, colorSlot: Int, colorShade: Int) {
        scope.launch {
            try {
                folderRepository.updateFolder(folder.id, name = name, colorSlot = colorSlot, colorShade = colorShade)
                editingFolder = null
                viewModel.refresh()
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(describeError(TAG, e))
            }
        }
    }

    fun saveNewFolder(name: String, colorSlot: Int, colorShade: Int) {
        scope.launch {
            try {
                folderRepository.createFolder(name, colorSlot, colorShade)
                showCreateFolderDialog = false
                viewModel.refresh()
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(describeError(TAG, e))
            }
        }
    }

    BackHandler(enabled = hubOpen) { hubOpen = false }

    Scaffold(
        modifier = modifier,
        // Oben ohne Status-Bar-Inset: der Header soll selbst bis unter die Statusleiste
        // reichen (statusBarsPadding() auf seinem Inhalt, siehe FolderHeader) statt dass
        // Scaffold hier schon eine Lücke in Theme-Hintergrundfarbe freihält (Bug: weiße,
        // unlesbare Statusleiste).
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.statusBars),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // Auf der Fokus-Seite plant der Button direkt für den aktiven Modus ein; der Ordner kommt
            // dann von Haiku bzw. ist der System-Ordner (folderId = null).
            VoiceAddButton(
                folderId = if (focusPageActive) null else uiState.currentFolder?.id,
                folderColorHex = if (focusPageActive) colorToHex(MaterialTheme.colorScheme.primary)
                else uiState.currentFolder?.colorHex ?: LocalKoeTheme.current.family(3).hex(1),
                onManualAdd = { onAdd(if (focusPageActive) focusState.mode else null) },
                onCreated = {
                    viewModel.refresh()
                    focusViewModel.refresh()
                },
                plan = if (focusPageActive) focusState.mode else null,
            )
        },
    ) { padding ->
        if (folders.isEmpty()) {
            // Noch kein Ordner geladen (Erstladen, Fehler, offline): die Kapsel ist trotzdem da
            // (neutrale Farbe), der Hub enthaelt dann nur Fehlerhinweis und "Einstellungen".
            val neutralColor = MaterialTheme.colorScheme.surfaceVariant
            SystemBarIcons(useDarkIcons = needsDarkText(colorToHex(neutralColor)))
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    NeutralCapsule(backgroundColor = neutralColor, onOpenHub = { hubOpen = true })
                    // PullToRefreshBox braucht scrollbaren Inhalt, um die Zieh-Geste ueberhaupt
                    // zu bekommen - darum eine LazyColumn mit einem Filler-Item statt einer
                    // schlichten Box (siehe ScrollableCenterItem).
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refresh() },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item {
                                ScrollableCenterItem {
                                    val error = uiState.error
                                    if (error != null) {
                                        LoadErrorState(
                                            message = error,
                                            showOpenTailscale = tailscaleInstalled,
                                            onRetry = { viewModel.refresh() },
                                            onOpenTailscale = openTailscale,
                                        )
                                    } else {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = hubOpen,
                    enter = hubEnter(),
                    exit = hubExit(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    NavigationHub(
                        folders = emptyList(),
                        currentFolderId = null,
                        errorMessage = uiState.error,
                        showOpenTailscale = tailscaleInstalled,
                        onClose = { hubOpen = false },
                        onSelectFolder = {},
                        onLongPressFolder = {},
                        onCreateFolder = {},
                        onOpenFolderManagement = {},
                        onOpenSettings = { navigateOnce("settings") },
                        onRetry = { hubOpen = false; viewModel.refresh() },
                        onOpenTailscale = openTailscale,
                    )
                }
            }
            return@Scaffold
        }

        // Seite 0 = Fokus-Ansicht (links vom ersten Ordner), Seite n + 1 = n-ter Ordner. Der App-Start
        // bleibt auf dem ersten Ordner (Seite 1).
        val pagerState = rememberPagerState(initialPage = 1) { folders.size + 1 }
        val neutralColor = MaterialTheme.colorScheme.surfaceVariant
        // Widget-Tipp: im gewünschten Ordner öffnen (siehe MainActivity.EXTRA_FOLDER_ID).
        val pendingFolderId by viewModel.pendingFolderId.collectAsState()
        LaunchedEffect(pendingFolderId, folders) {
            val target = pendingFolderId ?: return@LaunchedEffect
            val index = folders.indexOfFirst { it.id == target }
            if (index >= 0) pagerState.scrollToPage(index + 1)
            viewModel.consumePendingFolder()
        }
        // Benachrichtigung (Planen / Morgen steht an): Fokus-Seite direkt im gewünschten Modus öffnen.
        val focusRequest by focusViewModel.focusRequest.collectAsState()
        LaunchedEffect(focusRequest) {
            if (focusRequest == null) return@LaunchedEffect
            hubOpen = false
            pagerState.scrollToPage(0)
            focusViewModel.consumeFocusRequest()
        }
        // Schon vor dem ersten Wischen laden, damit die Fokus-Seite nicht leer hereinkommt.
        LaunchedEffect(Unit) { focusViewModel.refresh() }
        LaunchedEffect(pagerState.currentPage) {
            val page = pagerState.currentPage
            focusPageActive = page == 0
            if (page == 0) focusViewModel.refresh() else viewModel.selectFolder(page - 1)
        }
        // Icon-Kontrast der Statusleiste richtet sich nach der aktuellen (nicht der beim
        // Swipen geblendeten) Kapselfarbe - aktualisiert sich damit beim Seitenwechsel.
        SystemBarIcons(
            useDarkIcons = needsDarkText(
                if (pagerState.currentPage == 0) colorToHex(neutralColor) else folders[pagerState.currentPage - 1].colorHex,
            ),
        )

        fun selectFolderAndClose(folder: Folder) {
            if (isNavBusy) return
            isNavBusy = true
            hubOpen = false
            val index = folders.indexOfFirst { it.id == folder.id }
            scope.launch {
                if (index >= 0) pagerState.animateScrollToPage(index + 1)
                delay(NAV_DEBOUNCE_MS)
                isNavBusy = false
            }
        }

        fun selectFocusAndClose() {
            if (isNavBusy) return
            isNavBusy = true
            hubOpen = false
            scope.launch {
                pagerState.animateScrollToPage(0)
                delay(NAV_DEBOUNCE_MS)
                isNavBusy = false
            }
        }

        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                val onEditCurrentFolder: (() -> Unit)? =
                    if (pagerState.currentPage == 0) null else ({ editingFolder = folders[pagerState.currentPage - 1] })
                FolderHeader(
                    folders = folders,
                    pagerState = pagerState,
                    focusLabel = if (focusState.mode == PlanDay.TODAY) "Heute" else "Morgen",
                    neutralColor = neutralColor,
                    onOpenHub = { hubOpen = true },
                    onEditFolder = onEditCurrentFolder,
                )

                // Keine eigene Rundung/Fläche mehr hier - der schwebende Look kommt vom Header
                // selbst (abgerundeter Unterrand + Schatten), die Liste liegt direkt auf dem
                // Theme-Hintergrund (spec-v1.md §4 "Schwebender Look").
                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        // Ruhiger Ordnerwechsel: bereits geladene Ordner (aktuell oder aus dem
                        // Cache, z. B. die Nachbarseite beim Wischen) erscheinen ohne Ladeanzeige;
                        // ein Ordner ohne Daten bleibt leer, bis ein Ladekreis nach > 300 ms nötig wird.
                        if (page == 0) {
                            FocusPage(
                                state = focusState,
                                folders = folders,
                                viewModel = focusViewModel,
                                snackbarHostState = snackbarHostState,
                                onEdit = ::onEdit,
                            )
                            return@HorizontalPager
                        }
                        val folder = folders[page - 1]
                        val isCurrent = page - 1 == uiState.currentFolderIndex
                        val pageState = when {
                            isCurrent && uiState.loadedFolderId == folder.id -> uiState
                            !isCurrent -> uiState.folderCache[folder.id]?.let {
                                uiState.copy(urgentTodos = it.urgentTodos, sections = it.sections)
                            }
                            else -> null
                        }
                        if (pageState != null) {
                            FolderTodoList(
                                folder = folder,
                                uiState = pageState,
                                onToggle = ::onToggle,
                                onEdit = ::onEdit,
                                onRefresh = { viewModel.refresh() },
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (isCurrent && uiState.showFolderSpinner) CircularProgressIndicator()
                            }
                        }
                    }
                }
            }

            // Waechst optisch aus der Kapsel (spec-v1.md §4 "Hub"): Spring-Expand von oben,
            // bei "Animationen entfernen" (siehe reduceMotion in NavigationHub.kt) nur ein Fade.
            AnimatedVisibility(
                visible = hubOpen,
                enter = hubEnter(),
                exit = hubExit(),
                modifier = Modifier.fillMaxSize(),
            ) {
                NavigationHub(
                    folders = folders,
                    currentFolderId = folders.getOrNull(pagerState.currentPage - 1)?.id,
                    focusSelected = pagerState.currentPage == 0,
                    onSelectFocus = ::selectFocusAndClose,
                    onClose = { hubOpen = false },
                    onSelectFolder = ::selectFolderAndClose,
                    onLongPressFolder = { folder -> editingFolder = folder },
                    onCreateFolder = { showCreateFolderDialog = true },
                    onOpenFolderManagement = { navigateOnce("folders") },
                    onOpenSettings = { navigateOnce("settings") },
                    onRetry = {},
                    onOpenTailscale = openTailscale,
                    errorMessage = null,
                    showOpenTailscale = false,
                )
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
            onSave = { name, colorSlot, colorShade -> saveFolderEdit(folder, name, colorSlot, colorShade) },
        )
    }

    if (showCreateFolderDialog) {
        FolderEditDialog(
            initialName = "",
            initialColorSlot = 3,
            initialColorShade = 1,
            title = "Neuer Ordner",
            onDismiss = { showCreateFolderDialog = false },
            onSave = { name, colorSlot, colorShade -> saveNewFolder(name, colorSlot, colorShade) },
        )
    }
}

/** Hoehe, ab der ein vertikaler Zug auf der Kapsel als "nach unten ziehen, um den Hub zu
 * oeffnen" zaehlt (spec-v1.md §4 "Kapsel", Gesten-Kontrakt). */
private const val HUB_PULL_OPEN_THRESHOLD_DP = 28f

/** Mindeststrecke, ab der ein vertikales Wischen auf dem Hub ihn schliesst. */
private const val HUB_SWIPE_CLOSE_THRESHOLD_DP = 48f


/**
 * Hintergrund blendet fließend zwischen den Ordnerfarben, proportional zum Swipe-Fortschritt
 * (pagerState.currentPageOffsetFraction), statt erst nach dem Umblättern zu animieren - so
 * folgt die Farbe exakt dem Finger, auch beim Zurückswipen ohne Seitenwechsel. Punkte-Indikator
 * blendet aus demselben Fortschritt mit.
 *
 * Gesten-Kontrakt (spec-v1.md §4 "Kapsel"), bewusst minimal und sauber getrennt über einen
 * manuellen Pointer-Event-Loop statt mehrerer konkurrierender Erkenner:
 * - Loslassen ohne nennenswerte Bewegung vor der Long-Press-Schwelle = Tippen -> Hub öffnen.
 * - Nach unten ziehen über [HUB_PULL_OPEN_THRESHOLD_DP] = Hub öffnen (wie Tippen).
 * - Halten bis zur Long-Press-Schwelle ohne die Bewegung, die einen Pull auslösen würde =
 *   aktuellen Ordner bearbeiten.
 * Jede andere Bewegung (z. B. über touchSlop hinaus, aber weder Pull noch Long-Press erreicht)
 * tut nichts - verhindert, dass sich die drei Gesten gegenseitig auslösen.
 */
@Composable
private fun FolderHeader(
    folders: List<Folder>,
    pagerState: PagerState,
    focusLabel: String,
    neutralColor: Color,
    onOpenHub: () -> Unit,
    onEditFolder: (() -> Unit)?,
) {
    // Seite 0 ist die Fokus-Seite (neutrale Kapsel, "Heute"/"Morgen"), Seite n + 1 der n-te Ordner.
    val theme = LocalKoeTheme.current
    fun pageColor(page: Int): Color = if (page == 0) neutralColor else parseColor(folders[page - 1].colorHexIn(theme))
    val pageCount = folders.size + 1
    val currentPage = pagerState.currentPage
    val pageOffset = pagerState.currentPageOffsetFraction
    val neighborPage = (currentPage + (if (pageOffset >= 0f) 1 else -1)).coerceIn(0, pageCount - 1)
    val blendFraction = pageOffset.coerceIn(-1f, 1f).let { if (it < 0f) -it else it }

    val backgroundColor = lerp(pageColor(currentPage), pageColor(neighborPage), blendFraction)
    val backgroundHex = colorToHex(backgroundColor)
    val contentColor = if (needsDarkText(backgroundHex)) Color.Black else Color.White
    val title = if (currentPage == 0) focusLabel else folders[currentPage - 1].name
    // Kapselartiger, schwebender Header statt flacher Farbfläche (spec-v1.md §4): abgerundeter
    // Unterrand + weicher Schatten statt der früheren Liste mit eigenen runden Oberkanten.
    CapsuleContainer(backgroundColor = backgroundColor, onOpenHub = onOpenHub, onEditFolder = onEditFolder) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineMedium, color = contentColor)
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fractionalPage = currentPage + pageOffset
                repeat(pageCount) { index ->
                    val activeAmount = (1f - (fractionalPage - index).let { if (it < 0f) -it else it }).coerceIn(0f, 1f)
                    val dotColor = lerp(contentColor.copy(alpha = 0.4f), contentColor, activeAmount)
                    if (index == 0) {
                        // Eigenes Symbol für die Fokus-Seite.
                        Icon(Icons.Filled.Star, contentDescription = "Fokus", tint = dotColor, modifier = Modifier.size(10.dp))
                    } else {
                        Box(modifier = Modifier.size(6.dp).background(dotColor, CircleShape))
                    }
                }
            }
            // Dezenter Hinweis, dass sich die Kapsel oeffnen laesst (spec-v1.md §4 "Kapsel").
            Text(
                text = "⌄",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Kapsel-Rahmen mit Gesten-Kontrakt (siehe [FolderHeader]) - gemeinsam für die Ordner-Kapsel und
 * die neutrale Kapsel ohne Ordner. [onEditFolder] = null: Gedrückthalten tut dann nichts.
 */
@Composable
private fun CapsuleContainer(
    backgroundColor: Color,
    onOpenHub: () -> Unit,
    onEditFolder: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val headerShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    val darkTheme = LocalKoeDarkTheme.current
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .floatingShadow(shape = headerShape, elevation = 16.dp, darkTheme = darkTheme)
            .clip(headerShape)
            .background(backgroundColor)
            .pointerInput(onOpenHub, onEditFolder) {
                val pullThresholdPx = HUB_PULL_OPEN_THRESHOLD_DP.dp.toPx()
                val touchSlopPx = viewConfiguration.touchSlop
                val longPressTimeoutMillis = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var netDy = 0f
                    var exceededSlop = false
                    var pullFired = false
                    var longPressFired = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        netDy += change.positionChange().y
                        change.consume()
                        if (kotlin.math.abs(netDy) > touchSlopPx) exceededSlop = true
                        val elapsed = change.uptimeMillis - down.uptimeMillis
                        if (!pullFired && !longPressFired && netDy > pullThresholdPx) {
                            pullFired = true
                        }
                        if (!pullFired && !longPressFired && elapsed >= longPressTimeoutMillis && !exceededSlop) {
                            longPressFired = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                    when {
                        pullFired -> onOpenHub()
                        longPressFired -> onEditFolder?.invoke()
                        !exceededSlop -> onOpenHub()
                    }
                }
            },
    ) {
        content()
    }
}

/** Kapsel ohne Ordnerdaten (Erstladen, Fehler, offline): "Koe" in neutraler Theme-Farbe, damit
 * der Hub - und darüber die Einstellungen mit dem Server-Status - immer erreichbar bleibt. */
@Composable
private fun NeutralCapsule(backgroundColor: Color, onOpenHub: () -> Unit) {
    val contentColor = if (needsDarkText(colorToHex(backgroundColor))) Color.Black else Color.White
    CapsuleContainer(backgroundColor = backgroundColor, onOpenHub = onOpenHub, onEditFolder = null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "Koe", style = MaterialTheme.typography.headlineMedium, color = contentColor)
            Text(
                text = "⌄",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Hub, der aus der Kapsel waechst (spec-v1.md §4 "Hub"): oben alle Ordner als Chips (der
 * aktuelle markiert, "+" legt einen neuen an, "Bearbeiten ›" fuehrt zur bestehenden
 * Ordnerverwaltung), darunter "Einstellungen ›". Ein Vollbild-Scrim dahinter schliesst den Hub
 * bei Tippen ausserhalb (das deckt auch die Kapsel selbst ab - erneutes Tippen auf sie schliesst
 * den Hub also automatisch mit). Debug-Hinweis nur in Debug-Builds, dezent ganz unten.
 */
@Composable
private fun NavigationHub(
    folders: List<Folder>,
    currentFolderId: Int?,
    onClose: () -> Unit,
    onSelectFolder: (Folder) -> Unit,
    onLongPressFolder: (Folder) -> Unit,
    onCreateFolder: () -> Unit,
    onOpenFolderManagement: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onOpenTailscale: () -> Unit,
    errorMessage: String?,
    showOpenTailscale: Boolean,
    /** Chip "Heute" ganz vorne (Fokus-Seite); null = ohne (Hub ohne Ordner). */
    onSelectFocus: (() -> Unit)? = null,
    focusSelected: Boolean = false,
) {
    val panelShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    val darkTheme = LocalKoeDarkTheme.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .pointerInput(onClose) {
                // Wischen (in beide Richtungen, ueber die Mindeststrecke) schliesst den Hub -
                // Chips/Buttons sind reine Klick-Ziele und kollidieren damit nicht.
                val closeThresholdPx = HUB_SWIPE_CLOSE_THRESHOLD_DP.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragCancel = { total = 0f },
                    onDragEnd = { if (kotlin.math.abs(total) > closeThresholdPx) onClose() },
                ) { change, dragAmount ->
                    total += dragAmount
                    change.consume()
                }
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .floatingShadow(shape = panelShape, elevation = 16.dp, darkTheme = darkTheme)
                .clip(panelShape)
                .background(MaterialTheme.colorScheme.surface)
                // Schluckt Taps auf leere Flaechen im Panel, damit sie nicht zum Scrim
                // durchfallen und den Hub ungewollt schliessen.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (folders.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Ordner",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenFolderManagement) { Text("Bearbeiten ›") }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onSelectFocus != null) FocusChip(selected = focusSelected, onClick = onSelectFocus)
                    folders.forEach { folder ->
                        FolderChip(
                            folder = folder,
                            selected = folder.id == currentFolderId,
                            onClick = { onSelectFolder(folder) },
                            onLongClick = { onLongPressFolder(folder) },
                        )
                    }
                    AddFolderChip(onClick = onCreateFolder)
                }

                HorizontalDivider()
            } else if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRetry) { Text("Erneut versuchen") }
                    if (showOpenTailscale) {
                        OutlinedButton(onClick = onOpenTailscale) { Text("Tailscale öffnen") }
                    }
                }
                HorizontalDivider()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSettings() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(12.dp))
                Text("Einstellungen", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                DevBadge(Modifier.padding(end = 12.dp))
                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(
    folder: Folder,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val contentColor = if (needsDarkText(folder.colorHex)) Color.Black else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(parseColor(folder.colorHex))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
        }
        Text(folder.name, color = contentColor)
    }
}

/** "Heute" ganz vorne im Hub: neutral (Theme-Rolle), mit Stern wie im Punkte-Indikator. */
@Composable
private fun FocusChip(selected: Boolean, onClick: () -> Unit) {
    val background = MaterialTheme.colorScheme.surfaceVariant
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(if (selected) Icons.Filled.Check else Icons.Filled.Star, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
        Text("Heute", color = contentColor)
    }
}

@Composable
private fun AddFolderChip(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = "Ordner anlegen",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Fuellt ein LazyColumn-Item auf Viewport-Groesse (+1dp), damit die Liste scrollbar ist (siehe
 * [FolderTodoList]) und zentriert den Inhalt darin - fuer den Vollbild-Lade-/Fehlerzustand, der
 * genauso wie die Todo-Liste Stretch-Overscroll und Pull-to-Refresh unterstuetzen soll. */
@Composable
private fun LazyItemScope.ScrollableCenterItem(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillParentMaxSize().padding(bottom = 1.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Ruhiger Leerzustand statt rohem Fehlertext (spec-v1.md Abschnitt 3 "Fehlerfall"): [message]
 * kommt bereits aus [com.twaldow.koe.util.describeError], nie Hostname/URL/Exception-Text. */
@Composable
private fun LoadErrorState(
    message: String,
    showOpenTailscale: Boolean,
    onRetry: () -> Unit,
    onOpenTailscale: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Erneut versuchen") }
        if (showOpenTailscale) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenTailscale) { Text("Tailscale öffnen") }
        }
    }
}

/** Minimale Zahl an Zeilen, ab der eine Liste zuverlaessig den Viewport fuellt (grob
 * geschaetzt) - darunter haengen wir ein unsichtbares Filler-Item an, das die Liste
 * garantiert scrollbar macht (siehe [FolderTodoList]). */
private const val LIKELY_FILLS_VIEWPORT_ITEM_COUNT = 10

@Composable
private fun FolderTodoList(
    folder: Folder,
    uiState: MainUiState,
    onToggle: (Todo) -> Unit,
    onEdit: (Todo) -> Unit,
    onRefresh: () -> Unit,
) {
    val sections = uiState.sections
    val placementSpec = listPlacementSpec()
    val isEmpty = uiState.urgentTodos.isEmpty() &&
        sections.daily.isEmpty() && sections.weekly.isEmpty() && sections.monthly.isEmpty() && sections.oneTime.isEmpty()
    val totalItemCount = uiState.urgentTodos.size + sections.daily.size + sections.weekly.size +
        sections.monthly.size + sections.oneTime.size

    PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isEmpty) {
                item {
                    Text(
                        "Keine Todos in \"${folder.name}\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillParentMaxWidth().padding(top = 48.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }

            if (uiState.urgentTodos.isNotEmpty()) {
                item { SectionLabel("Dringend") }
                items(uiState.urgentTodos, key = { it.id }) { todo ->
                    TodoRow(
                        todo = todo,
                        folderColorHex = folder.colorHex,
                        isUrgentSection = true,
                        onToggle = onToggle,
                        onEdit = onEdit,
                        modifier = Modifier.animateItem(placementSpec = placementSpec),
                    )
                }
            }

            val hasRecurring = sections.daily.isNotEmpty() || sections.weekly.isNotEmpty() || sections.monthly.isNotEmpty()
            if (hasRecurring) {
                item { SectionLabel("Wiederkehrend") }
                if (sections.daily.isNotEmpty()) {
                    item { SubSectionLabel("Täglich") }
                    items(sections.daily, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem(placementSpec = placementSpec))
                    }
                }
                if (sections.weekly.isNotEmpty()) {
                    item { SubSectionLabel("Wöchentlich") }
                    items(sections.weekly, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem(placementSpec = placementSpec))
                    }
                }
                if (sections.monthly.isNotEmpty()) {
                    item { SubSectionLabel("Monatlich") }
                    items(sections.monthly, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem(placementSpec = placementSpec))
                    }
                }
            }

            if (sections.oneTime.isNotEmpty()) {
                item { SectionLabel("Einmalig") }
                items(sections.oneTime, key = { it.id }) { todo ->
                    TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem(placementSpec = placementSpec))
                }
            }

            // Ohne das hier waere eine kurze Liste gar nicht "scrollbar" (LazyListState.
            // canScrollForward/Backward bliebe false) - der Stretch-Overscroll (Android 12+)
            // und das Ziehen fuer Pull-to-Refresh setzen das aber voraus (siehe
            // Foundation Scrollable.kt: shouldDispatchOverscroll). Ein Item in Groesse des
            // Viewports garantiert das unabhaengig von der echten Item-Zahl.
            if (totalItemCount < LIKELY_FILLS_VIEWPORT_ITEM_COUNT) {
                item { Box(Modifier.fillParentMaxSize().padding(bottom = 1.dp)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SubSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 8.dp),
    )
}

/**
 * Im Dringend-Bereich bleibt ein wichtiges Todo wie bisher voll in Ordnerfarbe hinterlegt;
 * überall sonst bekommt es stattdessen den normalen Zeilenhintergrund plus einen schmalen
 * Balken in Ordnerfarbe links neben der Checkbox (spec-v1.md Abschnitt 4). Text-/Iconfarbe
 * im Dringend-Bereich per Helligkeitsberechnung (needsDarkText), sonst immer die normale
 * Textfarbe. Tippen irgendwo auf die Zeile hakt ab/entfernt den Haken, langes Halten (ohne
 * nennenswertes Ziehen danach) öffnet das Bearbeiten-Formular - siehe [floatingPress].
 */
@Composable
private fun TodoRow(
    todo: Todo,
    folderColorHex: String,
    onToggle: (Todo) -> Unit,
    onEdit: (Todo) -> Unit,
    isUrgentSection: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val showFullFolderColor = isUrgentSection && todo.important
    val rowBackgroundColor = if (showFullFolderColor) parseColor(folderColorHex) else MaterialTheme.colorScheme.surfaceVariant
    val rowBackgroundHex = if (showFullFolderColor) folderColorHex else colorToHex(MaterialTheme.colorScheme.surfaceVariant)
    val contentColor = if (showFullFolderColor) {
        if (needsDarkText(folderColorHex)) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val rowShape = RoundedCornerShape(14.dp)
    val haptics = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .floatingShadow(shape = rowShape, elevation = 3.dp, darkTheme = LocalKoeDarkTheme.current)
            .background(rowBackgroundColor, rowShape)
            .floatingPress(
                onTap = {
                    // Leichte Haptik beim Abhaken/Zurücknehmen (spec-v1.md §4 "Motion").
                    haptics.performHapticFeedback(if (todo.isDone) HapticFeedbackType.SegmentTick else HapticFeedbackType.Confirm)
                    onToggle(todo)
                },
                onHeld = { onEdit(todo) },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!isUrgentSection) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (todo.important) parseColor(folderColorHex) else Color.Transparent)
            )
        }
        val checkProgress by animateFloatAsState(
            targetValue = if (todo.isDone) 1f else 0f,
            animationSpec = quickSpec(),
            label = "todoCheck",
        )
        TodoCheckbox(progress = checkProgress, color = contentColor, checkColor = rowBackgroundColor)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = todo.text,
                color = contentColor,
                textDecoration = if (todo.isDone) TextDecoration.LineThrough else null,
            )
            todo.daysUntilDue?.let { days ->
                val labelColor = if (days < 0) {
                    parseColor(overdueLabelColorHex(folderColorHex, rowBackgroundHex))
                } else {
                    contentColor
                }
                Text(text = deadlineLabelText(days), style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}

internal fun deadlineLabelText(days: Int): String = when {
    days < 0 -> "seit ${-days} Tagen überfällig"
    days == 0 -> "heute fällig"
    else -> "noch $days Tage"
}

/**
 * Checkbox, die beim Abhaken vom Kreis-Umriss zum gefüllten Kreis mit Haken morpht
 * ([progress] 0..1): Füllung blendet ein, der Haken wird entlang seines Pfads gezeichnet.
 * Kurz (< 300 ms, siehe `quickSpec`), kein Bounce.
 */
@Composable
internal fun TodoCheckbox(progress: Float, color: Color, checkColor: Color) {
    val p = progress.coerceIn(0f, 1f)
    Canvas(modifier = Modifier.size(24.dp)) {
        val stroke = 2.dp.toPx()
        val radius = size.minDimension / 2
        drawCircle(color = color.copy(alpha = p), radius = radius)
        drawCircle(color = color, radius = radius - stroke / 2, style = Stroke(width = stroke))
        if (p > 0f) {
            val w = size.width
            val h = size.height
            val check = Path().apply {
                moveTo(w * 0.27f, h * 0.52f)
                lineTo(w * 0.44f, h * 0.68f)
                lineTo(w * 0.74f, h * 0.34f)
            }
            val visible = Path()
            val measure = PathMeasure().apply { setPath(check, false) }
            measure.getSegment(0f, measure.length * p, visible, true)
            drawPath(visible, color = checkColor, style = Stroke(width = stroke * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
