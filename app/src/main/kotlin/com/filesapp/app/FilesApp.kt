package com.filesapp.app

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import com.filesapp.feature.apk.impl.apkScreen
import com.filesapp.feature.apk.api.navigateToApk
import com.filesapp.core.ui.shareFiles
import com.filesapp.core.ui.openWithChooser
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.filesapp.core.designsystem.component.DialogButtonStyle
import com.filesapp.core.designsystem.component.DialogButton
import com.filesapp.core.designsystem.component.FilesDialog
import android.os.Environment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.filesapp.core.designsystem.component.FilesBottomBar
import com.filesapp.core.designsystem.component.NavPillItem
import com.filesapp.core.designsystem.icon.FilesIcons
import com.filesapp.core.designsystem.theme.FilesTheme
import com.filesapp.feature.browser.api.BrowserRoute
import com.filesapp.feature.browser.api.navigateToCategory
import com.filesapp.feature.browser.api.navigateToPicker
import com.filesapp.feature.browser.impl.pickerScreen
import com.filesapp.core.model.BrowserSource
import androidx.compose.runtime.rememberCoroutineScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.filesapp.core.model.FileItem
import com.filesapp.core.model.FileKind
import com.filesapp.feature.image.api.ImageEditRoute
import com.filesapp.feature.image.api.ImageViewerRoute
import com.filesapp.feature.image.api.navigateToImage
import com.filesapp.feature.image.api.navigateToImageEdit
import com.filesapp.feature.image.impl.imageEditScreen
import com.filesapp.feature.image.impl.imageViewerScreen
import com.filesapp.feature.music.api.NowPlayingRoute
import com.filesapp.feature.music.api.navigateToNowPlaying
import com.filesapp.feature.music.impl.MiniPlayerHost
import com.filesapp.feature.music.impl.nowPlayingScreen
import com.filesapp.feature.video.api.VideoRoute
import com.filesapp.feature.video.api.navigateToVideo
import com.filesapp.feature.video.impl.videoScreen
import kotlinx.coroutines.launch
import com.filesapp.core.model.ArchiveFormat
import com.filesapp.core.model.FileTypes
import com.filesapp.feature.archive.api.ArchiveRoute
import com.filesapp.feature.archive.api.PICKED_FOLDER_KEY
import com.filesapp.feature.archive.api.navigateToArchive
import com.filesapp.feature.archive.api.navigateToArchiveFormats
import com.filesapp.feature.archive.impl.archiveScreen
import com.filesapp.feature.browser.api.PickerKind
import com.filesapp.feature.code.api.CodeRoute
import com.filesapp.feature.code.api.navigateToCode
import com.filesapp.feature.code.impl.codeScreen
import com.filesapp.feature.svg.api.navigateToSvg
import com.filesapp.feature.scanner.api.navigateToScanner
import com.filesapp.feature.scanner.impl.scannerScreen
import com.filesapp.feature.contacts.api.navigateToContacts
import com.filesapp.feature.contacts.api.navigateToContactsExport
import com.filesapp.feature.contacts.impl.contactsExportScreen
import com.filesapp.feature.contacts.impl.contactsScreen
import com.filesapp.feature.svg.impl.svgScreen
import com.filesapp.feature.docs.api.DocumentRoute
import com.filesapp.feature.docs.api.DocumentTypes
import com.filesapp.feature.docs.api.navigateToDocument
import com.filesapp.feature.docs.impl.documentScreen
import com.filesapp.feature.clean.api.CleanRoute
import com.filesapp.feature.clean.api.navigateToCleanReview
import com.filesapp.feature.clean.impl.cleanReviewScreen
import com.filesapp.feature.clean.impl.cleanScreen
import com.filesapp.feature.storage.api.navigateToOtherStorage
import com.filesapp.feature.storage.api.OtherStorageRoute
import com.filesapp.feature.network.api.navigateToRemote
import com.filesapp.feature.cloud.api.navigateToDrive
import com.filesapp.feature.cloud.impl.driveScreen
import com.filesapp.feature.network.api.navigateToServerEdit
import com.filesapp.feature.network.impl.remoteBrowserScreen
import com.filesapp.feature.network.impl.serverEditScreen
import com.filesapp.feature.storage.api.navigateToStorage
import com.filesapp.feature.storage.impl.otherStorageScreen
import com.filesapp.feature.storage.impl.storageScreen
import com.filesapp.feature.trash.api.navigateToTrash
import com.filesapp.feature.trash.impl.trashScreen
import com.filesapp.feature.browser.api.navigateToFolder
import com.filesapp.feature.browser.api.navigateToRecents
import com.filesapp.feature.browser.api.navigateToStarred
import com.filesapp.feature.browser.impl.browserScreen
import com.filesapp.feature.home.api.HomeRoute
import com.filesapp.feature.home.impl.HomeNavigator
import com.filesapp.feature.home.impl.homeScreen
import com.filesapp.feature.onboarding.api.OnboardingRoute
import com.filesapp.feature.onboarding.impl.onboardingScreen
import com.filesapp.feature.search.api.navigateToSearch
import com.filesapp.feature.search.impl.searchScreen
import com.filesapp.feature.settings.api.navigateToSettings
import com.filesapp.feature.settings.impl.settingsScreen
import com.filesapp.core.ui.openFileExternally
import com.filesapp.core.ui.openTorrentStoreSearch
import java.io.File
import com.filesapp.feature.nearby.api.NearbyRoute
import com.filesapp.feature.nearby.api.NearbySendRoute
import com.filesapp.feature.nearby.api.NearbyTransferRoute
import com.filesapp.feature.nearby.api.navigateToNearbySend
import com.filesapp.feature.nearby.api.navigateToNearbyTransfer
import com.filesapp.feature.nearby.impl.nearbyScreen
import com.filesapp.feature.nearby.impl.nearbyTransferScreen
import com.filesapp.feature.safe.api.SafeRoute
import com.filesapp.feature.safe.api.navigateToSafe
import com.filesapp.feature.safe.impl.safeScreen
import androidx.navigation.toRoute
import dev.chrisbanes.haze.hazeSource
import com.filesapp.feature.apk.api.navigateToInstalledApps
import com.filesapp.feature.apk.api.navigateToAppDetails
import com.filesapp.feature.apk.impl.installedAppsScreen
import com.filesapp.feature.apk.impl.appDetailsScreen

