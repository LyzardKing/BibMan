package com.example.bibman

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.dropbox.core.android.Auth
import com.example.bibman.db.BibEntry
import com.example.bibman.db.DatabaseHelper
import com.example.bibman.dropbox.DropboxHelper
import com.example.bibman.model.Library
import com.example.bibman.model.SortOrder
import com.example.bibman.ui.SearchBar
import com.example.bibman.ui.book.BookDetailsDialog
import com.example.bibman.ui.browser.FileBrowser
import com.example.bibman.ui.library.AddLibraryDialog
import com.example.bibman.ui.library.LibraryManagementSheet
import com.example.bibman.ui.theme.BibManTheme
import com.example.bibman.utils.fuzzyMatch
import com.example.bibman.utils.normalizeForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var resumeCounter by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BibManTheme {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val newCredential = Auth.getDbxCredential()
        if (newCredential != null) {
            DropboxHelper.saveCredential(this, newCredential)
            DropboxHelper.init(newCredential)
        } else if (DropboxHelper.getClient() == null) {
            DropboxHelper.initFromSavedCredential(this)
        }
        resumeCounter++
        // Refresh cached bibliography on app resume/start
        lifecycleScope.launch {
            try {
                val currentLibrary = SettingsHelper.getCurrentLibrary(this@MainActivity)
                val path = currentLibrary?.dropboxPath
                val libId = currentLibrary?.id ?: "default"
                if (path != null) {
                    // Only attempt refresh when online to avoid spurious failures
                    if (com.example.bibman.utils.NetworkUtils.isOnline(this@MainActivity)) {
                        try {
                            DatabaseHelper.reDownloadDatabase(this@MainActivity, path, currentLibrary?.sharedLinkUrl, libraryId = libId)
                            // No UI update here; the LaunchedEffect in MainScreen will load from cache
                        } catch (e: Exception) {
                            // Log but don't crash on resume
                            Log.w("MainActivity", "Could not refresh bibliography on resume: ${e.message}")
                        }
                    }
                }
            } catch (_: Exception) { }
        }
    }

    private fun loginToDropbox() {
        DropboxHelper.login(this)
    }

    private fun logout(context: Context, onLogoutComplete: () -> Unit) {
        DropboxHelper.logout(context)
        SettingsHelper.getLibraries(context).forEach { library ->
            SettingsHelper.removeLibrary(context, library.id)
        }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                DatabaseHelper.clearDatabase(context, libraryId = null)
            }
            onLogoutComplete()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainScreen() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        var isLoggedIn by remember(resumeCounter) { mutableStateOf(DropboxHelper.getClient() != null) }
        
        var libraries by remember { mutableStateOf(SettingsHelper.getLibraries(context)) }
        var currentLibrary by remember { mutableStateOf(SettingsHelper.getCurrentLibrary(context)) }
        
        val currentPath = currentLibrary?.dropboxPath
        
        var showAddLibraryDialog by remember { mutableStateOf(false) }
        var showLibraryManagement by remember { mutableStateOf(false) }

        var isRefreshing by remember { mutableStateOf(false) }
        var libraryError by remember { mutableStateOf<String?>(null) }
        var allBooks by remember { mutableStateOf<List<BibEntry>>(emptyList()) }
        var refreshTrigger by remember { mutableIntStateOf(0) }
        
        LaunchedEffect(currentLibrary?.id, currentPath, refreshTrigger) {
            if (currentPath != null) {
                try {
                    val libId = currentLibrary?.id ?: "default"
                    if (isRefreshing) {
                        DatabaseHelper.reDownloadDatabase(context, currentPath, currentLibrary?.sharedLinkUrl, libraryId = libId)
                        isRefreshing = false
                    }
                    DatabaseHelper.init(context, currentPath, sharedLinkUrl = currentLibrary?.sharedLinkUrl, libraryId = libId)
                    allBooks = DatabaseHelper.getBooks(context, libId)
                    libraryError = null
                } catch (e: Exception) {
                    Log.e("MainScreen", "Error loading books", e)
                    libraryError = e.message ?: "Failed to load library"
                    // If we have some books (cached), keep showing them despite the error
                    if (allBooks.isEmpty()) {
                         allBooks = DatabaseHelper.getBooks(context, currentLibrary?.id ?: "default")
                    }
                    isRefreshing = false
                }
            } else {
                allBooks = emptyList()
            }
        }

        var searchQuery by remember { mutableStateOf("") }
        var selectedFields by remember { mutableStateOf(setOf("title", "author", "keywords")) }
        var savedSearches by remember { mutableStateOf(SettingsHelper.getSavedSearches(context)) }
        var showFilterMenu by remember { mutableStateOf(false) }
        var showSaveDialog by remember { mutableStateOf(false) }
        var saveName by remember { mutableStateOf(TextFieldValue("")) }
        var sortOrder by remember { mutableStateOf(SortOrder.RECENTLY_ADDED) }
        var displayScale by remember { mutableStateOf(SettingsHelper.getDisplayScale(context)) }
        var showSettingsDialog by remember { mutableStateOf(false) }
        var eInkMode by remember { mutableStateOf(SettingsHelper.getEInkMode(context)) }
        val globalScaleFactor = when (displayScale) {
            "small" -> 0.8f
            "large" -> 1.2f
            "larger" -> 1.4f
            else -> 1.0f // "normal"
        }

        // Keep a single source of truth for UI scale so dialogs/windows can reuse it
        LaunchedEffect(globalScaleFactor) {
            UiScale.scale = globalScaleFactor
        }

        val sortedBooks = remember(sortOrder, allBooks) {
            when (sortOrder) {
                SortOrder.TITLE -> allBooks.sortedBy { it.title.normalizeForSearch() }
                SortOrder.AUTHOR -> allBooks.sortedWith(compareBy(nullsLast()) { it.authors?.normalizeForSearch() })
                SortOrder.RECENTLY_ADDED -> allBooks.sortedByDescending { it.id }
            }
        }

        val filteredBooks = remember(searchQuery, sortedBooks, selectedFields) {
            if (searchQuery.isBlank()) {
                sortedBooks
            } else {
                val normalizedQuery = searchQuery.normalizeForSearch()
                sortedBooks.filter { book -> 
                    if (selectedFields.contains("title") && fuzzyMatch(book.title, normalizedQuery)) return@filter true
                    if (selectedFields.contains("author") && fuzzyMatch(book.authors, normalizedQuery)) return@filter true
                    if (selectedFields.contains("keywords")) {
                        val k = book.fields["keywords"] ?: book.fields["groups"]
                        if (fuzzyMatch(k, normalizedQuery)) return@filter true
                    }
                    if (selectedFields.contains("journal")) {
                        val j = book.fields["journal"] ?: book.fields["booktitle"]
                        if (fuzzyMatch(j, normalizedQuery)) return@filter true
                    }
                    if (selectedFields.contains("abstract") && fuzzyMatch(book.comment, normalizedQuery)) return@filter true
                    if (selectedFields.contains("year") && fuzzyMatch(book.fields["year"], normalizedQuery)) return@filter true
                    if (selectedFields.contains("publisher") && fuzzyMatch(book.fields["publisher"], normalizedQuery)) return@filter true
                    if (selectedFields.isEmpty() || selectedFields.contains("any")) {
                        if (fuzzyMatch(book.title, normalizedQuery)) return@filter true
                        if (fuzzyMatch(book.authors, normalizedQuery)) return@filter true
                        for ((_, v) in book.fields) if (fuzzyMatch(v, normalizedQuery)) return@filter true
                    }
                    false
                }
            }
        }

        val baseDensity = LocalDensity.current
        val scaledDensity = remember(baseDensity, globalScaleFactor) {
            Density(density = baseDensity.density * globalScaleFactor, fontScale = baseDensity.fontScale * globalScaleFactor)
        }

        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = isLoggedIn,
                scrimColor = if (eInkMode) Color.Transparent else Color.Black.copy(alpha = 0.32f),
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 16.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.width(12.dp))
                                Text("BibMan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                            if (libraries.isNotEmpty()) {
                                Text("Libraries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                libraries.forEach { library ->
                                    val isSelected = library.id == currentLibrary?.id
                                    NavigationDrawerItem(
                                        label = { Text(library.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        selected = isSelected,
                                        icon = { Icon(Icons.Default.Book, contentDescription = null) },
                                        badge = if (library.isDefault) { { Text("Default", style = MaterialTheme.typography.labelSmall) } } else null,
                                        onClick = {
                                            currentLibrary = library
                                            SettingsHelper.setCurrentLibraryId(context, library.id)
                                            scope.launch { drawerState.close() }
                                        }
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            }

                            var showSortMenu by remember { mutableStateOf(false) }
                            var showScaleMenu by remember { mutableStateOf(false) }

                            if (savedSearches.isNotEmpty()) {
                                Text("Saved Searches", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                savedSearches.forEach { s ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                searchQuery = s.query
                                                selectedFields = s.fields.toSet()
                                                scope.launch { drawerState.close() }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Book, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            SettingsHelper.removeSavedSearch(context, s.id)
                                            savedSearches = SettingsHelper.getSavedSearches(context)
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete saved search")
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            }

                            Box {
                                NavigationDrawerItem(
                                    label = { Text("Sort Books") },
                                    selected = false,
                                    icon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null) },
                                    onClick = { showSortMenu = true }
                                )

                                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                    DropdownMenuItem(text = { Text("Title") }, onClick = { sortOrder = SortOrder.TITLE; showSortMenu = false; scope.launch { drawerState.close() } })
                                    DropdownMenuItem(text = { Text("Author") }, onClick = { sortOrder = SortOrder.AUTHOR; showSortMenu = false; scope.launch { drawerState.close() } })
                                    DropdownMenuItem(text = { Text("Recently Added") }, onClick = { sortOrder = SortOrder.RECENTLY_ADDED; showSortMenu = false; scope.launch { drawerState.close() } })

                                    // Add simple filter items (behave like other items: close menu)
                                    DropdownMenuItem(text = { Text("Year") }, onClick = { selectedFields = selectedFields + "year"; showSortMenu = false; scope.launch { drawerState.close() } })
                                    DropdownMenuItem(text = { Text("Publisher") }, onClick = { selectedFields = selectedFields + "publisher"; showSortMenu = false; scope.launch { drawerState.close() } })
                                }
                            }

                            // Settings page (includes scale and e-ink override)
                            NavigationDrawerItem(
                                label = { Text("Settings") },
                                selected = false,
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = { showSettingsDialog = true; scope.launch { drawerState.close() } }
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            FilledTonalButton(onClick = { showAddLibraryDialog = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Library")
                            }
                            
                            if (libraries.isNotEmpty()) {
                                OutlinedButton(onClick = { showLibraryManagement = true; scope.launch { drawerState.close() } }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Manage Libraries")
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            NavigationDrawerItem(
                                label = { Text("Logout") },
                                selected = false,
                                icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
                                onClick = {
                                    logout(context) {
                                        isLoggedIn = false
                                        libraries = emptyList()
                                        currentLibrary = null
                                        resumeCounter++
                                    }
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                }
            ) {
                if (showAddLibraryDialog) {
                    AddLibraryDialog(
                        onDismiss = { showAddLibraryDialog = false },
                        onLibraryAdded = { library ->
                            if (SettingsHelper.addLibrary(context, library)) {
                                libraries = SettingsHelper.getLibraries(context)
                                currentLibrary = library
                                SettingsHelper.setCurrentLibraryId(context, library.id)
                            }
                            showAddLibraryDialog = false
                        }
                    )
                }

                if (showSaveDialog) {
                    AlertDialog(
                        onDismissRequest = { showSaveDialog = false },
                        title = { Text("Save Search") },
                        text = {
                            Column {
                                Text("Name:")
                                TextField(value = saveName, onValueChange = { saveName = it })
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val id = java.util.UUID.randomUUID().toString()
                                val ss = com.example.bibman.model.SavedSearch(id = id, name = saveName.text.ifBlank { "Search" }, query = searchQuery, fields = selectedFields.toList())
                                SettingsHelper.addSavedSearch(context, ss)
                                savedSearches = SettingsHelper.getSavedSearches(context)
                                showSaveDialog = false
                                saveName = TextFieldValue("")
                            }) { Text("Save") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
                        }
                    )
                }
                
                if (showLibraryManagement) {
                    LibraryManagementSheet(
                        onDismiss = { showLibraryManagement = false },
                        onLibrariesChanged = {
                            libraries = SettingsHelper.getLibraries(context)
                            currentLibrary = SettingsHelper.getCurrentLibrary(context)
                        }
                    )
                }
                    
                    if (showSettingsDialog) {
                        AlertDialog(
                            onDismissRequest = { showSettingsDialog = false },
                            title = { Text("Settings") },
                            text = {
                                com.example.bibman.ui.settings.SettingsScreen(
                                    currentScale = displayScale,
                                    onScaleChange = { s -> displayScale = s; SettingsHelper.setDisplayScale(context, s) },
                                    eInkMode = eInkMode,
                                    onEInkChange = { checked -> eInkMode = checked; SettingsHelper.setEInkMode(context, checked) },
                                    onClearOverride = { SettingsHelper.clearEInkModeOverride(context); eInkMode = SettingsHelper.getEInkMode(context) },
                                    onClose = { showSettingsDialog = false }
                                )
                            },
                            confirmButton = {}
                        )
                    }
                Scaffold(
                    topBar = {
                        if (isLoggedIn) {
                            CenterAlignedTopAppBar(
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SearchBar(query = searchQuery, onQueryChange = { searchQuery = it }, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { showFilterMenu = !showFilterMenu }) {
                                            Icon(Icons.Default.FilterList, contentDescription = "Filter fields")
                                        }
                                        DropdownMenu(expanded = showFilterMenu, onDismissRequest = { showFilterMenu = false }) {
                                            val fieldsList = listOf(
                                                "title" to "Title",
                                                "author" to "Author",
                                                "keywords" to "Keywords",
                                                "journal" to "Journal/Booktitle",
                                                "abstract" to "Abstract/Note",
                                                "year" to "Year",
                                                "publisher" to "Publisher"
                                            )
                                            fieldsList.forEach { (key, label) ->
                                                DropdownMenuItem(onClick = { showFilterMenu = true }, text = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Checkbox(checked = selectedFields.contains(key), onCheckedChange = { checked ->
                                                            selectedFields = if (checked) selectedFields + key else selectedFields - key
                                                        })
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(label)
                                                    }
                                                })
                                            }
                                        }
                                        IconButton(onClick = { showSaveDialog = true }) {
                                            Icon(Icons.Default.Save, contentDescription = "Save search")
                                        }
                                    }
                                },
                                navigationIcon = {
                                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                                    }
                                }
                            )
                        }
                    },
                    snackbarHost = {
                        libraryError?.let { error ->
                            Snackbar(
                                modifier = Modifier.padding(16.dp),
                                action = { TextButton(onClick = { libraryError = null }) { Text("Dismiss") } }
                            ) { Text(error) }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier.padding(innerPadding).fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (isLoggedIn) {
                            if (currentPath == null) {
                                FileBrowser(onPathSelected = { path ->
                                    val newLibrary = Library(id = java.util.UUID.randomUUID().toString(), name = "My Library", dropboxPath = path, isDefault = true)
                                    SettingsHelper.addLibrary(context, newLibrary)
                                    SettingsHelper.setCurrentLibraryId(context, newLibrary.id)
                                    libraries = SettingsHelper.getLibraries(context)
                                    currentLibrary = SettingsHelper.getCurrentLibrary(context)
                                })
                            } else {
                                if (allBooks.isEmpty() && !isRefreshing) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                } else {
                                            BookGridScreen(
                                                books = filteredBooks,
                                                currentLibrary = currentLibrary,
                                                isRefreshing = isRefreshing,
                                                onRefresh = {
                                                    isRefreshing = true
                                                    refreshTrigger++
                                                }
                                            )
                                }
                            }
                        } else {
                            Button(onClick = { loginToDropbox() }) {
                                Text("Login to Dropbox")
                            }
                        }
                    }
                }
            }
        }
}
}

// BookGridScreen moved to top-level in ui/BookGridScreen.kt
    

