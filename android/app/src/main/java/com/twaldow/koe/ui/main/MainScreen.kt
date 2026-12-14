package com.twaldow.koe.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.ui.common.floatingPress
import com.twaldow.koe.ui.common.floatingShadow
import com.twaldow.koe.ui.voice.VoiceAddButton
import com.twaldow.koe.util.ObserveNetworkAvailability
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.ui.theme.ColorFamily
import com.twaldow.koe.ui.theme.LocalKoeDarkTheme
import com.twaldow.koe.util.overdueLabelColorHex
import com.twaldow.koe.viewmodel.MainUiState
import com.twaldow.koe.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private fun parseColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

private fun colorToHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

@Composable
fun MainScreen(
    navController: NavHostController,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val folders = uiState.folders
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    // Fuer den "Tailscale oeffnen"-Button im Fehlerzustand (siehe unten) - braucht den
    // <queries>-Eintrag in AndroidManifest.xml, sonst liefert PackageManager ab API 30 nichts.
    val tailscaleInstalled = remember {
        runCatching { context.packageManager.getPackageInfo("com.tailscale.ipn", 0) }.isSuccess
    }

    // Laedt nur dann automatisch neu, wenn die Liste im Fehlerzustand ist und die Verbindung
    // wiederkommt (z. B. Tailscale kommt nach dem App-Start hoch) - siehe spec-v1.md
    // Abschnitt 3 "Fehlerfall". Kein Auto-Reload ausserhalb des Fehlerzustands.
    ObserveNetworkAvailability(
        onAvailable = { if (uiState.error != null) viewModel.refresh() },
    )
    // Schuetzt gegen schnelles Doppel-Tippen: ohne diese Sperre starten zwei ueberlappende
    // Coroutines auf demselben drawerState, bzw. navigate() wird zweimal aufgerufen, bevor
    // der Screen-Wechsel greift (siehe Bugfix-Notiz in docs/CONTEXT.md).
    var isDrawerBusy by remember { mutableStateOf(false) }

    fun openDrawer() {
        if (isDrawerBusy) return
        isDrawerBusy = true
        scope.launch {
            try {
                if (drawerState.isOpen) drawerState.close() else drawerState.open()
            } finally {
                isDrawerBusy = false
            }
        }
    }

    fun closeDrawerThen(action: () -> Unit) {
        if (isDrawerBusy) return
        isDrawerBusy = true
        scope.launch {
            try {
                drawerState.close()
            } finally {
                isDrawerBusy = false
            }
            action()
        }
    }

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
        navController.navigate("edit_todo") { launchSingleTop = true }
    }

    fun onAdd() {
        viewModel.pendingEditTodo = null
        navController.navigate("edit_todo") { launchSingleTop = true }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                NavigationDrawerItem(
                    label = { Text("Einstellungen") },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    selected = false,
                    onClick = {
                        closeDrawerThen { navController.navigate("settings") { launchSingleTop = true } }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Ordner verwalten") },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    selected = false,
                    onClick = {
                        closeDrawerThen { navController.navigate("folders") { launchSingleTop = true } }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        },
    ) {
        Scaffold(
            modifier = modifier,
            // Oben ohne Status-Bar-Inset: der Header soll selbst bis unter die Statusleiste
            // reichen (statusBarsPadding() auf seinem Inhalt, siehe FolderHeader) statt dass
            // Scaffold hier schon eine Lücke in Theme-Hintergrundfarbe freihält (Bug: weiße,
            // unlesbare Statusleiste).
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.statusBars),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                VoiceAddButton(
                    folderId = uiState.currentFolder?.id,
                    folderColorHex = uiState.currentFolder?.colorHex ?: ColorFamily.STEEL.hex(3),
                    onManualAdd = { onAdd() },
                    onCreated = { viewModel.refresh() },
                )
            },
        ) { padding ->
            if (folders.isEmpty()) {
                // Noch kein einziger Ordner geladen (meist der allererste Request nach dem
                // App-Start) - ohne Ordnerdaten kann der farbige FolderHeader nicht gezeigt
                // werden, der Zugriff auf die Sidebar (Hamburger-Icon) bleibt aber erhalten.
                Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                    MinimalHeader(onMenuClick = { openDrawer() })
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
                                            onOpenTailscale = {
                                                context.packageManager.getLaunchIntentForPackage("com.tailscale.ipn")
                                                    ?.let { context.startActivity(it) }
                                            },
                                        )
                                    } else {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
                return@Scaffold
            }

            val pagerState = rememberPagerState(initialPage = 0) { folders.size }
            LaunchedEffect(pagerState.currentPage) {
                viewModel.selectFolder(pagerState.currentPage)
            }
            // Icon-Kontrast der Statusleiste richtet sich nach der aktuellen (nicht der beim
            // Swipen geblendeten) Ordnerfarbe - aktualisiert sich damit beim Ordnerwechsel.
            SystemBarIcons(useDarkIcons = needsDarkText(folders[pagerState.currentPage].colorHex))

            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                FolderHeader(
                    folders = folders,
                    pagerState = pagerState,
                    onMenuClick = { openDrawer() },
                    onHeaderClick = { navController.navigate("folders") { launchSingleTop = true } },
                )

                // Keine eigene Rundung/Fläche mehr hier - der schwebende Look kommt vom Header
                // selbst (abgerundeter Unterrand + Schatten), die Liste liegt direkt auf dem
                // Theme-Hintergrund (spec-v1.md §4 "Schwebender Look").
                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        if (page == uiState.currentFolderIndex && !uiState.isLoading) {
                            FolderTodoList(
                                folder = folders[page],
                                uiState = uiState,
                                onToggle = ::onToggle,
                                onEdit = ::onEdit,
                                onRefresh = { viewModel.refresh() },
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hintergrund blendet fließend zwischen den Ordnerfarben, proportional zum Swipe-Fortschritt
 * (pagerState.currentPageOffsetFraction), statt erst nach dem Umblättern zu animieren - so
 * folgt die Farbe exakt dem Finger, auch beim Zurückswipen ohne Seitenwechsel. Punkte-Indikator
 * blendet aus demselben Fortschritt mit.
 */
@Composable
private fun FolderHeader(
    folders: List<Folder>,
    pagerState: PagerState,
    onMenuClick: () -> Unit,
    onHeaderClick: () -> Unit,
) {
    val currentPage = pagerState.currentPage
    val pageOffset = pagerState.currentPageOffsetFraction
    val neighborPage = (currentPage + (if (pageOffset >= 0f) 1 else -1)).coerceIn(0, folders.lastIndex)
    val blendFraction = pageOffset.coerceIn(-1f, 1f).let { if (it < 0f) -it else it }

    val currentFolder = folders[currentPage]
    val backgroundColor = lerp(parseColor(currentFolder.colorHex), parseColor(folders[neighborPage].colorHex), blendFraction)
    val backgroundHex = colorToHex(backgroundColor)
    val contentColor = if (needsDarkText(backgroundHex)) Color.Black else Color.White
    // Kapselartiger, schwebender Header statt flacher Farbfläche (spec-v1.md §4): abgerundeter
    // Unterrand + weicher Schatten statt der früheren Liste mit eigenen runden Oberkanten.
    val headerShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    val darkTheme = LocalKoeDarkTheme.current

    // Icon und Titel-Spalte sind Row-Geschwister statt übereinandergelegter Box-Kinder: vorher
    // lag eine fillMaxWidth().clickable-Spalte über dem Hamburger-Icon und fing dessen Taps ab
    // (Bug: Hamburger öffnete die Ordnerliste statt der Sidebar). Der Spacer rechts balanciert
    // die Icon-Breite, damit der Titel trotzdem zentriert wirkt.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .floatingShadow(shape = headerShape, elevation = 16.dp, darkTheme = darkTheme)
            .clip(headerShape)
            .background(backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, bottom = 28.dp),
            verticalAlignment = Alignment.Top,
        ) {
            IconButton(onClick = onMenuClick, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Menu, contentDescription = "Menü öffnen", tint = contentColor)
            }
            Column(
                modifier = Modifier.weight(1f).clickable { onHeaderClick() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = currentFolder.name, style = MaterialTheme.typography.headlineMedium, color = contentColor)
                if (folders.size > 1) {
                    Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val fractionalPage = currentPage + pageOffset
                        repeat(folders.size) { index ->
                            val activeAmount = (1f - (fractionalPage - index).let { if (it < 0f) -it else it }).coerceIn(0f, 1f)
                            val dotColor = lerp(contentColor.copy(alpha = 0.4f), contentColor, activeAmount)
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(dotColor, CircleShape)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

/** Kopfzeile fuer den Fehler-/Lade-Zustand ohne Ordnerdaten: nur Hamburger-Icon (Sidebar
 * bleibt erreichbar) und Titel, ohne Ordnerfarbe (die gibt es ja noch nicht). */
@Composable
private fun MinimalHeader(onMenuClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenuClick, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Menu, contentDescription = "Menü öffnen")
        }
        Text(text = "Koe", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.size(48.dp))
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
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            val hasRecurring = sections.daily.isNotEmpty() || sections.weekly.isNotEmpty() || sections.monthly.isNotEmpty()
            if (hasRecurring) {
                item { SectionLabel("Wiederkehrend") }
                if (sections.daily.isNotEmpty()) {
                    item { SubSectionLabel("Täglich") }
                    items(sections.daily, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem())
                    }
                }
                if (sections.weekly.isNotEmpty()) {
                    item { SubSectionLabel("Wöchentlich") }
                    items(sections.weekly, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem())
                    }
                }
                if (sections.monthly.isNotEmpty()) {
                    item { SubSectionLabel("Monatlich") }
                    items(sections.monthly, key = { it.id }) { todo ->
                        TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem())
                    }
                }
            }

            if (sections.oneTime.isNotEmpty()) {
                item { SectionLabel("Einmalig") }
                items(sections.oneTime, key = { it.id }) { todo ->
                    TodoRow(todo = todo, folderColorHex = folder.colorHex, onToggle = onToggle, onEdit = onEdit, modifier = Modifier.animateItem())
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .floatingShadow(shape = rowShape, elevation = 3.dp, darkTheme = LocalKoeDarkTheme.current)
            .background(rowBackgroundColor, rowShape)
            .floatingPress(onTap = { onToggle(todo) }, onHeld = { onEdit(todo) })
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
        if (todo.isDone) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Erledigt, antippen zum Entfernen",
                tint = contentColor,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(width = 2.dp, color = contentColor, shape = CircleShape)
            )
        }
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

private fun deadlineLabelText(days: Int): String = when {
    days < 0 -> "seit ${-days} Tagen überfällig"
    days == 0 -> "heute fällig"
    else -> "noch $days Tage"
}