internal enum class TopLevel(val route: Any, val routeClasses: List<kotlin.reflect.KClass<*>>, val icon: Int, val label: Int) {
    Home(HomeRoute, listOf(HomeRoute::class), FilesIcons.Home, R.string.tab_home),
    Clean(com.filesapp.feature.storage.api.StorageRoute, listOf(com.filesapp.feature.storage.api.StorageRoute::class, CleanRoute::class), FilesIcons.StorageClean, R.string.tab_storage_clean),
    Nearby(NearbyRoute, listOf(NearbyRoute::class), FilesIcons.Nearby, R.string.tab_nearby),
}

private val MiniPlayerHeight = 50.dp

private val AMBIGUOUS_TYPES = setOf("ts", "mts", "key", "m", "sub", "obj", "img", "raw", "ai", "db", "bin", "dat", "tmp", "bak", "dl", "download", "crdownload", "part")

private fun resolveType(ext: String, sniffed: String?): String = when {
    sniffed == null -> ext
    ext == "ts" || ext == "mts" -> if (sniffed == "ts") ext else "code"
    ext == "key" -> if (sniffed == "zip") "key" else "pem"
    ext == "ai" -> if (sniffed == "pdf") "pdf" else ext
    ext == "db" -> if (sniffed == "sqlite") "sqlite" else ext
    ext == "img" -> if (sniffed == "iso") "img" else ext
    ext in FileTypes.code && (sniffed == "txt" || sniffed == "json" || sniffed == "xml") -> ext
    else -> sniffed
}

