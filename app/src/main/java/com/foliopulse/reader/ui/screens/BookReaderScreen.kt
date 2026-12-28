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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foliopulse.reader.data.db.BookmarkEntity
import com.foliopulse.reader.data.model.BookChapter
import com.foliopulse.reader.data.model.BookFormat
import com.foliopulse.reader.data.model.ParsedBook
import com.foliopulse.reader.ui.MainViewModel
import com.foliopulse.reader.ui.components.ReaderTypographySheet
import com.foliopulse.reader.ui.components.toComposeFontFamily
import kotlinx.coroutines.Dispatchers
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

    var parsedBook by remember { mutableStateOf<ParsedBook?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var initializedPosition by remember { mutableStateOf(false) }

    var showControls by remember { mutableStateOf(true) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }

    val bgColor = Color(settings.theme.backgroundHex)
    val surfaceColor = Color(settings.theme.surfaceHex)
    val textColor = Color(settings.theme.textHex)
    val secondaryColor = Color(settings.theme.secondaryTextHex)

    LaunchedEffect(book?.id, book?.filePath) {
        val currentBook = book ?: return@LaunchedEffect
        if (!initializedPosition) {
            currentIndex = currentBook.currentChapter.coerceAtLeast(0)
            initializedPosition = true
        }
        isLoading = true
        loadError = null
        if (BookFormat.fromString(currentBook.format) == BookFormat.PDF) {
            isLoading = false
        } else {
            viewModel.loadParsedBook(currentBook)
                .onSuccess {
                    parsedBook = it
                    currentIndex = currentIndex.coerceIn(0, (it.chapters.size - 1).coerceAtLeast(0))
                }
                .onFailure { err ->
                    loadError = err.message ?: "Failed to open book"
                }
            isLoading = false
        }
    }

    val isPdf = book?.let { BookFormat.fromString(it.format) == BookFormat.PDF } == true
    val totalUnits = if (isPdf) {
        book?.totalChapters?.coerceAtLeast(1) ?: 1
    } else {
        parsedBook?.chapters?.size?.coerceAtLeast(1) ?: 1
    }

    LaunchedEffect(currentIndex, totalUnits, book?.id) {
        val currentBook = book ?: return@LaunchedEffect
        if (initializedPosition) {
            viewModel.updateBookProgress(currentBook.id, currentIndex, 0, totalUnits)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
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
                PdfPageViewer(
                    filePath = book!!.filePath,
                    pageIndex = currentIndex,
                    onTapCenter = { showControls = !showControls }
                )
            }
            else -> {
                val chapter = parsedBook?.chapters?.getOrNull(currentIndex)
                if (chapter != null) {
                    ChapterContentView(
                        chapter = chapter,
                        fontSizeSp = settings.fontSizeSp,
                        lineHeightMultiplier = settings.lineHeightMultiplier,
                        horizontalMarginDp = settings.horizontalMarginDp,
                        fontFamily = settings.font.toComposeFontFamily(),
                        textColor = textColor,
                        secondaryColor = secondaryColor,
                        onTap = { showControls = !showControls }
                    )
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
                            text = if (isPdf) "Page ${currentIndex + 1} of $totalUnits"
                            else parsedBook?.chapters?.getOrNull(currentIndex)?.title ?: "Chapter ${currentIndex + 1}",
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
                            val title = if (isPdf) "Page ${currentIndex + 1}"
                            else parsedBook?.chapters?.getOrNull(currentIndex)?.title ?: "Chapter ${currentIndex + 1}"
                            val excerpt = if (isPdf) "Bookmarked PDF page ${currentIndex + 1}"
                            else parsedBook?.chapters?.getOrNull(currentIndex)?.paragraphs?.firstOrNull().orEmpty()
                            viewModel.addBookmark(currentBook.id, currentIndex, title, excerpt)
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
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (totalUnits > 1) {
                        Slider(
                            value = currentIndex.toFloat(),
                            onValueChange = { currentIndex = it.roundToInt().coerceIn(0, totalUnits - 1) },
                            valueRange = 0f..(totalUnits - 1).toFloat()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { if (currentIndex > 0) currentIndex-- },
                            enabled = currentIndex > 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.NavigateBefore,
                                contentDescription = "Previous",
                                tint = if (currentIndex > 0) textColor else secondaryColor.copy(alpha = 0.4f)
                            )
                        }
                        Text(
                            text = "${if (isPdf) "Page" else "Chapter"} ${currentIndex + 1} / $totalUnits (${(((currentIndex + 1f) / totalUnits) * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor
                        )
                        IconButton(
                            onClick = { if (currentIndex < totalUnits - 1) currentIndex++ },
                            enabled = currentIndex < totalUnits - 1
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.NavigateNext,
                                contentDescription = "Next",
                                tint = if (currentIndex < totalUnits - 1) textColor else secondaryColor.copy(alpha = 0.4f)
                            )
                        }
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
            onMarginChange = viewModel::setHorizontalMargin
        )
    }

    if (showTocSheet) {
        TocAndBookmarksSheet(
            isPdf = isPdf,
            totalPdfPages = totalUnits,
            chapters = parsedBook?.chapters.orEmpty(),
            currentIndex = currentIndex,
            bookmarks = bookmarks,
            onSelectIndex = {
                currentIndex = it
                showTocSheet = false
            },
            onDeleteBookmark = viewModel::deleteBookmark,
            onDismiss = { showTocSheet = false }
        )
    }
}

@Composable
private fun ChapterContentView(
    chapter: BookChapter,
    fontSizeSp: Float,
    lineHeightMultiplier: Float,
    horizontalMarginDp: Int,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    textColor: Color,
    secondaryColor: Color,
    onTap: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(chapter.index) {
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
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
private fun PdfPageViewer(
    filePath: String,
    pageIndex: Int,
    onTapCenter: () -> Unit
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(filePath, pageIndex) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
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
                detectTapGestures(onTap = { onTapCenter() })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                    scale = newScale
                    if (newScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            },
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
