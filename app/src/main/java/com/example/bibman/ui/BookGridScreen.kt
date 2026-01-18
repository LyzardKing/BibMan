package com.example.bibman

import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.bibman.db.BibEntry
import com.example.bibman.model.Library
import com.example.bibman.ui.book.BookDetailsDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookGridScreen(
    books: List<BibEntry>,
    currentLibrary: Library?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    var selectedBook by remember { mutableStateOf<BibEntry?>(null) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh
    ) {
        if (books.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No books found matching your search.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(books, key = { "${currentLibrary?.id ?: "default"}_${it.id}" }) { book ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { selectedBook = book }) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = book.authors ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    selectedBook?.let { book ->
        currentLibrary?.let { library ->
            BookDetailsDialog(book = book, library = library, onDismissRequest = { selectedBook = null })
        }
    }
}