@Composable
fun FilesApp(startDestination: Any) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val selectedTab = TopLevel.entries.indexOfFirst { t -> t.routeClasses.any { destination?.hasRoute(it) == true } }

    val openFileVm: OpenFileViewModel = hiltViewModel()
    val music by openFileVm.musicState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var missingFile by remember { mutableStateOf<FileItem?>(null) }
    var noTorrentApp by remember { mutableStateOf(false) }
    var openWith by remember { mutableStateOf<FileItem?>(null) }

    fun runOpenWith(item: FileItem, choice: OpenWithChoice) {
        when (choice) {
            OpenWithChoice.TextViewer -> navController.navigateToCode(item.path)
            OpenWithChoice.OtherApps -> if (!context.openWithChooser(item)) com.filesapp.core.designsystem.component.FilesMessages.show(context, R.string.toast_cannot_open)
            OpenWithChoice.Share -> context.shareFiles(listOf(item.path))
        }
    }

    fun openAs(item: FileItem, type: String) {
        val ext = FileTypes.extensionOf(item.name)
        when {
            type == "code" -> navController.navigateToCode(item.path)
            type == "torrent" -> if (!context.openFileExternally(item)) noTorrentApp = true
            type == "svg" || type == "svgz" -> navController.navigateToSvg(item.path)
            type in FileTypes.contact -> navController.navigateToContacts(item.path)
            type in FileTypes.viewableImage -> navController.navigateToImage(item.path, allImages = navController.currentBackStackEntry?.let { e ->
                e.destination.hasRoute(BrowserRoute::class) && runCatching { e.toRoute<BrowserRoute>() }.getOrNull()
                    ?.let { it.source == com.filesapp.core.model.BrowserSource.Category && it.arg == com.filesapp.core.model.FileCategory.Images.name } == true
            } == true)
            type in FileTypes.playableVideo -> navController.navigateToVideo(item.path)
            type in FileTypes.playableAudio -> scope.launch { openFileVm.playAudio(item); navController.navigateToNowPlaying() }
            type in FileTypes.archive && ArchiveFormat.forName(item.name) != null -> navController.navigateToArchive(item.path)
            type in FileTypes.apk -> navController.navigateToApk(item.path)
            DocumentTypes.isDocumentLike(type) -> navController.navigateToDocument(item.path, type.takeIf { it != ext })
            type in FileTypes.code || type == "txt" -> navController.navigateToCode(item.path)
            item.kind == FileKind.Other && android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) == null ->
                OpenWithMemory.get(context, item)?.let { runOpenWith(item, it) } ?: run { openWith = item }
            else -> if (!context.openFileExternally(item)) com.filesapp.core.designsystem.component.FilesMessages.show(context, R.string.toast_cannot_open)
        }
    }

    fun openFile(item: FileItem) {
        val ext = FileTypes.extensionOf(item.name)
        val local = item.path.startsWith("/")
        if (!item.isDirectory && local && !File(item.path).exists()) { missingFile = item; return }
        val ambiguous = ext.isEmpty() || item.kind == FileKind.Other || ext in AMBIGUOUS_TYPES
        if (local && ambiguous) {
            scope.launch {
                val sniffed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.filesapp.core.model.FileSniffer.sniff(File(item.path)) }
                openAs(item, resolveType(ext, sniffed))
            }
        } else openAs(item, ext)
    }

    fun switchTab(target: TopLevel) {
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun toast(res: Int) = com.filesapp.core.designsystem.component.FilesMessages.show(context, res)
    fun freeUpSpace() {
        switchTab(TopLevel.Clean)
        navController.navigate(CleanRoute) { launchSingleTop = true }
    }
    fun phoneRoot() = Environment.getExternalStorageDirectory().absolutePath

    val homeNavigator = remember(navController) {
        HomeNavigator(
            onCategory = navController::navigateToCategory,
            onAndroidFolder = { navController.navigateToCategory(com.filesapp.core.model.FileCategory.Apps) },
            onPhoneStorage = { navController.navigateToFolder(phoneRoot()) },
            onOtherStorage = { navController.navigateToOtherStorage() },
            onStarred = navController::navigateToStarred,
            onSafeFolder = { navController.navigateToSafe() },
            onViewAllRecents = navController::navigateToRecents,
            onFile = ::openFile,
            onSearch = navController::navigateToSearch,
            onSettings = navController::navigateToSettings,
            onNowPlaying = { if (music.hasMedia) navController.navigateToNowPlaying() else toast(R.string.toast_nothing_playing) },
            onScan = { navController.navigateToScanner() },
            onFreeUpSpace = { freeUpSpace() },
            onApps = { navController.navigateToInstalledApps() },
            onTrash = navController::navigateToTrash,
        )
    }

    val hideMini = listOf(NowPlayingRoute::class, VideoRoute::class, ImageViewerRoute::class, ImageEditRoute::class, OnboardingRoute::class, CodeRoute::class, DocumentRoute::class, ArchiveRoute::class, SafeRoute::class, NearbySendRoute::class, NearbyTransferRoute::class)
        .any { destination?.hasRoute(it) == true }
    val showMini = !hideMini && music.hasMedia
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    val fullBleed = destination?.hasRoute(VideoRoute::class) == true || destination?.hasRoute(ImageViewerRoute::class) == true
    Box(
        Modifier.fillMaxSize().background(FilesTheme.colors.bgApp)
            .then(
                if (fullBleed) Modifier
                else Modifier.windowInsetsPadding(
                    androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal),
                )
            ),
    ) {
        val still = com.filesapp.core.ui.LocalFileDisplay.current.reduceMotion
        androidx.compose.runtime.CompositionLocalProvider(
            com.filesapp.core.ui.LocalBottomOverlayPadding provides if (showMini) MiniPlayerHeight + 12.dp else 0.dp,
        ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
            enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(if (still) 150 else 700)) },
            exitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(if (still) 150 else 700)) },
        ) {
            onboardingScreen(onFinished = {
                navController.navigate(HomeRoute) { popUpTo(OnboardingRoute) { inclusive = true } }
            })
            homeScreen(homeNavigator)
            browserScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = navController::navigateToFolder,
                onCrumb = { path ->
                    if (!navController.popBackStack(BrowserRoute(BrowserSource.Directory, path), inclusive = false)) navController.navigateToFolder(path)
                },
                onSearch = navController::navigateToSearch,
                onPickDestination = navController::navigateToPicker,
                onOpenFile = ::openFile,
                onAddToSafe = { paths -> navController.navigateToSafe(paths) },
                onSendNearby = navController::navigateToNearbySend,
            )
            pickerScreen(
                onBack = { navController.popBackStack() },
                onChosen = { path -> navController.previousBackStackEntry?.savedStateHandle?.set(PICKED_FOLDER_KEY, path); navController.popBackStack() },
                onOpenDrive = { navController.popBackStack(); navController.navigateToDrive("root", context.getString(R.string.picker_drive_title)) },
                onOpenServer = { id -> navController.popBackStack(); navController.navigateToRemote(id) },
            )
            searchScreen(onBack = { navController.popBackStack() }, onOpenFile = ::openFile)
            settingsScreen(onBack = { navController.popBackStack() }, onOpenDrive = { navController.navigateToDrive() }, onNavigate = { navController.navigate(it) })
            storageScreen(
                onBack = { navController.popBackStack() },
                onFreeUpSpace = { navController.navigate(CleanRoute) { launchSingleTop = true } },
                onBrowseAll = { navController.navigateToFolder(phoneRoot()) },
                onOpenTrash = navController::navigateToTrash,
                onOpenCategory = navController::navigateToCategory,
            )
            otherStorageScreen(
                onBack = { navController.popBackStack() },
                onOpenVolume = navController::navigateToFolder,
                onAddServer = { navController.navigateToServerEdit() },
                onOpenServer = { id -> navController.navigateToRemote(id) },
                onOpenDrive = { navController.navigateToDrive() },
            )
            driveScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { id, title -> navController.navigateToDrive(id, title) },
                onOpenFile = ::openFile,
                onOpenLocalFolder = navController::navigateToFolder,
            )
            serverEditScreen(
                onBack = { navController.popBackStack() },
                onSaved = { id, isNew -> navController.popBackStack(); if (isNew) navController.navigateToRemote(id) },
                onDeleted = { if (!navController.popBackStack(OtherStorageRoute, inclusive = false)) navController.popBackStack() },
            )
            remoteBrowserScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { id, path -> navController.navigateToRemote(id, path) },
                onOpenFile = ::openFile,
                onEditServer = { id -> navController.navigateToServerEdit(id) },
                onOpenLocalFolder = navController::navigateToFolder,
            )
            trashScreen(onBack = { navController.popBackStack() })
            cleanScreen(onBack = { navController.popBackStack() }, onReview = navController::navigateToCleanReview)
            cleanReviewScreen(
                onBack = { navController.popBackStack() },
                onReviewDuplicates = { navController.popBackStack(); navController.navigateToCleanReview(com.filesapp.core.model.CleanKind.Duplicates) },
            )
            nowPlayingScreen(onCollapse = { navController.popBackStack() }, reduceMotion = still)
            videoScreen(onBack = { navController.popBackStack() })
            imageViewerScreen(onBack = { navController.popBackStack() }, onEdit = navController::navigateToImageEdit)
            imageEditScreen(onBack = { navController.popBackStack() })
            codeScreen(onBack = { navController.popBackStack() })
            svgScreen(onBack = { navController.popBackStack() })
            apkScreen(onBack = { navController.popBackStack() })
            installedAppsScreen(onBack = { navController.popBackStack() }, onOpenApp = { navController.navigateToAppDetails(it) })
            appDetailsScreen(onBack = { navController.popBackStack() })
            contactsScreen(
                onBack = { navController.popBackStack() },
                onViewAsText = { navController.navigateToCode(it) },
                onExportPhoneContacts = { navController.navigateToContactsExport(it) },
            )
            scannerScreen(
                onBack = { navController.popBackStack() },
                onPickFolder = { navController.navigateToPicker(PickerKind.ChooseFolder, emptyList()) },
                onSaved = { path -> navController.popBackStack(); java.io.File(path).let { f -> openFile(FileItem(f.absolutePath, f.name, false, f.length(), f.lastModified())) } },
            )
            contactsExportScreen(onBack = { navController.popBackStack() }, onCreated = { navController.popBackStack() })
            documentScreen(onBack = { navController.popBackStack() })
            archiveScreen(
                onBack = { navController.popBackStack() },
                onOpenFile = ::openFile,
                onPickFolder = { navController.navigateToPicker(PickerKind.ChooseFolder, emptyList()) },
                onFreeUpSpace = { freeUpSpace() },
                onShowFormats = { navController.navigateToArchiveFormats() },
            )
            safeScreen(onBack = { navController.popBackStack() }, onOpenFile = ::openFile)
            nearbyScreen(onOpenTransfer = { navController.navigateToNearbyTransfer() }, onBack = { navController.popBackStack() })
            nearbyTransferScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { path -> navController.popBackStack(); navController.navigateToFolder(path) },
            )
        }

        }
        if (destination?.hasRoute(VideoRoute::class) != true) {
            com.filesapp.feature.video.impl.InAppPipHost(onExpand = { path -> navController.navigateToVideo(path) })
        }
        if (showMini) {
            MiniPlayerHost(
                onOpen = { navController.navigateToNowPlaying() },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = if (selectedTab >= 0) 76.dp else 16.dp),
            )
        }

        openWith?.let { item ->
            OpenWithSheet(item, onDismiss = { openWith = null }) { choice, always ->
                if (always) OpenWithMemory.set(context, item, choice)
                openWith = null
                runOpenWith(item, choice)
            }
        }
        if (noTorrentApp) {
            FilesDialog(
                onDismissRequest = { noTorrentApp = false },
                title = stringResource(R.string.torrent_no_app_title),
                body = stringResource(R.string.torrent_no_app_body),
                actions = {
                    DialogButton(stringResource(R.string.op_close), { noTorrentApp = false })
                    DialogButton(stringResource(R.string.torrent_find_app), { noTorrentApp = false; context.openTorrentStoreSearch() }, style = DialogButtonStyle.Primary)
                },
            )
        }
        missingFile?.let { m ->
            FilesDialog(
                onDismissRequest = { missingFile = null },
                title = stringResource(R.string.missing_title),
                body = stringResource(R.string.missing_body, m.name),
                actions = {
                    DialogButton(stringResource(R.string.missing_keep), { missingFile = null })
                    DialogButton(stringResource(R.string.missing_remove), { openFileVm.forgetMissing(m.path); missingFile = null }, style = DialogButtonStyle.Primary)
                },
            )
        }

        OperationHost(
            onOpenFolder = navController::navigateToFolder,
            onChooseFolder = { kind, sources ->
                navController.navigateToPicker(if (kind == com.filesapp.core.model.OperationKind.Move) PickerKind.Move else PickerKind.Copy, sources)
            },
            onFreeUpSpace = { freeUpSpace() },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(bottom = (if (selectedTab >= 0) com.filesapp.core.designsystem.component.BottomBarHeight + 12.dp else 16.dp) + (if (showMini) MiniPlayerHeight + 12.dp else 0.dp)),
        )

        com.filesapp.core.designsystem.component.FilesMessageHost(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
                .padding(bottom = (if (selectedTab >= 0) com.filesapp.core.designsystem.component.BottomBarHeight + 12.dp else 16.dp) + (if (showMini) MiniPlayerHeight + 12.dp else 0.dp)),
        )

        AnimatedVisibility(
            visible = selectedTab >= 0,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            val items = TopLevel.entries.map { NavPillItem(it.icon, stringResource(it.label)) }
            FilesBottomBar(
                items = items,
                selectedIndex = selectedTab.coerceAtLeast(0),
                onSelect = { index -> switchTab(TopLevel.entries[index]) },
                hazeState = hazeState,
            )
        }
    }
}
