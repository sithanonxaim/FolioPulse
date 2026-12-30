package com.foliopulse.reader.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foliopulse.reader.data.db.BookEntity
import com.foliopulse.reader.data.ebook.SeriesDetector
import com.foliopulse.reader.ui.MainViewModel

private const val FILTER_ALL = "__ALL__"
private const val FILTER_STANDALONE = "__STANDALONE__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenBook: (Long) -> Unit,
    onOpenKindleTab: () -> Unit
) {
    val books by viewModel.books.collectAsState()
    val folderImportStatus by viewModel.folderImportStatus.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedSeriesFilter by remember { mutableStateOf(FILTER_ALL) }
    var showImportSheet by remember { mutableStateOf(false) }
    var bookToDelete by remember { mutableStateOf<BookEntity?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBook(uri)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importFolder(treeUri)
        }
    }

    fun launchSingleBookPicker() {
        filePicker.launch(
            arrayOf(
                "application/epub+zip",
                "application/pdf",
                "text/plain",
                "text/markdown",
                "text/html",
                "application/octet-stream"
            )
        )
    }

    // Group series and standalone books with strict sequence order inside every series
    val allSeriesNames = remember(books) {
        books.mapNotNull { it.seriesName?.takeIf(String::isNotBlank) }
            .distinct()
            .sortedWith { a, b -> SeriesDetector.compareNatural(a, b) }
    }

    // Reset filter if the selected series was deleted
    val activeFilter = if (
        selectedSeriesFilter != FILTER_ALL &&
        selectedSeriesFilter != FILTER_STANDALONE &&
        selectedSeriesFilter !in allSeriesNames
    ) {
        FILTER_ALL
    } else {
        selectedSeriesFilter
    }

    val filteredBooks = remember(books, searchQuery, activeFilter) {
        val q = searchQuery.trim()
        books.filter { book ->
            val matchesFilter = when (activeFilter) {
                FILTER_ALL -> true
                FILTER_STANDALONE -> book.seriesName.isNullOrBlank()
                else -> book.seriesName.equals(activeFilter, ignoreCase = true)
            }
            val matchesSearch = if (q.isBlank()) {
                true
            } else {
                book.title.contains(q, ignoreCase = true) ||
                    book.author.contains(q, ignoreCase = true) ||
                    book.format.contains(q, ignoreCase = true) ||
                    (book.seriesName?.contains(q, ignoreCase = true) == true)
            }
            matchesFilter && matchesSearch
        }
    }

    val seriesGroups = remember(filteredBooks) {
        filteredBooks
            .filter { !it.seriesName.isNullOrBlank() }
            .groupBy { it.seriesName!! }
            .entries
            .sortedWith { a, b -> SeriesDetector.compareNatural(a.key, b.key) }
            .map { (name, list) -> name to SeriesDetector.sortBooksInSeries(list) }
    }

    val standaloneBooks = remember(filteredBooks) {
        filteredBooks.filter { it.seriesName.isNullOrBlank() }
    }

    val continueReadingBook = remember(books) {
        books.firstOrNull { it.lastOpenedAt > 0 } ?: books.firstOrNull()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("FolioPulse Library", style = MaterialTheme.typography.titleLarge)
                        val seriesCountText = if (allSeriesNames.isNotEmpty()) {
                            " • ${allSeriesNames.size} series"
                        } else {
                            ""
                        }
                        Text(
                            "${books.size} book(s)$seriesCountText • EPUB, PDF, MD, TXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { folderPicker.launch(null) },
                        enabled = folderImportStatus == null
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = "Import folder"
                        )
                    }
                    IconButton(onClick = {
                        showSearch = !showSearch
                        if (!showSearch) searchQuery = ""
                    }) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search books"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showImportSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Import") }
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Folder Import Progress Banner
            if (folderImportStatus != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = folderImportStatus!!,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (showSearch) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search title, series, author, or format…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Quick Kindle Cloud Reader shortcut card
            if (searchQuery.isBlank() && activeFilter == FILTER_ALL) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    KindleQuickBanner(onOpenKindleTab = onOpenKindleTab)
                }
            }

            // Continue Reading Hero Card
            if (continueReadingBook != null && searchQuery.isBlank() && activeFilter == FILTER_ALL) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ContinueReadingCard(
                        book = continueReadingBook,
                        onClick = { onOpenBook(continueReadingBook.id) }
                    )
                }
            }

            // Series filter strip (shown whenever at least 1 series exists)
            if (allSeriesNames.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = activeFilter == FILTER_ALL,
                                onClick = { selectedSeriesFilter = FILTER_ALL },
                                label = { Text("All (${books.size})") }
                            )
                        }
                        items(allSeriesNames) { seriesName ->
                            FilterChip(
                                selected = activeFilter == seriesName,
                                onClick = { selectedSeriesFilter = seriesName },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CollectionsBookmark,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(seriesName) }
                            )
                        }
                        if (books.any { it.seriesName.isNullOrBlank() }) {
                            item {
                                FilterChip(
                                    selected = activeFilter == FILTER_STANDALONE,
                                    onClick = { selectedSeriesFilter = FILTER_STANDALONE },
                                    label = { Text("Standalone") }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredBooks.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoStories,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No books found",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tap Import to add a single book or an entire book series folder.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Render each Book Series in strict reading sequence (#1, #2, #3...)
                for ((seriesName, orderedBooks) in seriesGroups) {
                    item(
                        key = "series_header_$seriesName",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SeriesSectionHeader(
                            seriesName = seriesName,
                            bookCount = orderedBooks.size
                        )
                    }

                    items(orderedBooks, key = { it.id }) { book ->
                        val fallbackPos = orderedBooks.indexOf(book) + 1
                        val badgeText = book.seriesIndex?.let {
                            "#${SeriesDetector.formatSeriesIndex(it)}"
                        } ?: "#$fallbackPos"
                        BookGridCard(
                            book = book,
                            sequenceBadge = badgeText,
                            onClick = { onOpenBook(book.id) },
                            onDeleteClick = { bookToDelete = book }
                        )
                    }
                }

                // Render Standalone Books
                if (standaloneBooks.isNotEmpty()) {
                    item(
                        key = "standalone_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Text(
                            text = when {
                                searchQuery.isNotBlank() && seriesGroups.isEmpty() ->
                                    "Search Results (${standaloneBooks.size})"
                                seriesGroups.isNotEmpty() -> "Standalone Books"
                                else -> "Your Bookshelf"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    items(standaloneBooks, key = { it.id }) { book ->
                        BookGridCard(
                            book = book,
                            sequenceBadge = null,
                            onClick = { onOpenBook(book.id) },
                            onDeleteClick = { bookToDelete = book }
                        )
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        ModalBottomSheet(onDismissRequest = { showImportSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Import to Library",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text("Import Folder / Book Series", fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text("Scans a folder & subfolders for EPUB, PDF, MD, HTML, and TXT files and orders book series automatically")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    },
                    modifier = Modifier.clickable {
                        showImportSheet = false
                        folderPicker.launch(null)
                    }
                )
                ListItem(
                    headlineContent = { Text("Import Single Book", fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text("Pick an individual EPUB, PDF, Markdown, HTML, or TXT file")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.clickable {
                        showImportSheet = false
                        launchSingleBookPicker()
                    }
                )
            }
        }
    }

    bookToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("Remove Book?") },
            text = { Text("Remove “${target.title}” and its bookmarks from FolioPulse?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteBook(target)
                        bookToDelete = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SeriesSectionHeader(seriesName: String, bookCount: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Default.CollectionsBookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = seriesName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$bookCount book(s) • In order",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun KindleQuickBanner(onOpenKindleTab: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenKindleTab)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Amazon Kindle Library",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Read your Kindle books via Cloud Reader or launch the Kindle app",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onOpenKindleTab, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                Text("Open")
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(book: BookEntity, onClick: () -> Unit) {
    val seriesLabel = book.seriesName?.takeIf { it.isNotBlank() }?.let { name ->
        val num = book.seriesIndex?.let { " • Book #${SeriesDetector.formatSeriesIndex(it)}" }.orEmpty()
        "$name$num"
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverArt(
                title = book.title,
                format = book.format,
                colorHex = book.coverColorHex,
                sequenceBadge = book.seriesIndex?.let { "#${SeriesDetector.formatSeriesIndex(it)}" },
                modifier = Modifier
                    .width(74.dp)
                    .height(106.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = seriesLabel?.uppercase() ?: "CONTINUE READING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { (book.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = "${book.progressPercent}% • ${if (book.format == "PDF") "Page" else "Chapter"} ${book.currentChapter + 1} of ${book.totalChapters}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BookGridCard(
    book: BookEntity,
    sequenceBadge: String?,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                BookCoverArt(
                    title = book.title,
                    format = book.format,
                    colorHex = book.coverColorHex,
                    sequenceBadge = sequenceBadge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.72f)
                )
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Remove book",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (book.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
private fun BookCoverArt(
    title: String,
    format: String,
    colorHex: Long,
    sequenceBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val baseColor = Color(colorHex)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(baseColor, baseColor.copy(alpha = 0.78f))
                )
            )
            .padding(10.dp)
    ) {
        // Spine accent line
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxSize()
                .background(Color.White.copy(alpha = 0.22f))
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!sequenceBadge.isNullOrBlank()) {
                Text(
                    text = sequenceBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF1A1C1E),
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFF4D35E))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = format,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.9f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold
            ),
            color = Color(0xFFFDF8EE),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 4.dp)
        )
    }
}
