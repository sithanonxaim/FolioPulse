package com.foliopulse.reader.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.foliopulse.reader.data.model.NewsCategory
import com.foliopulse.reader.ui.MainViewModel
import com.foliopulse.reader.ui.components.CategoryBadge
import com.foliopulse.reader.ui.components.ReaderTypographySheet
import com.foliopulse.reader.ui.components.toComposeFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleReaderScreen(
    articleId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val article by viewModel.observeArticle(articleId).collectAsState(initial = null)
    val settings by viewModel.readerSettings.collectAsState()
    var showTypographySheet by remember { mutableStateOf(false) }
    var isFetchingFull by remember { mutableStateOf(false) }

    val bgColor = Color(settings.theme.backgroundHex)
    val surfaceColor = Color(settings.theme.surfaceHex)
    val textColor = Color(settings.theme.textHex)
    val secondaryColor = Color(settings.theme.secondaryTextHex)

    Scaffold(
        containerColor = bgColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = surfaceColor,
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
                    Text(
                        text = article?.feedTitle.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    article?.let { current ->
                        IconButton(onClick = { viewModel.toggleArticleSaved(current) }) {
                            Icon(
                                imageVector = if (current.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Save article"
                            )
                        }
                        IconButton(onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, current.title)
                                putExtra(Intent.EXTRA_TEXT, "${current.title}\n${current.link}")
                            }
                            runCatching { context.startActivity(Intent.createChooser(sendIntent, "Share article")) }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                    }
                    IconButton(onClick = { showTypographySheet = true }) {
                        Icon(Icons.Default.TextFormat, contentDescription = "Typography")
                    }
                }
            )
        }
    ) { innerPadding ->
        val current = article
        if (current == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val category = NewsCategory.fromString(current.category)
            val paragraphs = remember(current.fullContent, current.summary) {
                val raw = current.fullContent.ifBlank { current.summary }
                raw.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotBlank() }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    horizontal = settings.horizontalMarginDp.dp,
                    vertical = 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CategoryBadge(label = category.displayName, colorHex = category.accentHex)
                        Text(
                            text = formatRelativeTime(current.publishedAt),
                            style = MaterialTheme.typography.labelMedium,
                            color = secondaryColor
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = current.title,
                        fontSize = (settings.fontSizeSp + 7f).sp,
                        lineHeight = ((settings.fontSizeSp + 7f) * 1.25f).sp,
                        fontFamily = settings.font.toComposeFontFamily(),
                        fontWeight = FontWeight.Bold,
                        color = textColor
                    )
                    if (current.author.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "By ${current.author} • ${current.feedTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor
                        )
                    }
                }

                if (!current.imageUrl.isNullOrBlank()) {
                    item {
                        AsyncImage(
                            model = current.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                }

                item {
                    HorizontalDivider(color = secondaryColor.copy(alpha = 0.25f))
                }

                items(paragraphs) { paragraph ->
                    Text(
                        text = paragraph,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                        fontFamily = settings.font.toComposeFontFamily(),
                        color = textColor
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = secondaryColor.copy(alpha = 0.25f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                isFetchingFull = true
                                viewModel.fetchFullArticle(current) { isFetchingFull = false }
                            },
                            enabled = !isFetchingFull,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isFetchingFull) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            }
                            Text(if (isFetchingFull) "Loading…" else "Full Reader View")
                        }
                        OutlinedButton(
                            onClick = {
                                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(current.link))
                                runCatching { context.startActivity(browserIntent) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                            Text("Open Web")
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
}
