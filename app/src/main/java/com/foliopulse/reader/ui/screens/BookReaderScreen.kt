package com.foliopulse.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foliopulse.reader.data.db.BookmarkEntity
import com.foliopulse.reader.data.ebook.BookPage
import com.foliopulse.reader.data.ebook.BookPaginator
import com.foliopulse.reader.data.ebook.MeasuredLineBlock
import com.foliopulse.reader.data.ebook.TextBlockMeasurer
import com.foliopulse.reader.data.model.BookChapter
import com.foliopulse.reader.data.model.BookFormat
import com.foliopulse.reader.data.model.ParsedBook
import com.foliopulse.reader.data.model.ReadingMode
import com.foliopulse.reader.ui.MainViewModel
import com.foliopulse.reader.ui.components.ReaderTypographySheet
import com.foliopulse.reader.ui.components.toComposeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    bookId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val book by viewModel.observeBook(bookId).collectAsState(initial = null)
    val bookmarks by viewModel.observeBookmarks(bookId).collectAsState(initial = emptyList())
    val settings by viewModel.readerSettings.collectAsState()
    val scope = rememberCoroutineScope()

    var parsedBook by remember { mutableStateOf<ParsedBook?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var showControls by remember { mutableStateOf(true) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }

    val bgColor = Color(settings.theme.backgroundHex)
    val surfaceColor = Color(settings.theme.surfaceHex)
    val textColor = Color(settings.theme.textHex)
    val secondaryColor = Color(settings.theme.secondaryTextHex)

    LaunchedEffect(book?.id, book?.filePath) {
        val currentBook = book ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        if (BookFormat.fromString(currentBook.format) == BookFormat.PDF) {
            isLoading = false
        } else {
            viewModel.loadParsedBook(currentBook)
                .onSuccess { parsedBook = it }
                .onFailure { err -> loadError = err.message ?: "Failed to open book" }
            isLoading = false
        }
    }

    val isPdf = book?.let { BookFormat.fromString(it.format) == BookFormat.PDF } == true

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        val fontFamily = settings.font.toComposeFontFamily()
        val statusBarTopPx = WindowInsets.statusBars.getTop(density)
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

        val bodyStyle = remember(settings.fontSizeSp, settings.lineHeightMultiplier, fontFamily) {
            TextStyle(
                fontSize = settings.fontSizeSp.sp,
                lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                fontFamily = fontFamily
            )
        }
        val headerStyle = remember(settings.fontSizeSp, fontFamily) {
            TextStyle(
                fontSize = (settings.fontSizeSp + 5f).sp,
                lineHeight = ((settings.fontSizeSp + 5f) * 1.25f).sp,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold
            )
        }

        // Measure exact viewport capacity with Compose TextMeasurer so every page fills down to the footer
        val pages: List<BookPage> = remember(
            parsedBook,
            constraints.maxWidth,
            constraints.maxHeight,
            statusBarTopPx,
            navBarBottomPx,
            bodyStyle,
            headerStyle,
            settings.horizontalMarginDp
        ) {
            val chapters = parsedBook?.chapters.orEmpty()
            if (chapters.isEmpty() || isPdf) {
                emptyList()
            } else {
                val horizMarginPx = with(density) { (settings.horizontalMarginDp * 2).dp.roundToPx() }
                val quoteIndentPx = with(density) { 12.dp.roundToPx() }
                val bodyWidthPx = (constraints.maxWidth - horizMarginPx).coerceAtLeast(120)
                val quoteWidthPx = (bodyWidthPx - quoteIndentPx).coerceAtLeast(100)

                // Exact chrome inside PagedBookCanvas: top 14dp + bottom 10dp + spacer 6dp + footer 20dp
                val chromePx = with(density) { (14.dp + 10.dp + 6.dp + 20.dp).toPx() }
                val bodyHeightPx = (constraints.maxHeight.toFloat() - statusBarTopPx - navBarBottomPx - chromePx - 2f)
                    .coerceAtLeast(140f)
                val paragraphSpacingPx = with(density) { 12.dp.toPx() }
                val headerExtraPx = with(density) { (12.dp + 1.dp).toPx() }

                val composeMeasurer = TextBlockMeasurer { text, isQuote, isHeader ->
                    val width = if (isQuote && !isHeader) quoteWidthPx else bodyWidthPx
                    val style = if (isHeader) headerStyle else bodyStyle
                    val layout = textMeasurer.measure(
                        text = text,
                        style = style,
                        constraints = Constraints(maxWidth = width)
                    )
                    val count = layout.lineCount.coerceAtLeast(1)
                    MeasuredLineBlock(
                        lineCount = count,
                        totalHeightPx = layout.size.height.toFloat(),
                        lineBottomsPx = FloatArray(count) { i -> layout.getLineBottom(i) },
                        lineStarts = IntArray(count) { i -> layout.getLineStart(i) },
                        lineEnds = IntArray(count) { i -> layout.getLineEnd(i, visibleEnd = true) }
                    )
                }

                BookPaginator.paginateBookMeasured(
                    chapters = chapters,
                    pageHeightPx = bodyHeightPx,
                    paragraphSpacingPx = paragraphSpacingPx,
                    headerExtraPx = headerExtraPx,
                    measurer = composeMeasurer
                )
            }
        }

        val chapters = parsedBook?.chapters.orEmpty()
        val isPagedText = !isPdf && settings.readingMode == ReadingMode.PAGED
        val totalPages = when {
            isPdf -> (book?.totalChapters ?: 1).coerceAtLeast(1)
            isPagedText -> pages.size.coerceAtLeast(1)
            else -> chapters.size.coerceAtLeast(1)
        }

        val initialPage = remember(book?.id, isPdf, isPagedText, pages.size, chapters.size) {
            val savedChapter = (book?.currentChapter ?: 0).coerceAtLeast(0)
            val savedOffset = (book?.currentScrollOffset ?: 0).coerceAtLeast(0)
            when {
                isPdf -> savedChapter.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                isPagedText && pages.isNotEmpty() -> {
                    val exact = pages.indexOfFirst {
                        it.chapterIndex == savedChapter && it.pageInChapter == savedOffset
                    }
                    if (exact >= 0) {
                        exact
                    } else {
                        val firstInChapter = pages.indexOfFirst { it.chapterIndex == savedChapter }
                        if (firstInChapter >= 0) firstInChapter else 0
                    }
                }
                else -> savedChapter.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            }
        }

        val pagerState = rememberPagerState(
            initialPage = initialPage,
            pageCount = { totalPages }
        )

        // Restore position once pages finish loading/re-paginating
        var restoredForBookId by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(book?.id, pages.size, isPdf, isPagedText) {
            val currentBook = book ?: return@LaunchedEffect
            if (isLoading) return@LaunchedEffect
            if (!isPdf && chapters.isEmpty()) return@LaunchedEffect
            if (restoredForBookId != currentBook.id) {
                pagerState.scrollToPage(initialPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
                restoredForBookId = currentBook.id
            }
        }

        // Auto-hide controls smoothly as soon as the user swipes to turn a page
        LaunchedEffect(pagerState.isScrollInProgress) {
            if (pagerState.isScrollInProgress && showControls) {
                showControls = false
            }
        }

        // Persist progress whenever the user swipes or jumps to another page
        LaunchedEffect(pagerState.currentPage, totalPages, isPdf, isPagedText, restoredForBookId) {
            val currentBook = book ?: return@LaunchedEffect
            if (restoredForBookId != currentBook.id) return@LaunchedEffect

            when {
                isPdf -> {
                    viewModel.updateBookProgress(
                        bookId = currentBook.id,
                        chapterIndex = pagerState.currentPage,
                        scrollOffset = 0,
                        totalChapters = totalPages
                    )
                }
                isPagedText -> {
                    val currentPageObj = pages.getOrNull(pagerState.currentPage)
                    if (currentPageObj != null) {
                        val totalChaptersCount = chapters.size.coerceAtLeast(1)
                        val percent = (((pagerState.currentPage + 1f) / totalPages.toFloat()) * 100f)
                            .roundToInt()
                            .coerceIn(0, 100)
                        viewModel.updateBookProgress(
                            bookId = currentBook.id,
                            chapterIndex = currentPageObj.chapterIndex,
                            scrollOffset = currentPageObj.pageInChapter,
                            totalChapters = totalChaptersCount,
                            progressPercentOverride = percent
                        )
                    }
                }
                else -> {
                    viewModel.updateBookProgress(
                        bookId = currentBook.id,
                        chapterIndex = pagerState.currentPage,
                        scrollOffset = 0,
                        totalChapters = chapters.size.coerceAtLeast(1)
                    )
                }
            }
        }

        val currentChapterIndex = when {
            isPdf -> pagerState.currentPage
            isPagedText -> pages.getOrNull(pagerState.currentPage)?.chapterIndex ?: 0
            else -> pagerState.currentPage
        }

        val currentSubtitle = when {
            isPdf -> "Page ${pagerState.currentPage + 1} of $totalPages"
            isPagedText -> pages.getOrNull(pagerState.currentPage)?.chapterTitle ?: "Page ${pagerState.currentPage + 1}"
            else -> chapters.getOrNull(pagerState.currentPage)?.title ?: "Chapter ${pagerState.currentPage + 1}"
        }

        fun goToPage(target: Int) {
            val clamped = target.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            scope.launch { pagerState.animateScrollToPage(clamped) }
        }

        fun jumpToChapter(chapterIdx: Int) {
            val targetPage = when {
                isPdf -> chapterIdx
                isPagedText -> pages.indexOfFirst { it.chapterIndex == chapterIdx }.takeIf { it >= 0 } ?: 0
                else -> chapterIdx
            }
            scope.launch {
                pagerState.scrollToPage(targetPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
            }
        }

        when {
            book == null || isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            loadError != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Unable to open book", style = MaterialTheme.typography.titleMedium, color = textColor)
                    Text(loadError!!, style = MaterialTheme.typography.bodyMedium, color = secondaryColor)
                }
            }
            isPdf -> {
                var isPdfZoomed by remember { mutableStateOf(false) }
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isPdfZoomed,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    PdfSinglePageCanvas(
                        filePath = book!!.filePath,
                        pageIndex = pageIdx,
                        isCurrentPage = pagerState.currentPage == pageIdx,
                        onZoomChanged = { zoomed ->
                            if (pagerState.currentPage == pageIdx) {
                                isPdfZoomed = zoomed
                            }
                        },
                        onTapZone = { zone ->
                            when (zone) {
                                TapZone.LEFT -> if (pagerState.currentPage > 0) goToPage(pagerState.currentPage - 1)
                                TapZone.RIGHT -> if (pagerState.currentPage < totalPages - 1) goToPage(pagerState.currentPage + 1)
                                TapZone.CENTER -> showControls = !showControls
                            }
                        }
                    )
                }
            }
            isPagedText -> {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    val page = pages.getOrNull(pageIdx)
                    if (page != null) {
                        PagedBookCanvas(
                            page = page,
                            totalPages = totalPages,
                            fontSizeSp = settings.fontSizeSp,
                            lineHeightMultiplier = settings.lineHeightMultiplier,
                            horizontalMarginDp = settings.horizontalMarginDp,
                            fontFamily = fontFamily,
                            textColor = textColor,
                            secondaryColor = secondaryColor,
                            onTapZone = { zone ->
                                when (zone) {
                                    TapZone.LEFT -> if (pagerState.currentPage > 0) goToPage(pagerState.currentPage - 1)
                                    TapZone.RIGHT -> if (pagerState.currentPage < totalPages - 1) goToPage(pagerState.currentPage + 1)
                                    TapZone.CENTER -> showControls = !showControls
                                }
                            }
                        )
                    }
                }
            }
            else -> {
                // Scroll mode: each chapter scrolls vertically AND you can swipe horizontally between chapters!
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { chapterIdx ->
                    val chapter = chapters.getOrNull(chapterIdx)
                    if (chapter != null) {
                        ScrollChapterView(
                            chapter = chapter,
                            fontSizeSp = settings.fontSizeSp,
                            lineHeightMultiplier = settings.lineHeightMultiplier,
                            horizontalMarginDp = settings.horizontalMarginDp,
                            fontFamily = fontFamily,
                            textColor = textColor,
                            secondaryColor = secondaryColor,
                            onTap = { showControls = !showControls }
                        )
                    }
                }
            }
        }

        // Top HUD Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = surfaceColor.copy(alpha = 0.96f),
                    titleContentColor = textColor,
                    navigationIconContentColor = textColor,
                    actionIconContentColor = textColor
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = book?.title.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val currentBook = book ?: return@IconButton
                            val title = if (isPdf) "Page ${pagerState.currentPage + 1}"
                            else currentSubtitle
                            val excerpt = when {
                                isPdf -> "Bookmarked PDF page ${pagerState.currentPage + 1}"
                                isPagedText -> pages.getOrNull(pagerState.currentPage)?.paragraphs?.firstOrNull().orEmpty()
                                else -> chapters.getOrNull(pagerState.currentPage)?.paragraphs?.firstOrNull().orEmpty()
                            }
                            viewModel.addBookmark(currentBook.id, currentChapterIndex, title, excerpt)
                        }
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = "Add Bookmark")
                    }
                    IconButton(onClick = { showTocSheet = true }) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Chapters & Bookmarks")
                    }
                    if (!isPdf) {
                        IconButton(onClick = { showTypographySheet = true }) {
                            Icon(Icons.Default.TextFormat, contentDescription = "Typography")
                        }
                    }
                }
            )
        }

        // Bottom HUD Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = surfaceColor.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (totalPages > 1) {
                        Slider(
                            value = pagerState.currentPage.toFloat(),
                            onValueChange = { target ->
                                val idx = target.roundToInt().coerceIn(0, totalPages - 1)
                                scope.launch { pagerState.scrollToPage(idx) }
                            },
                            valueRange = 0f..(totalPages - 1).toFloat()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { goToPage(pagerState.currentPage - 1) },
                            enabled = pagerState.currentPage > 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.NavigateBefore,
                                contentDescription = "Previous",
                                tint = if (pagerState.currentPage > 0) textColor else secondaryColor.copy(alpha = 0.4f)
                            )
                        }
                        val unitLabel = if (isPdf || isPagedText) "Page" else "Chapter"
                        val pct = (((pagerState.currentPage + 1f) / totalPages.toFloat()) * 100f).roundToInt()
                        Text(
                            text = "$unitLabel ${pagerState.currentPage + 1} / $totalPages ($pct%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor
                        )
                        IconButton(
                            onClick = { goToPage(pagerState.currentPage + 1) },
                            enabled = pagerState.currentPage < totalPages - 1
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.NavigateNext,
                                contentDescription = "Next",
                                tint = if (pagerState.currentPage < totalPages - 1) textColor else secondaryColor.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }

        if (showTypographySheet) {
            ReaderTypographySheet(
                settings = settings,
                onDismiss = { showTypographySheet = false },
                onThemeChange = viewModel::setReaderTheme,
                onFontChange = viewModel::setReaderFont,
                onFontSizeChange = viewModel::setFontSize,
                onLineHeightChange = viewModel::setLineHeight,
                onMarginChange = viewModel::setHorizontalMargin,
                onReadingModeChange = viewModel::setReadingMode
            )
        }

        if (showTocSheet) {
            TocAndBookmarksSheet(
                isPdf = isPdf,
                totalPdfPages = totalPages,
                chapters = chapters,
                currentIndex = currentChapterIndex,
                bookmarks = bookmarks,
                onSelectIndex = { targetIdx ->
                    jumpToChapter(targetIdx)
                    showTocSheet = false
                },
                onDeleteBookmark = viewModel::deleteBookmark,
                onDismiss = { showTocSheet = false }
            )
        }
    }
}

