package lorry.dossiertau

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
import android.webkit.MimeTypeMap
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import lorry.dossiertau.ui.memo.MemoComponent
import lorry.dossiertau.ui.memo.MemoViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.constraintlayout.compose.Dimension
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewModelScope
import arrow.core.None
import arrow.core.Option
import arrow.core.Some
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import lorry.dossiertau.data.intelligenceService.CIA
import lorry.dossiertau.data.model.children
import lorry.dossiertau.data.model.copy
import lorry.dossiertau.data.model.fullPath
import lorry.dossiertau.data.model.isFile
import lorry.dossiertau.data.model.name
import lorry.dossiertau.support.littleClasses.TauPath
import lorry.dossiertau.support.littleClasses.path
import lorry.dossiertau.support.littleClasses.parentPath
import lorry.dossiertau.support.littleClasses.toTauPath
import lorry.dossiertau.ui.theme.DossierTauTheme
import lorry.dossiertau.usecases.generateHTMLs.Links
import org.koin.android.ext.android.inject
import java.io.File
import lorry.dossiertau.SchortcutMakingState.*

import lorry.dossiertau.data.model.TauFolder
import lorry.dossiertau.data.model.TauItem
import lorry.dossiertau.ui.AppBus
import lorry.dossiertau.ui.bottomSheet.SheetVM
import lorry.dossiertau.ui.bottomSheet.Sheet
import lorry.dossiertau.ui.bottomSheet.support.SheetType
import lorry.dossiertau.ui.bottomSheet.browser.IBrowser
import lorry.dossiertau.ui.breadcrumb.BreadcrumbComponent
import lorry.dossiertau.ui.displayedItem.DisplayedItem

class MainActivity() : ComponentActivity() {
    private val memoViewModel: MemoViewModel by viewModels()
    private val memo by lazy { MemoComponent(memoViewModel) }

    val viewModel: TauViewModel by inject()
    val links: Links by inject()
    val breadcrumbComponent: BreadcrumbComponent by inject()

    val bsVM: SheetVM by inject()
    val folderCompo = viewModel.folderCompo

    // Positions propres à chaque dossier (conservées tant que l'activité existe).
    private val folderScrollPositions = mutableMapOf<String, Pair<Int, Int>>()
    private var scrollResetRequest by mutableIntStateOf(0)

