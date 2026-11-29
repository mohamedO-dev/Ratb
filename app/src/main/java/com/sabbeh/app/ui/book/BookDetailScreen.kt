@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui.book

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.app.ui.theme.ZekrFamily
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr

@Composable
fun BookDetailScreen(
    onEditBook: (String) -> Unit,
    onAddZekr: (String) -> Unit,
    onEditZekr: (String, String) -> Unit,
    onReadZekr: (String, String) -> Unit,
    onReciteZekr: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BookDetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<Zekr?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("book_detail_screen")
    ) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            state.book == null -> {
                Text(
                    text = stringResource(R.string.book_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            else -> {
                val book = state.book ?: return@Box
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        BookHeader(
                            book = book,
                            zekrCount = state.azkar.size,
                            onEditBook = onEditBook,
                            onAddZekr = { onAddZekr(book.id) }
                        )
                    }
                    if (book.isBundled) {
                        item { AttributionCard(book) }
                    }
                    if (state.azkar.isEmpty()) {
                        item { EmptyBook(book) }
                    } else {
                        itemsIndexed(state.azkar, key = { _, zekr -> zekr.id }) { index, zekr ->
                            ZekrCard(
                                index = index,
                                zekr = zekr,
                                editable = !book.isBundled,
                                onRead = { onReadZekr(book.id, zekr.id) },
                                onRecite = { onReciteZekr(book.id, zekr.id) },
                                onEdit = { onEditZekr(book.id, zekr.id) },
                                onDelete = { pendingDelete = zekr },
                                onMoveUp = { viewModel.moveZekr(zekr.id, up = true) },
                                onMoveDown = { viewModel.moveZekr(zekr.id, up = false) }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { zekr ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_zekr_title)) },
            text = { Text(stringResource(R.string.delete_zekr_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteZekr(zekr.id)
                        pendingDelete = null
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun BookHeader(
    book: Book,
    zekrCount: Int,
    onEditBook: (String) -> Unit,
    onAddZekr: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall
                )
                if (!book.author.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.book_author_by, book.author.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!book.isBundled) {
                IconButton(onClick = { onEditBook(book.id) }) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit_book)
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.zekr_count, zekrCount),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        if (book.isBundled) {
            Text(
                text = stringResource(R.string.bundled_book_read_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!book.description.isNullOrBlank()) {
            Text(
                text = book.description.orEmpty(),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (!book.isBundled) {
            Button(onClick = onAddZekr) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text(
                    text = stringResource(R.string.add_zekr),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun AttributionCard(book: Book) {
    val context = LocalContext.current
    val reportUrl = stringResource(R.string.content_report_url)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.source_attribution),
                style = MaterialTheme.typography.titleSmall
            )
            if (!book.sourceNote.isNullOrBlank()) {
                Text(
                    text = book.sourceNote.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(reportUrl))
                        )
                    }
                }
            ) {
                Icon(Icons.Outlined.ReportProblem, contentDescription = null)
                Text(
                    text = stringResource(R.string.report_content_error),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyBook(book: Book) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.book_empty),
            style = MaterialTheme.typography.titleMedium
        )
        if (!book.isBundled) {
            Text(
                text = stringResource(R.string.book_empty_action),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ZekrCard(
    index: Int,
    zekr: Zekr,
    editable: Boolean,
    onRead: () -> Unit,
    onRecite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = zekr.arabicText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = ZekrFamily,
                        fontSize = 20.sp,
                        lineHeight = 32.sp
                    )
                )
                zekr.translation?.takeIf(String::isNotBlank)?.let { translation ->
                    Text(
                        text = translation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                zekr.explanation?.takeIf(String::isNotBlank)?.let { explanation ->
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (zekr.repeatCount > 1) {
                    Text(
                        text = stringResource(R.string.repeat_badge, zekr.repeatCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                zekr.sourceRef?.takeIf(String::isNotBlank)?.let { source ->
                    Text(
                        text = source,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                zekr.category?.takeIf(String::isNotBlank)?.let { category ->
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onRecite) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.cd_recite_zekr)
                )
            }
            if (editable) {
                ZekrMenu(
                    onEdit = onEdit,
                    onDelete = onDelete,
                    onMoveUp = onMoveUp,
                    onMoveDown = onMoveDown
                )
            }
        }
    }

    OutlinedCard(onClick = onRead, modifier = Modifier.fillMaxWidth(), content = content)
}

@Composable
private fun ZekrMenu(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.cd_zekr_options)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit)) },
                onClick = {
                    expanded = false
                    onEdit()
                },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_up)) },
                onClick = {
                    expanded = false
                    onMoveUp()
                },
                leadingIcon = { Icon(Icons.Outlined.ArrowUpward, contentDescription = null) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_down)) },
                onClick = {
                    expanded = false
                    onMoveDown()
                },
                leadingIcon = { Icon(Icons.Outlined.ArrowDownward, contentDescription = null) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) }
            )
        }
    }
}