private enum class TapZone { LEFT, CENTER, RIGHT }

@Composable
private fun PagedBookCanvas(
    page: BookPage,
    totalPages: Int,
    fontSizeSp: Float,
    lineHeightMultiplier: Float,
    horizontalMarginDp: Int,
    fontFamily: FontFamily,
    textColor: Color,
    secondaryColor: Color,
    onTapZone: (TapZone) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val zone = when {
                        offset.x < width * 0.25f -> TapZone.LEFT
                        offset.x > width * 0.75f -> TapZone.RIGHT
                        else -> TapZone.CENTER
                    }
                    onTapZone(zone)
                }
            }
            .padding(horizontal = horizontalMarginDp.dp)
            .padding(top = 14.dp, bottom = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (page.showChapterHeader) {
                Text(
                    text = page.chapterTitle,
                    fontSize = (fontSizeSp + 5f).sp,
                    lineHeight = ((fontSizeSp + 5f) * 1.25f).sp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = secondaryColor.copy(alpha = 0.25f)
                )
            }

            for (paragraph in page.paragraphs) {
                val isQuote = paragraph.startsWith("“") && paragraph.endsWith("”")
                Text(
                    text = paragraph,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                    fontFamily = fontFamily,
                    color = if (isQuote) secondaryColor else textColor,
                    modifier = if (isQuote) Modifier.padding(start = 12.dp) else Modifier
                )
            }
        }

        // Subtle e-reader footer (exact 26dp total height matching pagination budget)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = page.chapterTitle,
                style = MaterialTheme.typography.labelSmall,
                color = secondaryColor.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val pct = (((page.pageIndex + 1f) / totalPages.toFloat()) * 100f).roundToInt()
            Text(
                text = "  ${page.pageIndex + 1} / $totalPages • $pct%",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryColor.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun ScrollChapterView(
    chapter: BookChapter,
    fontSizeSp: Float,
    lineHeightMultiplier: Float,
    horizontalMarginDp: Int,
    fontFamily: FontFamily,
    textColor: Color,
    secondaryColor: Color,
    onTap: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() })
            },
        contentPadding = PaddingValues(
            start = horizontalMarginDp.dp,
            end = horizontalMarginDp.dp,
            top = 84.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = chapter.title,
                fontSize = (fontSizeSp + 6f).sp,
                lineHeight = ((fontSizeSp + 6f) * 1.25f).sp,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = secondaryColor.copy(alpha = 0.25f))
        }

        items(chapter.paragraphs) { paragraph ->
            val isQuote = paragraph.startsWith("“") && paragraph.endsWith("”")
            Text(
                text = paragraph,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                fontFamily = fontFamily,
                color = if (isQuote) secondaryColor else textColor,
                modifier = if (isQuote) Modifier.padding(start = 12.dp) else Modifier
            )
        }
    }
}