    private fun resetCurrentFolderScroll() {
        folderCompo.folderPathFlow.value.getOrNull()?.path?.let { folderScrollPositions[it] = 0 to 0 }
        scrollResetRequest++
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val permissionsManager = PermissionsManager()
        if (!permissionsManager.hasExternalStoragePermission())
            permissionsManager.requestExternalStoragePermission(this)

        startSpying()

        setContent {
            DossierTauTheme {
                memo.Render()
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
                val sheetItem = remember { mutableStateOf<TauItem?>(null) }
                val scope = rememberCoroutineScope()
                val sheetText = remember { mutableStateOf("") }
                SetBlackBackgroundForNavigationBar(Color.Transparent)

                NoRippleThemeContent {
                    Scaffold(
                        modifier = Modifier,
                        topBar = {
                            TopAppBar(
                                setSheetVisible = {
                                    bsVM.changeType(SheetType.APPLICATION)
                                    scope.launch { sheetState.expand() }
                                }
                            )
                        },
                        bottomBar = {},
                    ) { innerPadding ->
                        val currentType = bsVM.type.collectAsState()

                        ConstraintLayout(
                            modifier = Modifier
                                .background(Color.LightGray)
                                .padding(innerPadding)
                                .fillMaxSize()
                        ) {
                            val (leftPanel, content, statusBar) = createRefs()

                            LeftPane(
                                Modifier
                                    .width(20.dp)
                                    .fillMaxHeight()
                                    .constrainAs(leftPanel) { start.linkTo(parent.start) }
                            )

                            StatusBar(
                                Modifier
                                    .height(45.dp)
                                    .fillMaxWidth()
                                    .constrainAs(statusBar) { bottom.linkTo(parent.bottom) }
                            )

                            MainPage(
                                Modifier.constrainAs(content) {
                                    start.linkTo(leftPanel.end)
                                    end.linkTo(parent.end)
                                    bottom.linkTo(parent.bottom)
                                    height = Dimension.matchParent
                                    width = Dimension.fillToConstraints
                                },
                                setCurrentFolder = { newFolder -> viewModel.setTauFolder(newFolder) },
                                setSheetVisible = { item ->
                                    bsVM.changeType(SheetType.ITEM)
                                    sheetItem.value = item
                                    scope.launch { sheetState.expand() }
                                },
                                setAppliSheetVisible = {
                                    bsVM.changeType(SheetType.APPLICATION)
                                    scope.launch { sheetState.expand() }
                                }
                            )
                        }

                        val bottomSheetScope = rememberCoroutineScope()
                        val browser: IBrowser by inject()

                        if (currentType.value != null && currentType.value != SheetType.NONE) {
                            ModalBottomSheet(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 0.dp),
                                onDismissRequest = {
                                    browser.vm.changeState(isOpen = false)
                                    bottomSheetScope.launch {
                                        sheetState.hide()
                                        bsVM.changeType(SheetType.NONE)
                                    }
                                    browser.vm.changeState(target = null)
                                },
                                sheetState = sheetState,
                                containerColor = lerp(Color.LightGray, Color.DarkGray, 0.2f),
                                contentWindowInsets = { WindowInsets(0) }
                            ) {
                                Sheet(
                                    modifier = Modifier.navigationBarsPadding(),
                                    type = currentType.value,
                                    item = sheetItem.value,
                                    sheetText = sheetText,
                                    sheetState = sheetState,
                                    removeSheetFromUI = { bsVM.changeType(SheetType.NONE) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SetBlackBackgroundForNavigationBar(color: Color) {
        val view = LocalView.current
        SideEffect {
            val window = (view.context as Activity).window
            window.navigationBarColor = color.toArgb()
            window.statusBarColor = color.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightNavigationBars = false
                isAppearanceLightStatusBars = false
                window.isNavigationBarContrastEnforced = false
            }
        }
    }

    @Composable
    private fun LeftPane(constrainAs: Modifier) {
        Box(modifier = constrainAs) {}
    }

    @Composable
    private fun StatusBar(modifier: Modifier) {}

    @Composable
    fun MainPage(
        modifier: Modifier = Modifier,
        setCurrentFolder: (TauPath) -> Unit,
        setSheetVisible: (TauItem) -> Unit,
        setAppliSheetVisible: () -> Unit
    ) {
        val currentFolderPath by folderCompo.folderPathFlow.collectAsState()
        val folderKey = currentFolderPath.getOrNull()?.path.orEmpty()
        // Changing sort creates a fresh grid state at the top, rather than
        // scrolling the old grid before its reordered items have arrived.
        val state = remember(folderKey, scrollResetRequest) {
            val saved = folderScrollPositions[folderKey]
            LazyGridState(
                firstVisibleItemIndex = saved?.first ?: 0,
                firstVisibleItemScrollOffset = saved?.second ?: 0
            )
        }
        val currentFolder by folderCompo.folderFlow.collectAsState()
        // folderPathFlow can change before folderFlow finishes loading the new folder.
        // Never attach the new folder's scroll state to the previous folder's items.
        val contentMatchesPath =
            currentFolder.getOrNull()?.fullPath?.path == folderKey

        // Save positions while the *correct* folder is displayed. Saving in onDispose
        // was unreliable: the grid could already have been reset/clamped.
        LaunchedEffect(folderKey, state, contentMatchesPath) {
            if (folderKey.isNotEmpty() && contentMatchesPath) {
                snapshotFlow {
                    state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
                }.collect { position ->
                    if (state.layoutInfo.totalItemsCount > 0) {
                        folderScrollPositions[folderKey] = position
                    }
                }
            }
        }
        val parentFolderPath = currentFolderPath.getOrNull()?.parentPath ?: TauPath.EMPTY

        BackHandler(enabled = parentFolderPath != TauPath.EMPTY) {
            setCurrentFolder(parentFolderPath)
        }

        Box(
            modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            val lines = remember { mutableStateOf<List<String>>(emptyList()) }
            val shortcutMakingState = remember { mutableStateOf(GROUND) }

            LaunchedEffect(Unit) {
                AppBus.lines.collect { line ->
                    if (shortcutMakingState.value == GROUND) {
                        shortcutMakingState.value = ON_AIR
                    } else if (line == ShortcutMakingEndMessage) {
                        shortcutMakingState.value = GROUND
                        lines.value = emptyList()
                    } else {
                        lines.value = lines.value.plus(line)
                    }
                }
            }

            if (shortcutMakingState.value == GROUND) {
                if (currentFolder.isSome() && contentMatchesPath) {
                    ItemGrid(
                        modifier = Modifier,
                        currentFolder = currentFolder,
                        state = state,
                        setCurrentFolder = setCurrentFolder,
                        setSheetVisible = setSheetVisible
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "Aucun dossier selectionné", color = Color.DarkGray)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { setAppliSheetVisible() }) {
                            Text("Choisir un dossier (Favoris)")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { setCurrentFolder("/storage/emulated/0".toTauPath()) }) {
                            Text("Explorer le stockage interne")
                        }
                    }
                }
            } else {
                ShortcutMakingLogs(lines)
            }
        }
    }

    context(BoxScope)
    @Composable
    private fun ShortcutMakingLogs(lines: MutableState<List<String>>) {
        LazyColumn {
            items(lines.value.size) { index ->
                val line = lines.value[index]
                val notoFont = FontFamily(Font(R.font.segoe_regular))
                Text(
                    text = line,
                    fontFamily = notoFont,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
            }
        }
    }

    context(BoxScope)
    @Composable
    fun ItemGrid(
        currentFolder: Option<TauFolder>,
        state: LazyGridState,
        setCurrentFolder: (TauPath) -> Unit,
        setSheetVisible: (TauItem) -> Unit,
        modifier: Modifier
    ) {
        Column(modifier = Modifier) {
            Spacer(
                modifier = Modifier
                    .height(5.dp)
                    .background(Color.Transparent)
            )

            val allItems = currentFolder.getOrNull()!!.children
            val latestItems by rememberUpdatedState(allItems)
            val itemPaths = remember(allItems) { allItems.map { it.fullPath.path } }

            LaunchedEffect(state, itemPaths) {
                snapshotFlow {
                    val visibleItems = state.layoutInfo.visibleItemsInfo
                    val visibleRange = if (visibleItems.isEmpty()) {
                        null
                    } else {
                        visibleItems.minOf { it.index } to visibleItems.maxOf { it.index }
                    }

                    state.isScrollInProgress to visibleRange
                }
                    .distinctUntilChanged()
                    .collectLatest { (isScrolling, visibleRange) ->
                        folderCompo.setThumbnailWorkPaused(isScrolling)

                        if (isScrolling || visibleRange == null) return@collectLatest

                        // Le fling est réellement terminé. On laisse encore quelques
                        // frames tranquilles avant de reprendre les décodages.
                        delay(180)

                        folderCompo.requestThumbnails(
                            items = latestItems,
                            firstVisibleIndex = visibleRange.first,
                            lastVisibleIndex = visibleRange.second,
                        )
                    }
            }

            LazyVerticalGrid(
                modifier = modifier.pointerInput(state) {
                    awaitPointerEventScope {
                        var pointerWasDown = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val pointerIsDown = event.changes.any { it.pressed }

                            if (pointerIsDown && !pointerWasDown) {
                                // Plus tôt que isScrollInProgress : dès le contact du doigt.
                                folderCompo.setThumbnailWorkPaused(true)
                            } else if (!pointerIsDown && pointerWasDown && !state.isScrollInProgress) {
                                // Un simple tap ne doit pas laisser les miniatures en pause.
                                folderCompo.setThumbnailWorkPaused(false)
                            }

                            pointerWasDown = pointerIsDown
                        }
                    }
                },
                state = state,
                columns = GridCells.Adaptive(150.dp)
            ) {
                items(
                    count = allItems.size,
                    key = { index -> allItems[index].fullPath.path }
                ) { index ->
                    val item = allItems[index]
                    val thumbnail by folderCompo
                        .thumbnailFlow(item.fullPath)
                        .collectAsState()
                    val displayItem = thumbnail
                        ?.let { picture -> item.copy(picture = picture) }
                        ?: item

                    DisplayedItem(
                        onEditMemo = memoViewModel::open,
                        item = displayItem,
                        setCurrentFolder = setCurrentFolder,
                        onClick = { filePath ->
                            Log.d("DossierTauClick", "Clic fichier: ${filePath.path}")
                            val extension = filePath.path.substringAfterLast('.', "").lowercase()

                            if (extension == "html" || extension == "htm") {
                                viewModel.viewModelScope.launch(Dispatchers.IO) {
                                    viewModel.playingFile.playFile(filePath, "text/html", this@MainActivity)
                                }
                            } else if (!openWithAndroidDefaultApp(filePath)) {
                                if (extension in listOf("avi", "mp4", "mkv", "ts", "mpg", "mpeg")) {
                                    viewModel.viewModelScope.launch(Dispatchers.IO) {
                                        viewModel.playingFile.playFile(filePath, "video/mp4", this@MainActivity)
                                    }
                                }
                            }
                        },
                        onLongClick = { item ->
                            viewModel.setSelectedItem(item)
                            setSheetVisible(item)
                        },
                    )
                }
            }
        }
    }

    private fun openWithAndroidDefaultApp(filePath: TauPath): Boolean {
        val tag = "DossierTauOpen"
        val file = File(filePath.path)

        Log.d(tag, "Début ouverture: path=${file.absolutePath}")
        Log.d(tag, "exists=${file.exists()}, isFile=${file.isFile}")

        if (!file.exists() || !file.isFile) {
            Log.d(tag, "Abandon: fichier inexistant ou non régulier")
            return false
        }

        val extension = file.extension.lowercase()
        val mimeTypes = when (extension) {
            "m3u8" -> listOf(
                "application/vnd.apple.mpegurl",
                "application/x-mpegURL",
                "audio/x-mpegurl",
                "video/*",
                "application/octet-stream",
                "*/*",
            )
            "m3u" -> listOf("audio/x-mpegurl", "application/x-mpegURL")
            else -> listOf(
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
            )
        }

        val uri = runCatching {
            FileProvider.getUriForFile(this, "${packageName}.provider", file)
        }.onFailure {
            Log.e(tag, "Erreur FileProvider", it)
        }.getOrNull() ?: return false

        Log.d(tag, "uri=$uri")

        var resolverIntent: Intent? = null
        var resolverMimeType: String? = null

        for (mimeType in mimeTypes) {
            Log.d(tag, "Essai mimeType=$mimeType")
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val resolved = packageManager.resolveActivity(intent, MATCH_DEFAULT_ONLY)
            Log.d(tag, "resolveActivity($mimeType)=${resolved?.activityInfo?.packageName}/${resolved?.activityInfo?.name}")
            if (resolved == null) continue

            if (resolved.activityInfo.packageName == "android") {
                if (resolverIntent == null) {
                    resolverIntent = intent
                    resolverMimeType = mimeType
                }
                continue
            }

            return runCatching {
                startActivity(intent)
                Log.d(tag, "startActivity direct OK avec $mimeType")
                true
            }.onFailure {
                Log.e(tag, "Erreur startActivity avec $mimeType", it)
            }.getOrDefault(false)
        }

        if (resolverIntent != null) {
            return runCatching {
                startActivity(resolverIntent)
                Log.d(tag, "Resolver Android lancé avec $resolverMimeType")
                true
            }.onFailure {
                Log.e(tag, "Erreur lancement Resolver Android", it)
            }.getOrDefault(false)
        }

        Log.d(tag, "Abandon: aucune application ne sait ouvrir ce fichier")
        return false
    }

    @Composable
    private fun TopAppBar(setSheetVisible: () -> Unit) {
        val currentFolderItems by folderCompo.folderPathFlow
            .map {
                it.getOrNull()?.path?.split("/")?.filter { it.isNotEmpty() } ?: emptyList()
            }
            .collectAsState(emptyList())
        val ordering by folderCompo.ordering.collectAsState()
        val foldersFirst by folderCompo.foldersFirst.collectAsState()

        Column(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.maison),
                    contentDescription = "Accueil / Favoris",
                    modifier = Modifier
                        .padding(start = 15.dp)
                        .size(28.dp)
                        .clickable { setSheetVisible() },
                    tint = Color.DarkGray
                )

                if (currentFolderItems.isNotEmpty()) {
                    breadcrumbComponent.Breadcrumb(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp, end = 12.dp),
                        path = currentFolderItems,
                        onClick = { folderCompo.setFolderFlow(it) },
                        onArrowClicked = { setSheetVisible() }
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.weight(1f))

                Icon(
                    painter = painterResource(id = R.drawable.pluma_0),
                    contentDescription = if (foldersFirst) "Dossiers en premier" else "Dossiers après les fichiers",
                    modifier = Modifier
                        .size(46.dp)
                        .padding(end = 8.dp)
                        .clickable {
                            resetCurrentFolderScroll()
                            folderCompo.toggleFoldersFirst()
                        },
                    tint = if (foldersFirst) Color.Unspecified else Color.DarkGray
                )

                Icon(
                    painter = painterResource(id = R.drawable.sortbydate),
                    contentDescription = "Trier par date décroissante",
                    modifier = Modifier
                        .size(46.dp)
                        .padding(end = 8.dp)
                        .clickable {
                            resetCurrentFolderScroll()
                            folderCompo.setOrdering(true)
                        },
                    tint = if (ordering) Color.Unspecified else Color.DarkGray
                )

                Icon(
                    painter = painterResource(id = R.drawable.sortbyalpha2),
                    contentDescription = "Trier par ordre alphabétique",
                    modifier = Modifier
                        .size(42.dp)
                        .padding(end = 8.dp)
                        .clickable {
                            resetCurrentFolderScroll()
                            folderCompo.setOrdering(false)
                        },
                    tint = if (!ordering) Color.Unspecified else Color.DarkGray
                )
            }
        }
    }

    @Composable
    private fun BottomAppBar(
        isSheetVisible: MutableState<Boolean>,
        sheetText: MutableState<String>
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .height(35.dp)
        ) {
            val shortcutMakingState = remember { mutableStateOf(GROUND) }

            LaunchedEffect(Unit) {
                AppBus.lines.collect { line ->
                    if (shortcutMakingState.value == GROUND) {
                        shortcutMakingState.value = ON_AIR
                    } else if (line == ShortcutMakingEndMessage) {
                        shortcutMakingState.value = GROUND
                    }
                }
            }

            if (shortcutMakingState.value == GROUND)
                Button(
                    modifier = Modifier,
                    content = { Text(text = "make HTML") },
                    onClick = {
                        viewModel.onMakeHTML(
                            displayBottomSheet = { text ->
                                sheetText.value = text
                                isSheetVisible.value = true
                            }
                        )
                    },
                )
            else {
                val text = AppBus.summary.collectAsState("")
                Text(modifier = Modifier, text = text.value)
            }
        }
    }

    private fun startSpying() {
        val intent = Intent(this, CIA::class.java)
        startForegroundService(intent)
    }
}

@Composable
fun currentFolderPathText(
    modifier: Modifier,
    optionCurrentFolder: Option<TauPath>,
    setCurrentFolder: (TauPath) -> Unit,
) {
    TextField(
        modifier = modifier.fillMaxSize().padding(0.dp),
        value = when (optionCurrentFolder) {
            is Some<TauPath> -> when (val path = optionCurrentFolder.value.path) {
                "" -> "<aucun chemin sélectionné>"
                else -> path
            }
            is None -> "<aucun chemin sélectionné>"
        },
        onValueChange = { setCurrentFolder(it.toTauPath()) },
        trailingIcon = {}
    )
}

enum class SchortcutMakingState {
    ON_AIR,
    GROUND
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoRippleThemeContent(content: @Composable () -> Unit) {
    val noRippleConfig = remember {
        RippleConfiguration(
            color = Color.Unspecified,
            rippleAlpha = RippleAlpha(
                pressedAlpha = 0f,
                draggedAlpha = 0f,
                focusedAlpha = 0f,
                hoveredAlpha = 0f
            )
        )
    }

    CompositionLocalProvider(LocalRippleConfiguration provides noRippleConfig) {
        content()
    }
}

const val ShortcutMakingEndMessage = "EndMessage"