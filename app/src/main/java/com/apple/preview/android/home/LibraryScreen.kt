package com.apple.preview.android.home

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.R
import com.apple.preview.android.settings.AppLanguage
import com.apple.preview.android.settings.PreviewSettings
import com.apple.preview.android.settings.PreviewSettingsPage
import com.apple.preview.android.settings.SettingsEntryLocation
import com.apple.preview.android.settings.SidebarHighlightColor
import com.apple.preview.android.settings.SidebarHighlightMode
import com.apple.preview.android.settings.StartupHomeTab
import com.apple.preview.android.settings.ToastFeedbackLevel
import com.apple.preview.android.settings.UiFontSize
import com.apple.preview.android.settings.appStrings
import com.apple.preview.android.viewer.SfSymbols
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleMenuItem
import com.apple.preview.liquidglass.AppleSpinner
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassHost
import com.apple.preview.liquidglass.LiquidGlassPill
import com.apple.preview.liquidglass.LiquidGlassSegmentButton
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewDropdownMenu
import com.apple.preview.liquidglass.PreviewMotion
import com.apple.preview.liquidglass.rememberBottomCornerSafeInset
import com.apple.preview.liquidglass.rememberAppleFontFamily
import com.apple.preview.storage.BookEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    settings: PreviewSettings = PreviewSettings(),
    darkTheme: Boolean,
    onSelectThemeOverride: (Boolean?) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectHighlightMode: (SidebarHighlightMode) -> Unit = {},
    onSelectHighlightColor: (SidebarHighlightColor) -> Unit = {},
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit = {},
    onToggleReadingProgressBar: (Boolean) -> Unit = {},
    onToggleFullSizeFolderCard: (Boolean) -> Unit = {},
    onToggleHomeSidebarDefault: (Boolean) -> Unit = {},
    onSelectStartupHomeTab: (StartupHomeTab) -> Unit = {},
    onToggleCustomSort: (Boolean) -> Unit = {},
    onToggleTapFullScreen: (Boolean) -> Unit = {},
    onSelectSettingsEntryLocation: (SettingsEntryLocation) -> Unit = {},
    onSelectSection: (LibrarySection) -> Unit,
    onOpenBook: (BookEntity) -> Unit,
    onImportPdfClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleGrid: (Boolean) -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onMoveBookCustomOrder: (String, Int) -> Unit = { _, _ -> },
    onCreateVirtualFolder: (String, String?) -> Unit = { _, _ -> },
    onRenameVirtualFolder: (String, String) -> Unit = { _, _ -> },
    onDeleteVirtualFolder: (String) -> Unit = {},
    onOpenVirtualFolder: (String?) -> Unit = {},
    onToggleBookInVirtualFolder: (String, String) -> Unit = { _, _ -> },
    onSetVirtualFolderBooks: (String, Set<String>) -> Unit = { _, _ -> },
    onRemoveBookFromVirtualFolder: (String, String) -> Unit = { _, _ -> },
    onNavigateDeviceDir: (File) -> Unit = {},
    onNavigateDeviceUp: () -> Boolean = { false },
    onOpenDevicePdfFile: (File) -> Unit = {},
    onDeleteBook: (String) -> Unit
) {
    val s = appStrings()
    val activeVirtualFolder = remember(state.virtualFolders, state.activeVirtualFolderId) {
        state.virtualFolders.firstOrNull { it.id == state.activeVirtualFolderId }
    }
    val sectionTitle = s.sectionLabel(state.section.name)
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isLandscapeSplit = screenWidthDp >= 840

    val canvasBg = if (darkTheme) Color(0xFF1C1C1E) else Color.White
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val dividerColor = if (darkTheme) PreviewColors.DividerDark else PreviewColors.DividerLight

    var showAddMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSettingsPage by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var createFolderInitialBookId by remember { mutableStateOf<String?>(null) }
    var renamingFolder by remember { mutableStateOf<VirtualFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<VirtualFolder?>(null) }
    var managingFolderId by remember { mutableStateOf<String?>(null) }
    var portraitSearchExpanded by remember { mutableStateOf(false) }
    var sidebarVisible by remember { mutableStateOf(settings.homeSidebarDefaultOpen) }
    val showDockedSidebar = isLandscapeSplit && sidebarVisible
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomCornerSafe = rememberBottomCornerSafeInset(minFallback = 8.dp)

    BackHandler(
        enabled = !showSettingsPage && (
            activeVirtualFolder != null ||
                (state.section == LibrarySection.ON_DEVICE && state.deviceCurrentPath != state.deviceRootPath)
            )
    ) {
        if (activeVirtualFolder != null) {
            onOpenVirtualFolder(null)
        } else if (state.section == LibrarySection.ON_DEVICE) {
            onNavigateDeviceUp()
        }
    }
    val homeScale by animateFloatAsState(
        targetValue = if (showSettingsPage) 0.965f else 1f,
        animationSpec = PreviewMotion.appleSpring(),
        label = "homeSettingsDepthScale"
    )
    val homeAlpha by animateFloatAsState(
        targetValue = if (showSettingsPage) 0.82f else 1f,
        animationSpec = PreviewMotion.appleSpring(),
        label = "homeSettingsDepthAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (darkTheme) Color(0xFF141414) else Color(0xFFF5F5F5))
    ) {
    LiquidGlassHost(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = homeScale
                scaleY = homeScale
                alpha = homeAlpha
            }
            .background(canvasBg),
        backdrop = {
            Row(modifier = Modifier.fillMaxSize()) {
                // Exact macOS 27 full-height docked 196dp sidebar (pixel-locked 1:1 with Detail page sidebar, collapsible via ◧!)
                if (showDockedSidebar) {
                    DockedAppleBrowserSidebar(
                        state = state,
                        settings = settings,
                        settingsActive = showSettingsPage,
                        darkTheme = darkTheme,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onSelectSection = { sec ->
                            showSettingsPage = false
                            onSelectSection(sec)
                        },
                        onImportPdfClick = onImportPdfClick,
                        onOpenSettings = { showSettingsPage = true }
                    )
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .fillMaxHeight()
                            .background(dividerColor)
                    )
                }

                // Crisp Document Browser canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(canvasBg)
                ) {
                    if (state.section == LibrarySection.ON_DEVICE) {
                        DeviceStorageBrowserView(
                            state = state,
                            isLandscapeSplit = isLandscapeSplit,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onNavigateDir = onNavigateDeviceDir,
                            onNavigateUp = { onNavigateDeviceUp() },
                            onOpenPdfFile = onOpenDevicePdfFile
                        )
                    } else {
                        val rootFolders = if (activeVirtualFolder == null) state.virtualFolders else emptyList()
                        val validLibraryIds = remember(state.allLibraryBooks) { state.allLibraryBooks.map { it.id }.toSet() }
                        val booksById = remember(state.allLibraryBooks) { state.allLibraryBooks.associateBy { it.id } }

                        if (!state.isLibraryLoaded && state.books.isEmpty() && rootFolders.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                AppleSpinner(modifier = Modifier.size(24.dp), color = secondaryText)
                            }
                        } else if (state.books.isEmpty() && rootFolders.isEmpty() && !state.isImporting) {
                            if (activeVirtualFolder != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            start = if (isLandscapeSplit) 30.dp else 22.dp,
                                            end = if (isLandscapeSplit) 30.dp else 22.dp,
                                            top = statusBarTop + (if (isLandscapeSplit) 64.dp else 68.dp),
                                            bottom = navBarBottom + bottomCornerSafe + (if (isLandscapeSplit) 36.dp else 102.dp)
                                        )
                                ) {
                                    if (!isLandscapeSplit) {
                                        PortraitLargeHeader(
                                            title = activeVirtualFolder.name,
                                            count = 0,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText
                                        )
                                        Spacer(Modifier.height(22.dp))
                                    }
                                    VirtualFolderHeaderBar(
                                        folderName = activeVirtualFolder.name,
                                        itemCount = 0,
                                        darkTheme = darkTheme,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText,
                                        onBackToFolders = { onOpenVirtualFolder(null) },
                                        onManageDocsClick = { managingFolderId = activeVirtualFolder.id },
                                        onRenameFolder = { renamingFolder = activeVirtualFolder },
                                        onDeleteFolder = { deletingFolder = activeVirtualFolder }
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            AppleIcon(SfSymbols.Doc, null, tint = secondaryText.copy(alpha = 0.45f), modifier = Modifier.size(46.dp))
                                            AppleText(
                                                text = if (s.isEn) "This folder is empty" else "此文件夹暂无文稿",
                                                color = primaryText,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            val addBtnInteraction = remember { MutableInteractionSource() }
                                            val addBtnPressed by addBtnInteraction.collectIsPressedAsState()
                                            val addBtnScale by animateFloatAsState(
                                                targetValue = if (addBtnPressed) 0.96f else 1f,
                                                animationSpec = PreviewMotion.tactileSpring(),
                                                label = "emptyFolderAddBtnScale"
                                            )
                                            LiquidGlassPill(
                                                modifier = Modifier
                                                    .graphicsLayer {
                                                        scaleX = addBtnScale
                                                        scaleY = addBtnScale
                                                    }
                                                    .clickable(
                                                        interactionSource = addBtnInteraction,
                                                        indication = null
                                                    ) { managingFolderId = activeVirtualFolder.id },
                                                darkTheme = darkTheme,
                                                height = 42.dp,
                                                horizontalPadding = 18.dp
                                            ) {
                                                AppleIcon(
                                                    drawableRes = SfSymbols.Plus,
                                                    contentDescription = null,
                                                    tint = primaryText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                AppleText(
                                                    text = if (s.isEn) "Add Documents" else "添加文稿到此文件夹",
                                                    color = primaryText,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                EmptyLibraryView(
                                    darkTheme = darkTheme,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    onImportPdfClick = onImportPdfClick,
                                    onCreateFolderClick = {
                                        createFolderInitialBookId = null
                                        showCreateFolderDialog = true
                                    }
                                )
                            }
                        } else if (state.isGridView) {
                            val isCustomSort = settings.enableCustomSort && state.sort == LibrarySort.CUSTOM && (state.books.size > 1 || rootFolders.isNotEmpty())
                            val haptic = LocalHapticFeedback.current
                            val latestBooks by rememberUpdatedState(state.books)
                            val latestRootFolders by rememberUpdatedState(rootFolders)
                            val bookBounds = remember { mutableStateMapOf<String, Rect>() }
                            val folderBounds = remember { mutableStateMapOf<String, Rect>() }
                            val folderDropPulse = remember { mutableStateMapOf<String, Int>() }
                            var pressedBookId by remember { mutableStateOf<String?>(null) }
                            var draggingBookId by remember { mutableStateOf<String?>(null) }
                            var dragOffset by remember { mutableStateOf(Offset.Zero) }
                            var hoveredFolderId by remember { mutableStateOf<String?>(null) }
                            var externalContextMenuBookId by remember { mutableStateOf<String?>(null) }

                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = if (isLandscapeSplit) 170.dp else 148.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = if (isLandscapeSplit) 30.dp else 22.dp,
                                    end = if (isLandscapeSplit) 30.dp else 22.dp,
                                    top = statusBarTop + (if (isLandscapeSplit) 64.dp else 68.dp),
                                    bottom = navBarBottom + bottomCornerSafe + (if (isLandscapeSplit) 36.dp else 102.dp)
                                ),
                                horizontalArrangement = Arrangement.spacedBy(if (isLandscapeSplit) 28.dp else 22.dp),
                                verticalArrangement = Arrangement.spacedBy(26.dp)
                            ) {
                                if (!isLandscapeSplit) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "portrait_title") {
                                        PortraitLargeHeader(
                                            title = activeVirtualFolder?.name ?: sectionTitle,
                                            count = rootFolders.size + state.books.size,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText
                                        )
                                    }
                                }
                                if (activeVirtualFolder != null) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "vfolder_header") {
                                        VirtualFolderHeaderBar(
                                            folderName = activeVirtualFolder.name,
                                            itemCount = state.books.size,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onBackToFolders = { onOpenVirtualFolder(null) },
                                            onManageDocsClick = { managingFolderId = activeVirtualFolder.id },
                                            onRenameFolder = { renamingFolder = activeVirtualFolder },
                                            onDeleteFolder = { deletingFolder = activeVirtualFolder }
                                        )
                                    }
                                }
                                itemsIndexed(rootFolders, key = { _, f -> "folder_${f.id}" }) { _, folder ->
                                    val folderBooks = remember(folder.bookIds, booksById) {
                                        folder.bookIds.mapNotNull { booksById[it] }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { coords ->
                                                if (draggingBookId == null) {
                                                    folderBounds[folder.id] = coords.boundsInWindow()
                                                }
                                            }
                                    ) {
                                        FolderGridCard(
                                            folder = folder,
                                            itemCount = folderBooks.size,
                                            previewBooks = folderBooks,
                                            fullSizeCard = settings.fullSizeFolderCard,
                                            isDropTarget = hoveredFolderId == folder.id,
                                            dropPulseNonce = folderDropPulse[folder.id] ?: 0,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onOpenFolder = { onOpenVirtualFolder(folder.id) },
                                            onManageDocs = { managingFolderId = folder.id },
                                            onRenameFolder = { renamingFolder = folder },
                                            onDeleteFolder = { deletingFolder = folder }
                                        )
                                    }
                                }
                                itemsIndexed(state.books, key = { _, b -> b.id }) { _, book ->
                                    val isDragging = draggingBookId == book.id
                                    val isOverFolder = isDragging && hoveredFolderId != null
                                    val dragScale by animateFloatAsState(
                                        targetValue = when {
                                            isOverFolder -> 0.72f
                                            isDragging -> 1.05f
                                            else -> 1f
                                        },
                                        animationSpec = PreviewMotion.tactileSpring(),
                                        label = "gridDragLiftScale"
                                    )
                                    val gridDragModifier = if (isCustomSort) {
                                        Modifier.pointerInput(book.id, true) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                pressedBookId = book.id
                                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                                val touchSlop = viewConfiguration.touchSlop
                                                var upBeforeLongPress = false
                                                var cancelledByScroll = false

                                                val timedOut = withTimeoutOrNull(longPressTimeout) {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!change.pressed) {
                                                            if (!change.isConsumed) {
                                                                upBeforeLongPress = true
                                                                change.consume()
                                                            }
                                                            break
                                                        }
                                                        if ((change.position - down.position).getDistance() > touchSlop) {
                                                            cancelledByScroll = true
                                                            break
                                                        }
                                                    }
                                                    false
                                                } == null

                                                if (!timedOut) {
                                                    if (pressedBookId == book.id) pressedBookId = null
                                                    if (upBeforeLongPress && !cancelledByScroll) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onOpenBook(book)
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                // Long-press confirmed: distinguish stationary menu vs drag/drop
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val snapshotBooks = latestBooks
                                                val startIdx = snapshotBooks.indexOfFirst { it.id == book.id }
                                                val slots = snapshotBooks.mapNotNull { b -> bookBounds[b.id] }
                                                val folderRects = latestRootFolders.mapNotNull { f ->
                                                    folderBounds[f.id]?.let { f.id to it }
                                                }
                                                val canReorder = startIdx >= 0 && slots.size == snapshotBooks.size && snapshotBooks.size > 1
                                                val selfRect = bookBounds[book.id]

                                                var startedDragging = false
                                                var currentSlotIdx = startIdx
                                                var pointerWin = (selfRect?.topLeft ?: Offset.Zero) + down.position
                                                var activeHoverFolderId: String? = null

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    val delta = change.positionChange()
                                                    if (!startedDragging) {
                                                        val dist = (change.position - down.position).getDistance()
                                                        if (dist >= touchSlop && (canReorder || folderRects.isNotEmpty())) {
                                                            startedDragging = true
                                                            if (pressedBookId == book.id) pressedBookId = null
                                                            draggingBookId = book.id
                                                            dragOffset = change.position - down.position
                                                            pointerWin = (selfRect?.topLeft ?: Offset.Zero) + change.position
                                                        }
                                                        change.consume()
                                                    } else {
                                                        change.consume()
                                                        dragOffset += delta
                                                        pointerWin += delta

                                                        val hitFolderId = folderRects.firstOrNull { (_, r) ->
                                                            pointerWin.x in (r.left - 10f)..(r.right + 10f) &&
                                                                pointerWin.y in (r.top - 10f)..(r.bottom + 10f)
                                                        }?.first

                                                        if (hitFolderId != activeHoverFolderId) {
                                                            activeHoverFolderId = hitFolderId
                                                            hoveredFolderId = hitFolderId
                                                            if (hitFolderId != null) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }

                                                        if (hitFolderId == null && canReorder && currentSlotIdx >= 0) {
                                                            val targetIdx = slots.indexOfFirst { r ->
                                                                val dx = r.width * 0.15f
                                                                val dy = r.height * 0.15f
                                                                pointerWin.x in (r.left + dx)..(r.right - dx) &&
                                                                    pointerWin.y in (r.top + dy)..(r.bottom - dy)
                                                            }
                                                            if (targetIdx >= 0 && targetIdx != currentSlotIdx) {
                                                                val stepDelta = targetIdx - currentSlotIdx
                                                                val fromSlot = slots[currentSlotIdx]
                                                                val toSlot = slots[targetIdx]
                                                                onMoveBookCustomOrder(book.id, stepDelta)
                                                                dragOffset -= (toSlot.topLeft - fromSlot.topLeft)
                                                                currentSlotIdx = targetIdx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }
                                                    }
                                                }

                                                if (pressedBookId == book.id) pressedBookId = null
                                                val droppedIntoFolder = activeHoverFolderId
                                                hoveredFolderId = null
                                                if (startedDragging) {
                                                    if (draggingBookId == book.id) {
                                                        draggingBookId = null
                                                        dragOffset = Offset.Zero
                                                    }
                                                    if (droppedIntoFolder != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        folderDropPulse[droppedIntoFolder] = (folderDropPulse[droppedIntoFolder] ?: 0) + 1
                                                        onToggleBookInVirtualFolder(droppedIntoFolder, book.id)
                                                    }
                                                } else {
                                                    externalContextMenuBookId = book.id
                                                }
                                            }
                                        }
                                    } else Modifier
                                    Box(
                                        modifier = Modifier
                                            .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                            .zIndex(if (isDragging) 12f else 0f)
                                            .onGloballyPositioned { coords ->
                                                if (draggingBookId == null) {
                                                    bookBounds[book.id] = coords.boundsInWindow()
                                                }
                                            }
                                            .graphicsLayer {
                                                translationX = if (isDragging) dragOffset.x else 0f
                                                translationY = if (isDragging) dragOffset.y else 0f
                                                scaleX = dragScale
                                                scaleY = dragScale
                                                alpha = when {
                                                    isOverFolder -> 0.85f
                                                    isDragging -> 0.94f
                                                    else -> 1f
                                                }
                                            }
                                    ) {
                                        PurePaperBookItem(
                                            book = book,
                                            showReadingProgressBar = settings.showReadingProgressBar,
                                            useExternalGestureHandler = isCustomSort,
                                            externalPressed = pressedBookId == book.id,
                                            externalShowMenu = externalContextMenuBookId == book.id,
                                            onDismissExternalMenu = {
                                                if (externalContextMenuBookId == book.id) externalContextMenuBookId = null
                                            },
                                            dragModifier = gridDragModifier,
                                            showFolderActions = true,
                                            virtualFolders = state.virtualFolders,
                                            activeVirtualFolder = activeVirtualFolder,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onClick = { onOpenBook(book) },
                                            onToggleInFolder = { fid -> onToggleBookInVirtualFolder(fid, book.id) },
                                            onCreateFolderWithBook = if (activeVirtualFolder == null) {
                                                {
                                                    createFolderInitialBookId = book.id
                                                    showCreateFolderDialog = true
                                                }
                                            } else null,
                                            onRemoveFromActiveFolder = activeVirtualFolder?.let { f ->
                                                { onRemoveBookFromVirtualFolder(f.id, book.id) }
                                            },
                                            onDelete = { onDeleteBook(book.id) }
                                        )
                                    }
                                }
                            }
                        } else {
                            val isCustomSort = settings.enableCustomSort && state.sort == LibrarySort.CUSTOM && (state.books.size > 1 || rootFolders.isNotEmpty())
                            val haptic = LocalHapticFeedback.current
                            val latestBooks by rememberUpdatedState(state.books)
                            val latestRootFolders by rememberUpdatedState(rootFolders)
                            val rowBounds = remember { mutableStateMapOf<String, Rect>() }
                            val folderRowBounds = remember { mutableStateMapOf<String, Rect>() }
                            val folderRowDropPulse = remember { mutableStateMapOf<String, Int>() }
                            var pressedListBookId by remember { mutableStateOf<String?>(null) }
                            var draggingBookId by remember { mutableStateOf<String?>(null) }
                            var dragOffsetY by remember { mutableStateOf(0f) }
                            var hoveredListFolderId by remember { mutableStateOf<String?>(null) }
                            var externalListMenuBookId by remember { mutableStateOf<String?>(null) }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = if (isLandscapeSplit) 18.dp else 18.dp,
                                    end = if (isLandscapeSplit) 18.dp else 18.dp,
                                    top = statusBarTop + (if (isLandscapeSplit) 56.dp else 68.dp),
                                    bottom = navBarBottom + bottomCornerSafe + (if (isLandscapeSplit) 38.dp else 102.dp)
                                )
                            ) {
                                item(key = "list_header_block") {
                                    if (!isLandscapeSplit) {
                                        PortraitLargeHeader(
                                            title = sectionTitle,
                                            count = state.books.size,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText
                                        )
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    if (activeVirtualFolder != null) {
                                        VirtualFolderHeaderBar(
                                            folderName = activeVirtualFolder.name,
                                            itemCount = state.books.size,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onBackToFolders = { onOpenVirtualFolder(null) },
                                            onManageDocsClick = { managingFolderId = activeVirtualFolder.id },
                                            onRenameFolder = { renamingFolder = activeVirtualFolder },
                                            onDeleteFolder = { deletingFolder = activeVirtualFolder }
                                        )
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    if (isLandscapeSplit) {
                                        FinderListColumnHeader(
                                            darkTheme = darkTheme,
                                            secondaryText = secondaryText
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                                itemsIndexed(rootFolders, key = { _, f -> "folder_row_${f.id}" }) { idx, folder ->
                                    Column(
                                        modifier = Modifier
                                            .animateItem()
                                            .onGloballyPositioned { coords ->
                                                if (draggingBookId == null) {
                                                    folderRowBounds[folder.id] = coords.boundsInWindow()
                                                }
                                            }
                                    ) {
                                        FolderListRow(
                                            folder = folder,
                                            itemCount = folder.bookIds.count { it in validLibraryIds },
                                            index = idx,
                                            isLandscape = isLandscapeSplit,
                                            isDropTarget = hoveredListFolderId == folder.id,
                                            dropPulseNonce = folderRowDropPulse[folder.id] ?: 0,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onOpenFolder = { onOpenVirtualFolder(folder.id) },
                                            onManageDocs = { managingFolderId = folder.id },
                                            onRenameFolder = { renamingFolder = folder },
                                            onDeleteFolder = { deletingFolder = folder }
                                        )
                                        AppleHairlineDivider(
                                            darkTheme = darkTheme,
                                            modifier = Modifier.padding(start = 52.dp)
                                        )
                                    }
                                }
                                itemsIndexed(state.books, key = { _, b -> b.id }) { idx, book ->
                                    val isDragging = draggingBookId == book.id
                                    val isOverFolder = isDragging && hoveredListFolderId != null
                                    val liftScale by animateFloatAsState(
                                        targetValue = when {
                                            isOverFolder -> 0.94f
                                            isDragging -> 1.018f
                                            else -> 1f
                                        },
                                        animationSpec = PreviewMotion.tactileSpring(),
                                        label = "listDragLiftScale"
                                    )
                                    val listDragModifier = if (isCustomSort) {
                                        Modifier.pointerInput(book.id, true) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                pressedListBookId = book.id
                                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                                val touchSlop = viewConfiguration.touchSlop
                                                var upBeforeLongPress = false
                                                var cancelledByScroll = false

                                                val timedOut = withTimeoutOrNull(longPressTimeout) {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!change.pressed) {
                                                            if (!change.isConsumed) {
                                                                upBeforeLongPress = true
                                                                change.consume()
                                                            }
                                                            break
                                                        }
                                                        if ((change.position - down.position).getDistance() > touchSlop) {
                                                            cancelledByScroll = true
                                                            break
                                                        }
                                                    }
                                                    false
                                                } == null

                                                if (!timedOut) {
                                                    if (pressedListBookId == book.id) pressedListBookId = null
                                                    if (upBeforeLongPress && !cancelledByScroll) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onOpenBook(book)
                                                    }
                                                    return@awaitEachGesture
                                                }

                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val snapshotBooks = latestBooks
                                                val startIdx = snapshotBooks.indexOfFirst { it.id == book.id }
                                                val slots = snapshotBooks.mapNotNull { b -> rowBounds[b.id] }
                                                val folderRects = latestRootFolders.mapNotNull { f ->
                                                    folderRowBounds[f.id]?.let { f.id to it }
                                                }
                                                val canReorder = startIdx >= 0 && slots.size == snapshotBooks.size && snapshotBooks.size > 1
                                                val selfRect = rowBounds[book.id]

                                                var startedDragging = false
                                                var currentSlotIdx = startIdx
                                                var pointerY = (selfRect?.top ?: 0f) + down.position.y
                                                var activeHoverFolderId: String? = null

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    val deltaY = change.positionChange().y
                                                    if (!startedDragging) {
                                                        val dist = (change.position - down.position).getDistance()
                                                        if (dist >= touchSlop && (canReorder || folderRects.isNotEmpty())) {
                                                            startedDragging = true
                                                            if (pressedListBookId == book.id) pressedListBookId = null
                                                            draggingBookId = book.id
                                                            dragOffsetY = change.position.y - down.position.y
                                                            pointerY = (selfRect?.top ?: 0f) + change.position.y
                                                        }
                                                        change.consume()
                                                    } else {
                                                        change.consume()
                                                        dragOffsetY += deltaY
                                                        pointerY += deltaY

                                                        val hitFolderId = folderRects.firstOrNull { (_, r) ->
                                                            pointerY in (r.top - 4f)..(r.bottom + 4f)
                                                        }?.first

                                                        if (hitFolderId != activeHoverFolderId) {
                                                            activeHoverFolderId = hitFolderId
                                                            hoveredListFolderId = hitFolderId
                                                            if (hitFolderId != null) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }

                                                        if (hitFolderId == null && canReorder && currentSlotIdx >= 0) {
                                                            val targetIdx = slots.indexOfFirst { r ->
                                                                val dy = r.height * 0.15f
                                                                pointerY in (r.top + dy)..(r.bottom - dy)
                                                            }
                                                            if (targetIdx >= 0 && targetIdx != currentSlotIdx) {
                                                                val stepDelta = targetIdx - currentSlotIdx
                                                                val fromSlot = slots[currentSlotIdx]
                                                                val toSlot = slots[targetIdx]
                                                                onMoveBookCustomOrder(book.id, stepDelta)
                                                                dragOffsetY -= (toSlot.top - fromSlot.top)
                                                                currentSlotIdx = targetIdx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }
                                                    }
                                                }

                                                if (pressedListBookId == book.id) pressedListBookId = null
                                                val droppedIntoFolder = activeHoverFolderId
                                                hoveredListFolderId = null
                                                if (startedDragging) {
                                                    if (draggingBookId == book.id) {
                                                        draggingBookId = null
                                                        dragOffsetY = 0f
                                                    }
                                                    if (droppedIntoFolder != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        folderRowDropPulse[droppedIntoFolder] = (folderRowDropPulse[droppedIntoFolder] ?: 0) + 1
                                                        onToggleBookInVirtualFolder(droppedIntoFolder, book.id)
                                                    }
                                                } else {
                                                    externalListMenuBookId = book.id
                                                }
                                            }
                                        }
                                    } else Modifier
                                    Column(
                                        modifier = Modifier
                                            .then(if (!isDragging) Modifier.animateItem() else Modifier)
                                            .zIndex(if (isDragging) 12f else 0f)
                                            .onGloballyPositioned { coords ->
                                                if (draggingBookId == null) {
                                                    rowBounds[book.id] = coords.boundsInWindow()
                                                }
                                            }
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                scaleX = liftScale
                                                scaleY = liftScale
                                                alpha = if (isOverFolder) 0.85f else 1f
                                                shadowElevation = if (isDragging) 18f else 0f
                                            }
                                    ) {
                                        FinderAppleListRow(
                                            book = book,
                                            useExternalGestureHandler = isCustomSort,
                                            externalPressed = pressedListBookId == book.id,
                                            externalShowMenu = externalListMenuBookId == book.id,
                                            onDismissExternalMenu = {
                                                if (externalListMenuBookId == book.id) externalListMenuBookId = null
                                            },
                                            dragModifier = listDragModifier,
                                            showFolderActions = true,
                                            virtualFolders = state.virtualFolders,
                                            activeVirtualFolder = activeVirtualFolder,
                                            isLandscape = isLandscapeSplit,
                                            darkTheme = darkTheme,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            onClick = { onOpenBook(book) },
                                            onToggleInFolder = { fid -> onToggleBookInVirtualFolder(fid, book.id) },
                                            onCreateFolderWithBook = if (activeVirtualFolder == null) {
                                                {
                                                    createFolderInitialBookId = book.id
                                                    showCreateFolderDialog = true
                                                }
                                            } else null,
                                            onRemoveFromActiveFolder = activeVirtualFolder?.let { f ->
                                                { onRemoveBookFromVirtualFolder(f.id, book.id) }
                                            },
                                            onDelete = { onDeleteBook(book.id) }
                                        )
                                        if (idx < state.books.lastIndex && !isDragging) {
                                            AppleHairlineDivider(
                                                darkTheme = darkTheme,
                                                modifier = Modifier.padding(start = 52.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        overlay = {
            // Authentic macOS 27 Document Browser top toolbar (1:1 icon size, Liquid Glass overlay, & baseline with Detail page!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                if (showDockedSidebar) {
                    // Left 204dp sidebar header inside overlay (matching macOS 27 Music 208pt sidebar proportion)
                    Row(
                        modifier = Modifier
                            .width(204.75.dp)
                            .statusBarsPadding()
                            .padding(start = 14.dp, end = 9.75.dp, top = 2.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_preview_brand),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            AppleText(
                                text = s.appName,
                                color = primaryText,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidGlassPill(
                            darkTheme = darkTheme,
                            height = 38.dp,
                            horizontalPadding = 4.dp
                        ) {
                            LiquidGlassSegmentButton(
                                onClick = { sidebarVisible = false },
                                darkTheme = darkTheme,
                                horizontalPadding = 7.dp
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.SidebarLeft,
                                    contentDescription = if (s.isEn) "Hide Sidebar" else "隐藏侧边栏",
                                    tint = primaryText,
                                    modifier = Modifier.size(24.5.dp)
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (isLandscapeSplit) {
                                if (darkTheme) Color(0xF01C1C1E) else Color(0xF5FFFFFF)
                            } else {
                                Color.Transparent
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                start = if (isLandscapeSplit) 16.dp else 20.dp,
                                end = if (isLandscapeSplit) 10.dp else 18.dp,
                                top = if (isLandscapeSplit) 2.dp else 8.dp,
                                bottom = if (isLandscapeSplit) 8.dp else 10.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscapeSplit) 8.dp else 10.dp)
                    ) {
                        if (isLandscapeSplit) {
                            if (!sidebarVisible) {
                                LiquidGlassPill(
                                    darkTheme = darkTheme,
                                    height = 38.dp,
                                    horizontalPadding = 4.dp
                                ) {
                                    LiquidGlassSegmentButton(
                                        onClick = { sidebarVisible = true },
                                        darkTheme = darkTheme,
                                        horizontalPadding = 7.dp
                                    ) {
                                        AppleIcon(
                                            drawableRes = SfSymbols.SidebarLeft,
                                            contentDescription = if (s.isEn) "Show Sidebar" else "显示侧边栏",
                                            tint = primaryText,
                                            modifier = Modifier.size(24.5.dp)
                                        )
                                    }
                                }
                            }
                            // Clean single-line macOS 27 title (Document Browser section or Settings Page!)
                            AppleText(
                                text = if (showSettingsPage) s.previewSettings else sectionTitle,
                                color = if (darkTheme) PreviewColors.TextPrimaryDark else Color(0xFF1D1D1F),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.weight(1f))
                        } else if (showSettingsPage) {
                            LiquidGlassCircleButton(
                                onClick = { showSettingsPage = false },
                                darkTheme = darkTheme,
                                size = 38.dp
                            ) {
                                AppleIcon(
                                    drawableRes = SfSymbols.ChevronBack,
                                    contentDescription = if (s.isEn) "Back" else "返回",
                                    tint = primaryText,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            AppleText(
                                text = s.previewSettings,
                                color = primaryText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.weight(1f))
                        } else if (!portraitSearchExpanded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_preview_brand),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                                AppleText(
                                    text = s.appName,
                                    color = primaryText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.25).sp
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }

                        // Portrait search pill (hidden on Settings page)
                        if (!isLandscapeSplit && !showSettingsPage) {
                            if (portraitSearchExpanded || state.searchQuery.isNotEmpty()) {
                                val searchFont = rememberAppleFontFamily(FontWeight.Normal)
                                LiquidGlassPill(
                                    modifier = Modifier.weight(1f),
                                    darkTheme = darkTheme,
                                    height = 38.dp,
                                    horizontalPadding = 12.dp
                                ) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Search,
                                        contentDescription = s.search,
                                        tint = secondaryText,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (state.searchQuery.isEmpty()) {
                                            AppleText(s.search, color = secondaryText, fontSize = 13.5.sp)
                                        }
                                        BasicTextField(
                                            value = state.searchQuery,
                                            onValueChange = onSearchChange,
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = primaryText,
                                                fontSize = 13.5.sp,
                                                fontFamily = searchFont
                                            ),
                                            cursorBrush = SolidColor(PreviewColors.AppleBlue),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    AppleIcon(
                                        drawableRes = SfSymbols.Close,
                                        contentDescription = "清除",
                                        tint = secondaryText,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable {
                                                onSearchChange("")
                                                portraitSearchExpanded = false
                                            }
                                    )
                                }
                            } else {
                                LiquidGlassCircleButton(
                                    onClick = { portraitSearchExpanded = true },
                                    darkTheme = darkTheme,
                                    size = 38.dp
                                ) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Search,
                                        contentDescription = s.search,
                                        tint = primaryText,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }

                        // Sleek Liquid Glass Document Browser controls (hidden when viewing Settings Page)
                        if (!showSettingsPage && (isLandscapeSplit || !portraitSearchExpanded)) {
                            val thumbOffset by animateDpAsState(
                                targetValue = if (state.isGridView) 0.dp else 39.dp,
                                animationSpec = PreviewMotion.appleSpring(),
                                label = "viewModeThumb"
                            )
                            LiquidGlassPill(
                                darkTheme = darkTheme,
                                height = 38.dp,
                                horizontalPadding = 3.dp
                            ) {
                                Box(modifier = Modifier.width(78.dp).height(32.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = thumbOffset)
                                            .size(width = 39.dp, height = 32.dp)
                                            .clip(CircleShape)
                                            .background(if (darkTheme) Color(0x36FFFFFF) else Color(0x16000000))
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { onToggleGrid(true) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AppleIcon(
                                                SfSymbols.GridSquares,
                                                contentDescription = "图标视图",
                                                tint = if (state.isGridView) primaryText else secondaryText.copy(alpha = 0.72f),
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { onToggleGrid(false) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AppleIcon(
                                                SfSymbols.ListBullet,
                                                contentDescription = "列表视图",
                                                tint = if (!state.isGridView) primaryText else secondaryText.copy(alpha = 0.72f),
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Landscape Sort Liquid Glass circle button (1:1 38dp + 26dp SF Symbol matching Detail page!)
                            if (isLandscapeSplit) {
                                Box {
                                    LiquidGlassCircleButton(
                                        onClick = { showSortMenu = true },
                                        darkTheme = darkTheme,
                                        size = 38.dp
                                    ) {
                                        AppleIcon(
                                            SfSymbols.SortArrows,
                                            contentDescription = if (s.isEn) "Sort" else "排序",
                                            tint = primaryText,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    PreviewDropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                        darkTheme = darkTheme,
                                        alignment = Alignment.TopCenter,
                                        yOffsetDp = 44.dp
                                    ) {
                                        AppleMenuItem(
                                            text = s.sortRecent,
                                            checked = state.sort == LibrarySort.RECENT,
                                            reserveCheckSlot = true,
                                            darkTheme = darkTheme,
                                            onClick = { onSelectSort(LibrarySort.RECENT); showSortMenu = false }
                                        )
                                        AppleMenuItem(
                                            text = s.sortName,
                                            checked = state.sort == LibrarySort.TITLE,
                                            reserveCheckSlot = true,
                                            darkTheme = darkTheme,
                                            onClick = { onSelectSort(LibrarySort.TITLE); showSortMenu = false }
                                        )
                                        AppleMenuItem(
                                            text = s.sortSize,
                                            checked = state.sort == LibrarySort.SIZE,
                                            reserveCheckSlot = true,
                                            darkTheme = darkTheme,
                                            onClick = { onSelectSort(LibrarySort.SIZE); showSortMenu = false }
                                        )
                                        if (settings.enableCustomSort) {
                                            AppleMenuItem(
                                                text = if (s.isEn) "Custom Order" else "自定义排序",
                                                checked = state.sort == LibrarySort.CUSTOM,
                                                reserveCheckSlot = true,
                                                darkTheme = darkTheme,
                                                onClick = { onSelectSort(LibrarySort.CUSTOM); showSortMenu = false }
                                            )
                                        }
                                    }
                                }
                            }

                            // '+' Add / Open document Liquid Glass circle button
                            Box {
                                LiquidGlassCircleButton(
                                    onClick = { showAddMenu = true },
                                    darkTheme = darkTheme,
                                    size = 38.dp
                                ) {
                                    if (state.isImporting) {
                                        AppleSpinner(modifier = Modifier.size(18.dp), color = PreviewColors.AppleBlue)
                                    } else {
                                        AppleIcon(
                                            SfSymbols.Plus,
                                            contentDescription = s.openItem,
                                            tint = primaryText,
                                            modifier = Modifier.size(27.dp)
                                        )
                                    }
                                }
                                PreviewDropdownMenu(
                                    expanded = showAddMenu,
                                    onDismissRequest = { showAddMenu = false },
                                    darkTheme = darkTheme,
                                    alignment = Alignment.TopEnd,
                                    yOffsetDp = 44.dp
                                ) {
                                    AppleMenuItem(
                                        leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(19.dp)) },
                                        text = s.openPdfDoc,
                                        darkTheme = darkTheme,
                                        onClick = { showAddMenu = false; onImportPdfClick() }
                                    )
                                    if (state.section == LibrarySection.RECENTS && activeVirtualFolder == null) {
                                        AppleMenuItem(
                                            leadingIcon = { AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(19.dp)) },
                                            text = if (s.isEn) "New Folder" else "新建文件夹",
                                            darkTheme = darkTheme,
                                            onClick = {
                                                showAddMenu = false
                                                createFolderInitialBookId = null
                                                showCreateFolderDialog = true
                                            }
                                        )
                                    }
                                    AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                                    AppleMenuItem(
                                        text = s.sortRecent,
                                        checked = state.sort == LibrarySort.RECENT,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.RECENT); showAddMenu = false }
                                    )
                                    AppleMenuItem(
                                        text = s.sortName,
                                        checked = state.sort == LibrarySort.TITLE,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.TITLE); showAddMenu = false }
                                    )
                                    AppleMenuItem(
                                        text = s.sortSize,
                                        checked = state.sort == LibrarySort.SIZE,
                                        reserveCheckSlot = true,
                                        darkTheme = darkTheme,
                                        onClick = { onSelectSort(LibrarySort.SIZE); showAddMenu = false }
                                    )
                                    if (settings.enableCustomSort) {
                                        AppleMenuItem(
                                            text = if (s.isEn) "Custom Order" else "自定义排序",
                                            checked = state.sort == LibrarySort.CUSTOM,
                                            reserveCheckSlot = true,
                                            darkTheme = darkTheme,
                                            onClick = { onSelectSort(LibrarySort.CUSTOM); showAddMenu = false }
                                        )
                                    }
                                    if (!isLandscapeSplit && settings.settingsEntryLocation == SettingsEntryLocation.SIDEBAR) {
                                        AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                                        AppleMenuItem(
                                            leadingIcon = {
                                                AppleIcon(
                                                    drawableRes = SfSymbols.Gear,
                                                    contentDescription = null,
                                                    tint = primaryText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            text = if (s.isEn) "Settings" else "设置",
                                            darkTheme = darkTheme,
                                            onClick = { showAddMenu = false; showSettingsPage = true }
                                        )
                                    }
                                }
                            }

                            // Header Settings Liquid Glass circle button (when Settings Entry Location == HEADER, default)
                            if (settings.settingsEntryLocation == SettingsEntryLocation.HEADER) {
                                LiquidGlassCircleButton(
                                    onClick = { showSettingsPage = true },
                                    darkTheme = darkTheme,
                                    size = 38.dp
                                ) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Gear,
                                        contentDescription = if (s.isEn) "Settings" else "设置",
                                        tint = primaryText,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }

                            // Landscape rightmost Search pill (248dp x 38dp — pixel-locked 1:1 with Detail page Search pill!)
                            if (isLandscapeSplit) {
                                val searchFont = rememberAppleFontFamily(FontWeight.Normal)
                                LiquidGlassPill(
                                    modifier = Modifier.width(248.dp),
                                    darkTheme = darkTheme,
                                    height = 38.dp,
                                    horizontalPadding = 12.dp
                                ) {
                                    AppleIcon(
                                        drawableRes = SfSymbols.Search,
                                        contentDescription = s.search,
                                        tint = if (darkTheme) secondaryText else Color(0xFF7D7D82),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (state.searchQuery.isEmpty()) {
                                            AppleText(s.search, color = secondaryText, fontSize = 13.sp)
                                        }
                                        BasicTextField(
                                            value = state.searchQuery,
                                            onValueChange = onSearchChange,
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = primaryText,
                                                fontSize = 13.sp,
                                                fontFamily = searchFont
                                            ),
                                            cursorBrush = SolidColor(PreviewColors.AppleBlue),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (state.searchQuery.isNotEmpty()) {
                                        AppleIcon(
                                            drawableRes = SfSymbols.Close,
                                            contentDescription = "清除",
                                            tint = secondaryText,
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { onSearchChange("") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (isLandscapeSplit) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.75.dp)
                                .background(dividerColor)
                        )
                    }
                }
            }

            // Authentic iOS 26 / iPadOS 26 Floating Liquid Glass Bottom Tab Bar (hidden on Settings page)
            if (!isLandscapeSplit && !showSettingsPage) {
                val navItems = remember(s.isEn) {
                    listOf(
                        Triple(LibrarySection.RECENTS, s.recents, SfSymbols.TabClock),
                        Triple(LibrarySection.ON_DEVICE, s.onDevice, SfSymbols.TabIpad)
                    )
                }
                val selectedIdx = navItems.indexOfFirst { it.first == state.section }.coerceAtLeast(0)
                val tabHaptic = LocalHapticFeedback.current
                // Refined Apple 26 monochrome charcoal/white active state — zero harsh neon blue!
                val activeTint = if (darkTheme) Color(0xFFFFFFFF) else Color(0xFF1D1D1F)
                val inactiveTint = if (darkTheme) Color(0xFF9A9AA0) else Color(0xFF6E6E73)
                val tabWidth = 104.dp
                val pillInnerPadding = 4.dp
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIdx,
                    animationSpec = PreviewMotion.appleSpring(),
                    label = "portraitTabIndicatorOffset"
                )
                val lensFillBrush = if (darkTheme) {
                    Brush.verticalGradient(listOf(Color(0x34FFFFFF), Color(0x1EFFFFFF)))
                } else {
                    Brush.verticalGradient(listOf(Color(0x0E000000), Color(0x18000000)))
                }
                val lensRimBrush = if (darkTheme) {
                    Brush.verticalGradient(listOf(Color(0x52FFFFFF), Color(0x16FFFFFF)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xF5FFFFFF), Color(0x14000000)))
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp)
                ) {
                    LiquidGlassPill(
                        darkTheme = darkTheme,
                        height = 62.dp,
                        horizontalPadding = pillInnerPadding
                    ) {
                        Box(
                            modifier = Modifier
                                .width(tabWidth * navItems.size)
                                .height(54.dp)
                        ) {
                            // Nested iOS 26 Liquid Glass lens capsule with top specular rim
                            Box(
                                modifier = Modifier
                                    .offset(x = indicatorOffset)
                                    .width(tabWidth)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(lensFillBrush)
                                    .border(
                                        width = 0.75.dp,
                                        brush = lensRimBrush,
                                        shape = CircleShape
                                    )
                            )
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                navItems.forEach { (sec, title, iconRes) ->
                                    val selected = state.section == sec
                                    val itemTint by animateColorAsState(
                                        targetValue = if (selected) activeTint else inactiveTint,
                                        animationSpec = tween(durationMillis = 120),
                                        label = "portraitTabTint"
                                    )
                                    Column(
                                        modifier = Modifier
                                            .width(tabWidth)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                tabHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectSection(sec)
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        AppleIcon(
                                            drawableRes = iconRes,
                                            contentDescription = title,
                                            tint = itemTint,
                                            modifier = Modifier.size(23.dp)
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        AppleText(
                                            text = title,
                                            color = itemTint,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            letterSpacing = (-0.1).sp,
                                            maxLines = 1,
                                            lineHeight = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )

        AnimatedVisibility(
            visible = showSettingsPage,
            enter = slideInHorizontally(animationSpec = PreviewMotion.appleOffsetSpring()) { it / 5 } +
                scaleIn(initialScale = 0.96f, animationSpec = PreviewMotion.appleSpring()) +
                fadeIn(animationSpec = PreviewMotion.appleSpring()),
            exit = slideOutHorizontally(animationSpec = PreviewMotion.appleOffsetSpring()) { it / 5 } +
                scaleOut(targetScale = 0.96f, animationSpec = PreviewMotion.appleSpring()) +
                fadeOut(animationSpec = PreviewMotion.appleSpring()),
            modifier = Modifier.fillMaxSize()
        ) {
            PreviewSettingsPage(
                settings = settings,
                darkTheme = darkTheme,
                onSelectThemeOverride = onSelectThemeOverride,
                onSelectLanguage = onSelectLanguage,
                onSelectUiFontSize = onSelectUiFontSize,
                onSelectMode = onSelectHighlightMode,
                onSelectColor = onSelectHighlightColor,
                onSelectToastLevel = onSelectToastLevel,
                onToggleReadingProgressBar = onToggleReadingProgressBar,
                onToggleFullSizeFolderCard = onToggleFullSizeFolderCard,
                onToggleHomeSidebarDefault = onToggleHomeSidebarDefault,
                onSelectStartupHomeTab = onSelectStartupHomeTab,
                onToggleCustomSort = onToggleCustomSort,
                onToggleTapFullScreen = onToggleTapFullScreen,
                onSelectSettingsEntryLocation = onSelectSettingsEntryLocation,
                onBack = { showSettingsPage = false }
            )
        }

        if (showCreateFolderDialog) {
            FolderNameDialog(
                title = if (createFolderInitialBookId != null) {
                    if (s.isEn) "New Folder with Document" else "新建文件夹并移入"
                } else {
                    if (s.isEn) "New Folder" else "新建文件夹"
                },
                confirmLabel = if (s.isEn) "Create" else "创建",
                darkTheme = darkTheme,
                onConfirm = {
                    onCreateVirtualFolder(it, createFolderInitialBookId)
                    createFolderInitialBookId = null
                },
                onDismiss = {
                    createFolderInitialBookId = null
                    showCreateFolderDialog = false
                }
            )
        }
        val toRename = renamingFolder
        if (toRename != null) {
            FolderNameDialog(
                title = if (s.isEn) "Rename Folder" else "重命名文件夹",
                initialName = toRename.name,
                confirmLabel = s.done,
                darkTheme = darkTheme,
                onConfirm = { onRenameVirtualFolder(toRename.id, it) },
                onDismiss = { renamingFolder = null }
            )
        }
        val toDelete = deletingFolder
        if (toDelete != null) {
            val validIds = remember(state.allLibraryBooks) { state.allLibraryBooks.map { it.id }.toSet() }
            DeleteFolderConfirmDialog(
                folderName = toDelete.name,
                itemCount = toDelete.bookIds.count { it in validIds },
                darkTheme = darkTheme,
                onConfirmDelete = {
                    deletingFolder = null
                    onDeleteVirtualFolder(toDelete.id)
                },
                onDismiss = { deletingFolder = null }
            )
        }
        val managingFolder = remember(state.virtualFolders, managingFolderId) {
            state.virtualFolders.firstOrNull { it.id == managingFolderId }
        }
        if (managingFolder != null) {
            ManageFolderBooksDialog(
                folder = managingFolder,
                allFolders = state.virtualFolders,
                allBooks = state.allLibraryBooks,
                darkTheme = darkTheme,
                onApplySelectedBooks = { nextIds ->
                    onSetVirtualFolderBooks(managingFolder.id, nextIds)
                },
                onDismiss = { managingFolderId = null }
            )
        }
    }
}

/**
 * Full-height docked macOS 27 Sidebar occupying the exact 196dp left column
 * — 1:1 color, edge alignment, divider, and header baseline with Detail page PreviewSidebar!
 */
@Composable
private fun DockedAppleBrowserSidebar(
    state: LibraryUiState,
    @Suppress("UNUSED_PARAMETER") settings: PreviewSettings,
    settingsActive: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    @Suppress("UNUSED_PARAMETER") secondaryText: Color,
    onSelectSection: (LibrarySection) -> Unit,
    onImportPdfClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val s = appStrings()
    // Pixel-measured directly from macOS 27 Music sidebar (208pt width, rgb(240,240,239) bg, rgb(222,222,220) selected pill, monochrome grey icons)
    val sidebarBg = if (darkTheme) Color(0xFF1E1E20) else Color(0xFFF0F0EF)
    val footerDivider = if (darkTheme) Color(0x14FFFFFF) else Color(0x12000000)
    val sectionLabelColor = if (darkTheme) Color(0x8AEBEBF5) else Color(0xFF86868B)

    Column(
        modifier = Modifier
            .width(204.dp)
            .fillMaxHeight()
            .background(sidebarBg)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 56.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            AppleText(
                text = s.locations,
                color = sectionLabelColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 2.dp, bottom = 4.dp)
            )
            SidebarNavRow(
                label = s.recents,
                iconRes = SfSymbols.Clock,
                selected = !settingsActive && state.section == LibrarySection.RECENTS,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = { onSelectSection(LibrarySection.RECENTS) }
            )
            SidebarNavRow(
                label = s.onDevice,
                iconRes = SfSymbols.DeviceIpad,
                selected = !settingsActive && state.section == LibrarySection.ON_DEVICE,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = { onSelectSection(LibrarySection.ON_DEVICE) }
            )

            Spacer(Modifier.height(18.dp))
            AppleText(
                text = s.documentsGroup,
                color = sectionLabelColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 2.dp, bottom = 4.dp)
            )
            SidebarNavRow(
                label = s.openDocumentEllipsis,
                iconRes = SfSymbols.Doc,
                selected = false,
                darkTheme = darkTheme,
                primaryText = primaryText,
                onClick = onImportPdfClick
            )
        }

        // Compact bottom Settings anchor matching macOS 27 Music footer (only shown when Settings location == SIDEBAR)
        if (settings.settingsEntryLocation == SettingsEntryLocation.SIDEBAR) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(footerDivider)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                SidebarNavRow(
                    label = s.settingsEllipsis,
                    iconRes = SfSymbols.Gear,
                    selected = settingsActive,
                    darkTheme = darkTheme,
                    primaryText = primaryText,
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun SidebarNavRow(
    label: String,
    iconRes: Int,
    selected: Boolean,
    darkTheme: Boolean,
    @Suppress("UNUSED_PARAMETER") primaryText: Color,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Exact macOS 27 Music specs: 33dp height, 8dp pill radius, #DEDEDC selected grey pill (fade SAME RGB alpha so zero dark-flash on click!)
    val rowShape = RoundedCornerShape(8.dp)
    val selectedFill = if (darkTheme) Color(0xFF343437) else Color(0xFFDEDEDC)
    val targetBg = when {
        selected -> selectedFill
        pressed -> selectedFill.copy(alpha = 0.55f)
        else -> selectedFill.copy(alpha = 0f)
    }
    val rowBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 90),
        label = "sidebarRowBg"
    )
    // Monochrome Apple graphite grey icons (crisp medium-dark unselected, rich charcoal/white selected — zero blue/red)
    val iconColor = when {
        selected && darkTheme -> Color(0xFFF5F5F7)
        selected -> Color(0xFF1D1D1F)
        darkTheme -> Color(0xFFAEAEB2)
        else -> Color(0xFF4A4A4F)
    }
    val labelColor = if (darkTheme) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(33.dp)
            .clip(rowShape)
            .background(rowBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        AppleIcon(
            drawableRes = iconRes,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(28.dp)
        )
        AppleText(
            text = label,
            color = labelColor,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PortraitLargeHeader(
    title: String,
    @Suppress("UNUSED_PARAMETER") count: Int,
    primaryText: Color,
    @Suppress("UNUSED_PARAMETER") secondaryText: Color
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        AppleText(
            text = title,
            color = primaryText,
            fontSize = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
    }
}

/**
 * Authentic Apple paper document thumbnail item:
 * - Multi-layered soft paper drop shadow + crisp 0.5dp paper hairline rim
 * - Zero Android overlay badges or progress bars
 * - Long-press opens Liquid Glass Apple context menu
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PurePaperBookItem(
    book: BookEntity,
    showReadingProgressBar: Boolean,
    useExternalGestureHandler: Boolean = false,
    externalPressed: Boolean = false,
    externalShowMenu: Boolean = false,
    onDismissExternalMenu: () -> Unit = {},
    dragModifier: Modifier = Modifier,
    showFolderActions: Boolean = false,
    virtualFolders: List<VirtualFolder> = emptyList(),
    activeVirtualFolder: VirtualFolder? = null,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onToggleInFolder: (String) -> Unit = {},
    onCreateFolderWithBook: (() -> Unit)? = null,
    onRemoveFromActiveFolder: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val menuExpanded = showContextMenu || externalShowMenu
    val dismissMenu = {
        showContextMenu = false
        onDismissExternalMenu()
    }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val internalPressed by interaction.collectIsPressedAsState()
    val pressed = if (useExternalGestureHandler) externalPressed else internalPressed
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.962f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "pureBookScale"
    )
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    val shadowPaint = remember(darkTheme) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
        }
    }

    val gestureModifier = if (useExternalGestureHandler) {
        dragModifier
    } else {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showContextMenu = true
            }
        )
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .then(gestureModifier),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .drawBehind {
                        // Crisp, delicate macOS 27 Finder paper contact shadow (matches mac27_finder_ref.png!)
                        val radiusPx = if (pressed) 4.dp.toPx() else 8.dp.toPx()
                        val dyPx = if (pressed) 1.dp.toPx() else 2.5.dp.toPx()
                        val shadowColor = if (darkTheme) 0x55000000 else 0x1A000000
                        shadowPaint.setShadowLayer(radiusPx, 0f, dyPx, shadowColor)
                        val r = 4.5.dp.toPx()
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, shadowPaint)
                        }
                    }
                    .clip(RoundedCornerShape(4.5.dp))
                    .background(Color.White)
                    .border(
                        width = 0.5.dp,
                        color = if (darkTheme) Color(0x28FFFFFF) else Color(0x1C000000),
                        shape = RoundedCornerShape(4.5.dp)
                    )
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = book.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppleIcon(SfSymbols.Doc, null, tint = Color(0xFFD0D0D5), modifier = Modifier.size(40.dp))
                    }
                }
                // Optional delicate bottom reading-progress hairline (default OFF, toggled in Settings)
                if (showReadingProgressBar && book.pageCount > 1 && book.lastPageIndex > 0) {
                    val progress = ((book.lastPageIndex + 1).toFloat() / book.pageCount.toFloat()).coerceIn(0.03f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color(0x14000000))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .background(PreviewColors.AppleBlue.copy(alpha = 0.85f))
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            AppleText(
                text = book.title,
                color = primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.5.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
            )
            Spacer(Modifier.height(2.dp))
            val s = appStrings()
            val dateLabel = remember(book.lastOpenedAt, s.isEn) { formatRelativeDate(book.lastOpenedAt, s.today, s.yesterday, s.isEn) }
            AppleText(
                text = buildString {
                    if (dateLabel.isNotEmpty()) append("$dateLabel · ")
                    if (book.pageCount > 0) {
                        if (book.lastPageIndex > 0) {
                            append(if (s.isEn) "p.${book.lastPageIndex + 1}/${book.pageCount} · " else "第 ${book.lastPageIndex + 1}/${book.pageCount} 页 · ")
                        } else {
                            append("${s.pagesLabel(book.pageCount)} · ")
                        }
                    }
                    append(formatBytes(book.fileSizeBytes))
                },
                color = secondaryText,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val ctxS = appStrings()
        PreviewDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = dismissMenu,
            darkTheme = darkTheme,
            alignment = Alignment.TopCenter,
            yOffsetDp = 42.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = ctxS.openItem,
                darkTheme = darkTheme,
                onClick = { dismissMenu(); onClick() }
            )
            if (showFolderActions && onRemoveFromActiveFolder != null && activeVirtualFolder != null) {
                AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                AppleMenuItem(
                    leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                    text = if (ctxS.isEn) "Remove from \"${activeVirtualFolder.name}\"" else "移出「${activeVirtualFolder.name}」",
                    darkTheme = darkTheme,
                    onClick = { dismissMenu(); onRemoveFromActiveFolder() }
                )
            } else if (showFolderActions && (virtualFolders.isNotEmpty() || onCreateFolderWithBook != null)) {
                AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                virtualFolders.forEach { vf ->
                    val inFolder = book.id in vf.bookIds
                    AppleMenuItem(
                        leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                        text = if (inFolder) {
                            if (ctxS.isEn) "Remove from \"${vf.name}\"" else "移出「${vf.name}」"
                        } else {
                            if (ctxS.isEn) "Move to \"${vf.name}\"" else "移入「${vf.name}」"
                        },
                        darkTheme = darkTheme,
                        onClick = { dismissMenu(); onToggleInFolder(vf.id) }
                    )
                }
                if (onCreateFolderWithBook != null) {
                    AppleMenuItem(
                        leadingIcon = { AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                        text = if (ctxS.isEn) "New Folder with Document" else "新建文件夹并移入",
                        darkTheme = darkTheme,
                        onClick = { dismissMenu(); onCreateFolderWithBook() }
                    )
                }
            }
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                text = ctxS.removeFromRecents,
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { dismissMenu(); onDelete() }
            )
        }
    }
}

@Composable
private fun FinderListColumnHeader(
    darkTheme: Boolean,
    secondaryText: Color
) {
    val s = appStrings()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText(
                text = s.colName,
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            AppleText(
                text = s.colKind,
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(104.dp)
            )
            AppleText(
                text = s.colPages,
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(104.dp)
            )
            AppleText(
                text = s.colSize,
                color = secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(88.dp)
            )
        }
        AppleHairlineDivider(darkTheme)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FinderAppleListRow(
    book: BookEntity,
    useExternalGestureHandler: Boolean = false,
    externalPressed: Boolean = false,
    externalShowMenu: Boolean = false,
    onDismissExternalMenu: () -> Unit = {},
    dragModifier: Modifier = Modifier,
    showFolderActions: Boolean = false,
    virtualFolders: List<VirtualFolder> = emptyList(),
    activeVirtualFolder: VirtualFolder? = null,
    isLandscape: Boolean,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onToggleInFolder: (String) -> Unit = {},
    onCreateFolderWithBook: (() -> Unit)? = null,
    onRemoveFromActiveFolder: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val menuExpanded = showContextMenu || externalShowMenu
    val dismissMenu = {
        showContextMenu = false
        onDismissExternalMenu()
    }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val internalPressed by interaction.collectIsPressedAsState()
    val pressed = if (useExternalGestureHandler) externalPressed else internalPressed
    val coverBitmap = remember(book.coverPath) {
        book.coverPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }
    val rowBg = if (pressed) {
        if (darkTheme) Color(0x28FFFFFF) else Color(0x14000000)
    } else {
        Color.Transparent
    }
    val gestureModifier = if (useExternalGestureHandler) {
        dragModifier
    } else {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showContextMenu = true
            }
        )
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(rowBg)
                .then(gestureModifier)
                .padding(
                    horizontal = if (isLandscape) 12.dp else 8.dp,
                    vertical = if (isLandscape) 8.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(
                        width = if (isLandscape) 24.dp else 32.dp,
                        height = if (isLandscape) 31.dp else 42.dp
                    )
                    .clip(RoundedCornerShape(3.5.dp))
                    .background(Color.White)
                    .border(
                        width = 0.5.dp,
                        color = if (darkTheme) Color(0x30FFFFFF) else Color(0x22000000),
                        shape = RoundedCornerShape(3.5.dp)
                    )
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(if (isLandscape) 11.dp else 12.dp))

            val s = appStrings()
            if (isLandscape) {
                AppleText(
                    text = book.title,
                    color = primaryText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                AppleText(
                    text = s.pdfKind,
                    color = secondaryText,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    modifier = Modifier.width(104.dp)
                )
                val pagesText = if (book.pageCount > 0 && book.lastPageIndex > 0) {
                    if (s.isEn) "p.${book.lastPageIndex + 1}/${book.pageCount}" else "第 ${book.lastPageIndex + 1}/${book.pageCount} 页"
                } else {
                    s.pagesLabel(book.pageCount.coerceAtLeast(1))
                }
                AppleText(
                    text = pagesText,
                    color = secondaryText,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.End,
                    fontFeatureSettings = "tnum",
                    maxLines = 1,
                    modifier = Modifier.width(104.dp)
                )
                AppleText(
                    text = formatBytes(book.fileSizeBytes),
                    color = secondaryText,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.End,
                    fontFeatureSettings = "tnum",
                    maxLines = 1,
                    modifier = Modifier.width(88.dp)
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    AppleText(
                        text = book.title,
                        color = primaryText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    AppleText(
                        text = "${s.pdfKind} · ${s.pagesLabel(book.pageCount.coerceAtLeast(1))} · ${formatBytes(book.fileSizeBytes)}",
                        color = secondaryText,
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                        maxLines = 1
                    )
                }
            }
        }

        val listS = appStrings()
        PreviewDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = dismissMenu,
            darkTheme = darkTheme,
            alignment = Alignment.TopEnd,
            yOffsetDp = 40.dp
        ) {
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Doc, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                text = listS.openItem,
                darkTheme = darkTheme,
                onClick = { dismissMenu(); onClick() }
            )
            if (showFolderActions && onRemoveFromActiveFolder != null && activeVirtualFolder != null) {
                AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                AppleMenuItem(
                    leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                    text = if (listS.isEn) "Remove from \"${activeVirtualFolder.name}\"" else "移出「${activeVirtualFolder.name}」",
                    darkTheme = darkTheme,
                    onClick = { dismissMenu(); onRemoveFromActiveFolder() }
                )
            } else if (showFolderActions && (virtualFolders.isNotEmpty() || onCreateFolderWithBook != null)) {
                AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
                virtualFolders.forEach { vf ->
                    val inFolder = book.id in vf.bookIds
                    AppleMenuItem(
                        leadingIcon = { AppleIcon(SfSymbols.Folder, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                        text = if (inFolder) {
                            if (listS.isEn) "Remove from \"${vf.name}\"" else "移出「${vf.name}」"
                        } else {
                            if (listS.isEn) "Move to \"${vf.name}\"" else "移入「${vf.name}」"
                        },
                        darkTheme = darkTheme,
                        onClick = { dismissMenu(); onToggleInFolder(vf.id) }
                    )
                }
                if (onCreateFolderWithBook != null) {
                    AppleMenuItem(
                        leadingIcon = { AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(17.dp)) },
                        text = if (listS.isEn) "New Folder with Document" else "新建文件夹并移入",
                        darkTheme = darkTheme,
                        onClick = { dismissMenu(); onCreateFolderWithBook() }
                    )
                }
            }
            AppleHairlineDivider(darkTheme, modifier = Modifier.padding(vertical = 3.dp))
            AppleMenuItem(
                leadingIcon = { AppleIcon(SfSymbols.Trash, null, tint = Color(0xFFE53935), modifier = Modifier.size(17.dp)) },
                text = listS.removeFromRecents,
                textColor = Color(0xFFE53935),
                darkTheme = darkTheme,
                onClick = { dismissMenu(); onDelete() }
            )
        }
    }
}

@Composable
private fun EmptyLibraryView(
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onImportPdfClick: () -> Unit,
    onCreateFolderClick: () -> Unit = {}
) {
    val s = appStrings()
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppleIcon(
            drawableRes = SfSymbols.Doc,
            contentDescription = null,
            tint = secondaryText.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        AppleText(s.noDocuments, color = primaryText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        AppleText(s.noDocumentsHint, color = secondaryText, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onImportPdfClick),
                darkTheme = darkTheme,
                height = 40.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.Plus, null, tint = PreviewColors.AppleBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                AppleText(s.openPdf, color = PreviewColors.AppleBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            LiquidGlassPill(
                modifier = Modifier.clickable(onClick = onCreateFolderClick),
                darkTheme = darkTheme,
                height = 40.dp,
                horizontalPadding = 18.dp
            ) {
                AppleIcon(SfSymbols.FolderPlus, null, tint = primaryText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                AppleText(
                    text = if (s.isEn) "New Folder" else "新建文件夹",
                    color = primaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun formatRelativeDate(epochMs: Long, today: String, yesterday: String, isEn: Boolean): String {
    if (epochMs <= 0L) return ""
    val diffMs = System.currentTimeMillis() - epochMs
    val dayMs = 24L * 3600L * 1000L
    return when {
        diffMs < dayMs -> today
        diffMs < 2 * dayMs -> yesterday
        else -> SimpleDateFormat(if (isEn) "MMM d" else "M月d日", if (isEn) Locale.US else Locale.CHINA).format(Date(epochMs))
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "${bytes / 1024} KB"
    bytes > 0 -> "$bytes B"
    else -> "PDF"
}