@Composable
private fun PdfSinglePageCanvas(
    filePath: String,
    pageIndex: Int,
    isCurrentPage: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onTapZone: (TapZone) -> Unit
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }
        onZoomChanged(scale > 1.02f)
    }

    LaunchedEffect(filePath, pageIndex) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        onZoomChanged(false)
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val safeIdx = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                        renderer.openPage(safeIdx).use { page ->
                            val targetWidth = (page.width * 2).coerceAtMost(2200)
                            val targetHeight = (page.height * 2).coerceAtMost(3200)
                            val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
        bitmap?.recycle()
        bitmap = rendered
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.02f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                            onZoomChanged(false)
                        } else {
                            scale = 2.2f
                            onZoomChanged(true)
                        }
                    },
                    onTap = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val zone = when {
                            offset.x < width * 0.25f -> TapZone.LEFT
                            offset.x > width * 0.75f -> TapZone.RIGHT
                            else -> TapZone.CENTER
                        }
                        onTapZone(zone)
                    }
                )
            }
            .then(
                // Only attach pan/zoom transform gestures when zoomed in so HorizontalPager receives smooth swipes at 1x!
                if (scale > 1.02f) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                            scale = newScale
                            if (newScale > 1.02f) {
                                offsetX += pan.x
                                offsetY += pan.y
                                onZoomChanged(true)
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                                onZoomChanged(false)
                            }
                        }
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val currentBmp = bitmap
        if (currentBmp == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "PDF Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 64.dp, bottom = 84.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TocAndBookmarksSheet(
    isPdf: Boolean,
    totalPdfPages: Int,
    chapters: List<BookChapter>,
    currentIndex: Int,
    bookmarks: List<BookmarkEntity>,
    onSelectIndex: (Int) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(if (isPdf) "Pages ($totalPdfPages)" else "Contents (${chapters.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Bookmarks (${bookmarks.size})") }
                )
            }

            if (selectedTab == 0) {
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    if (isPdf) {
                        items((0 until totalPdfPages).toList()) { pageIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectIndex(pageIdx) }
                                    .background(
                                        if (pageIdx == currentIndex) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = "Page ${pageIdx + 1}",
                                    fontWeight = if (pageIdx == currentIndex) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    } else {
                        items(chapters, key = { it.index }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectIndex(ch.index) }
                                    .background(
                                        if (ch.index == currentIndex) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = ch.title,
                                    fontWeight = if (ch.index == currentIndex) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                if (bookmarks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No bookmarks yet. Tap the bookmark icon while reading.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectIndex(bm.chapterIndex) }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.chapterTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (bm.excerpt.isNotBlank()) {
                                        Text(
                                            text = bm.excerpt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteBookmark(bm) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
