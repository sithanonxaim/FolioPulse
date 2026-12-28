package com.foliopulse.reader.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.NewsCategory
import com.foliopulse.reader.ui.MainViewModel
import com.foliopulse.reader.ui.components.CategoryBadge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feeds by viewModel.feeds.collectAsState()
    val isAddingFeed by viewModel.isAddingFeed.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var showImportOpmlDialog by remember { mutableStateOf(false) }
    var feedToDelete by remember { mutableStateOf<FeedEntity?>(null) }

    val groupedFeeds = remember(feeds) {
        NewsCategory.entries.mapNotNull { cat ->
            val items = feeds.filter { NewsCategory.fromString(it.category) == cat }
            if (items.isEmpty()) null else cat to items
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("RSS Feeds", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${feeds.count { it.isEnabled }} of ${feeds.size} feeds active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.restoreDefaultFeeds() }) {
                        Icon(Icons.Default.Restore, contentDescription = "Restore default feeds")
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val opml = viewModel.exportOpml()
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/xml"
                                    putExtra(Intent.EXTRA_SUBJECT, "FolioPulse RSS Feeds (OPML)")
                                    putExtra(Intent.EXTRA_TEXT, opml)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Export OPML"))
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Export OPML")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add RSS Feed") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick actions card
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showImportOpmlDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import OPML")
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearArticleCache() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Cache")
                        }
                    }
                }
            }

            for ((category, catFeeds) in groupedFeeds) {
                item(key = "header_${category.name}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CategoryBadge(label = "${category.displayName} News", colorHex = category.accentHex)
                        Text(
                            text = "${catFeeds.size} source(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(catFeeds, key = { it.id }) { feed ->
                    FeedRowCard(
                        feed = feed,
                        onToggleEnabled = { enabled -> viewModel.toggleFeedEnabled(feed, enabled) },
                        onDelete = { feedToDelete = feed }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddFeedDialog(
            isSubmitting = isAddingFeed,
            onDismiss = { if (!isAddingFeed) showAddDialog = false },
            onAdd = { url, title, category ->
                viewModel.addCustomFeed(url, title, category) {
                    showAddDialog = false
                }
            }
        )
    }

    if (showImportOpmlDialog) {
        ImportOpmlDialog(
            onDismiss = { showImportOpmlDialog = false },
            onImport = { xml ->
                viewModel.importOpml(xml)
                showImportOpmlDialog = false
            }
        )
    }

    feedToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { feedToDelete = null },
            title = { Text("Unsubscribe Feed?") },
            text = { Text("Remove “${target.title}” and its unsaved articles?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteFeed(target)
                        feedToDelete = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { feedToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FeedRowCard(
    feed: FeedEntity,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.RssFeed,
                contentDescription = null,
                tint = if (feed.isEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = feed.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!feed.lastError.isNullOrBlank()) {
                    Text(
                        text = "Last sync error: ${feed.lastError}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (feed.lastFetchedAt > 0L) {
                    Text(
                        text = "Synced ${formatRelativeTime(feed.lastFetchedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = feed.isEnabled,
                onCheckedChange = onToggleEnabled
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete feed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddFeedDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onAdd: (url: String, title: String?, category: NewsCategory) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(NewsCategory.TECH) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subscribe to RSS / Atom Feed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Feed URL") },
                    placeholder = { Text("https://example.com/rss.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Display Name (optional)") },
                    placeholder = { Text("Auto-detected from feed") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(NewsCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(url, title.takeIf { it.isNotBlank() }, category) },
                enabled = url.isNotBlank() && !isSubmitting
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Subscribe")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ImportOpmlDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var opmlText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import OPML XML") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste OPML XML exported from another RSS reader to subscribe in bulk.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = opmlText,
                    onValueChange = { opmlText = it },
                    placeholder = { Text("<opml version=\"2.0\">…</opml>") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(opmlText) },
                enabled = opmlText.contains("xmlUrl", ignoreCase = true)
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
