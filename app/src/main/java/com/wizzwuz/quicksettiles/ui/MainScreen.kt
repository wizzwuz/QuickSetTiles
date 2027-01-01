package com.wizzwuz.quicksettiles.ui

import androidx.compose.ui.res.stringResource

import com.wizzwuz.quicksettiles.R

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import org.json.JSONObject
import com.wizzwuz.quicksettiles.data.TileRepository
import com.wizzwuz.quicksettiles.model.IconConfig
import com.wizzwuz.quicksettiles.model.IconSourceType
import com.wizzwuz.quicksettiles.model.TileItem
import com.wizzwuz.quicksettiles.model.TileSortOrder
import com.wizzwuz.quicksettiles.model.TileType
import com.wizzwuz.quicksettiles.ui.create.ActivityPickerScreen
import com.wizzwuz.quicksettiles.ui.create.CreateTileScreen
import com.wizzwuz.quicksettiles.ui.settings.SettingsScreen
import com.wizzwuz.quicksettiles.ui.tiles.TilesListScreen
import android.widget.Toast
import com.wizzwuz.quicksettiles.util.QsTileManager
import com.wizzwuz.quicksettiles.util.TileEditChannel
import kotlinx.coroutines.launch

private val TileItemSaver: Saver<TileItem?, String> = Saver(
    save = { it?.toJson()?.toString() },
    restore = { str ->
        try {
            TileItem.fromJson(JSONObject(str))
        } catch (_: Throwable) {
            null
        }
    }
)

enum class MainDestination {
    LIST,
    CREATE_OR_EDIT,
    ACTIVITY_PICKER,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { TileRepository.getInstance(context) }
    val allTiles by repository.tilesFlow.collectAsState()
    val sortOrder by repository.sortOrderFlow.collectAsState()
    val showCategories by repository.showCategoriesFlow.collectAsState()
    val isGridViewEnabled by repository.gridViewFlow.collectAsState()
    val isGridDynamic by repository.gridDynamicFlow.collectAsState()
    val gridColumns by repository.gridColumnsFlow.collectAsState()
    val gridRows by repository.gridRowsFlow.collectAsState()

    var currentDestination by rememberSaveable { mutableStateOf(MainDestination.LIST) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Active Tiles, 1 = Inactive Tiles
    var editingTile by rememberSaveable(stateSaver = TileItemSaver) { mutableStateOf<TileItem?>(null) }
    var selectedTileIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val activeListState = rememberLazyListState()
    val inactiveListState = rememberLazyListState()
    val activeGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val inactiveGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    val collectionMemberIds = remember(allTiles) {
        allTiles.filter { it.type == TileType.COLLECTION }.flatMap { it.collectionItemIds }.toSet()
    }

    val sortedTiles = remember(allTiles, sortOrder, collectionMemberIds, searchQuery) {
        val nonMembers = allTiles.filter { it.id !in collectionMemberIds }
        val filtered = if (searchQuery.isBlank()) {
            nonMembers
        } else {
            val q = searchQuery.trim().lowercase()
            nonMembers.filter { it.name.lowercase().contains(q) }
        }
        when (sortOrder) {
            TileSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            TileSortOrder.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
            TileSortOrder.LAST_UPDATED -> filtered.sortedByDescending { it.createdAt }
            TileSortOrder.TILE_NUMBER_ASC -> filtered.sortedWith(
                compareBy<TileItem> { if (it.slotNumber in 1..TileRepository.MAX_SLOTS) it.slotNumber else Int.MAX_VALUE }
                    .thenBy { it.name.lowercase() }
            )
            TileSortOrder.TILE_NUMBER_DESC -> filtered.sortedWith(
                compareByDescending<TileItem> { if (it.slotNumber in 1..TileRepository.MAX_SLOTS) it.slotNumber else -1 }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    val activeTiles = remember(sortedTiles) { sortedTiles.filter { it.isActive } }
    val inactiveTiles = remember(sortedTiles) { sortedTiles.filter { !it.isActive } }

    BackHandler(enabled = isSearchOpen || selectedTileIds.isNotEmpty() || currentDestination != MainDestination.LIST || selectedTab != 0) {
        if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
        } else if (selectedTileIds.isNotEmpty()) {
            selectedTileIds = emptySet()
        } else if (currentDestination != MainDestination.LIST) {
            currentDestination = MainDestination.LIST
        } else if (selectedTab != 0) {
            selectedTab = 0
        }
    }

    LaunchedEffect(Unit) {
        TileEditChannel.editSlotFlow.collect { slot ->
            val tile = repository.getTileBySlot(slot)
            if (tile != null) {
                editingTile = tile
                currentDestination = MainDestination.CREATE_OR_EDIT
                TileEditChannel.clear()
            }
        }
    }

    Scaffold(
        topBar = {
            if (currentDestination == MainDestination.LIST) {
                if (selectedTileIds.isNotEmpty()) {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.main_selected, selectedTileIds.size),
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { selectedTileIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.main_close_selection))
                            }
                        },
                        actions = {
                            // Disable / Enable icon (left side to select all icon)
                            IconButton(onClick = {
                                val targetIds = selectedTileIds.toList()
                                coroutineScope.launch {
                                    if (selectedTab == 0) {
                                        targetIds.forEach { id ->
                                            val tile = repository.getTileById(id)
                                            if (tile != null) {
                                                QsTileManager.removeTile(context, tile.slotNumber)
                                                repository.inactivateTile(id)
                                            }
                                        }
                                        Toast.makeText(context, context.getString(R.string.main_tile_s_disabled, targetIds.size), Toast.LENGTH_SHORT).show()
                                    } else {
                                        targetIds.forEach { id ->
                                            repository.activateTile(id)
                                        }
                                        Toast.makeText(context, context.getString(R.string.main_tile_s_enabled, targetIds.size), Toast.LENGTH_SHORT).show()
                                    }
                                    selectedTileIds = emptySet()
                                }
                            }) {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.PauseCircleOutline else Icons.Default.PlayCircleOutline,
                                    contentDescription = if (selectedTab == 0) stringResource(R.string.main_disable_selected) else stringResource(R.string.main_enable_selected)
                                )
                            }
                            // Select All icon
                            IconButton(onClick = {
                                val currentList = if (selectedTab == 0) activeTiles else inactiveTiles
                                if (selectedTileIds.size == currentList.size) {
                                    selectedTileIds = emptySet()
                                } else {
                                    selectedTileIds = currentList.map { it.id }.toSet()
                                }
                            }) {
                                Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.main_select_all))
                            }
                            // Delete icon
                            IconButton(onClick = { showBatchDeleteDialog = true }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.main_delete_selected),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                } else {
                    TopAppBar(
                        title = {
                            if (isSearchOpen) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = {
                                        Text(stringResource(R.string.main_search_tiles), fontSize = 14.sp)
                                    },
                                    singleLine = true,
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = stringResource(R.string.main_clear_search),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(24.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                    )
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DashboardCustomize,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "QuickSetTiles",
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        },
                        actions = {
                            if (isSearchOpen) {
                                IconButton(onClick = {
                                    isSearchOpen = false
                                    searchQuery = ""
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.main_close_search))
                                }
                            } else {
                                IconButton(onClick = { isSearchOpen = true }) {
                                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.main_search_tiles_by_name))
                                }
                            }

                            var showSortMenu by remember { mutableStateOf(false) }

                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(Icons.Default.Sort, contentDescription = stringResource(R.string.main_sort_tiles))
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    TileSortOrder.values().forEach { order ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(order.titleRes),
                                                    fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            leadingIcon = {
                                                val icon = when (order) {
                                                    TileSortOrder.NAME_ASC -> Icons.Default.ArrowUpward
                                                    TileSortOrder.NAME_DESC -> Icons.Default.ArrowDownward
                                                    TileSortOrder.LAST_UPDATED -> Icons.Default.Update
                                                    TileSortOrder.TILE_NUMBER_ASC -> Icons.Default.ArrowUpward
                                                    TileSortOrder.TILE_NUMBER_DESC -> Icons.Default.ArrowDownward
                                                }
                                                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                                            },
                                            trailingIcon = {
                                                if (order == sortOrder) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = stringResource(R.string.main_selected_2),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            },
                                            onClick = {
                                                repository.setSortOrder(order)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(onClick = { currentDestination = MainDestination.SETTINGS }) {
                                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.main_settings))
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            }
        },
        bottomBar = {
            if (currentDestination == MainDestination.LIST) {
                BottomAppBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 8.dp,
                    modifier = Modifier.height(72.dp)
                ) {
                    // Left Tab: Active Tiles
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = {
                            if (selectedTab != 0) {
                                selectedTab = 0
                                selectedTileIds = emptySet()
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (activeTiles.isNotEmpty()) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text("${activeTiles.size}")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                    contentDescription = stringResource(R.string.active_tiles)
                                )
                            }
                        },
                        label = {
                            Text(
                                stringResource(R.string.active_tiles),
                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp
                            )
                        }
                    )

                    // Center Floating Plus (+) Button
                    Box(
                        modifier = Modifier
                            .weight(0.8f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        FloatingActionButton(
                            onClick = {
                                editingTile = null
                                selectedTileIds = emptySet()
                                currentDestination = MainDestination.CREATE_OR_EDIT
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.create_tile),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Right Tab: Inactive Tiles
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = {
                            if (selectedTab != 1) {
                                selectedTab = 1
                                selectedTileIds = emptySet()
                            }
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (inactiveTiles.isNotEmpty()) {
                                        Badge(containerColor = MaterialTheme.colorScheme.secondary) {
                                            Text("${inactiveTiles.size}")
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedTab == 1) Icons.Default.PauseCircle else Icons.Default.PauseCircleOutline,
                                    contentDescription = stringResource(R.string.inactive_tiles)
                                )
                            }
                        },
                        label = {
                            Text(
                                stringResource(R.string.inactive_tiles),
                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentDestination) {
                MainDestination.LIST -> {
                    Crossfade(targetState = selectedTab, label = "TabCrossfade") { tab ->
                        if (tab == 0) {
                            TilesListScreen(
                                tiles = activeTiles,
                                isActiveTab = true,
                                isGridView = isGridViewEnabled,
                                isGridDynamic = isGridDynamic,
                                gridColumns = gridColumns,
                                gridRows = gridRows,
                                listState = activeListState,
                                gridState = activeGridState,
                                showCategories = showCategories,
                                searchQuery = searchQuery,
                                selectedTileIds = selectedTileIds,
                                onTileClick = { tile ->
                                    editingTile = tile
                                    selectedTileIds = emptySet()
                                    currentDestination = MainDestination.CREATE_OR_EDIT
                                },
                                onTileLongClick = { tile ->
                                    selectedTileIds = selectedTileIds + tile.id
                                },
                                onTileSelectToggle = { tile ->
                                    selectedTileIds = if (tile.id in selectedTileIds) {
                                        selectedTileIds - tile.id
                                    } else {
                                        selectedTileIds + tile.id
                                    }
                                },
                                onToggleAddToQs = { tile, added ->
                                    repository.setTileAddedToQs(tile.id, added)
                                },
                                onInactivateTile = { tile ->
                                    repository.inactivateTile(tile.id)
                                },
                                onActivateTile = { tile ->
                                    repository.activateTile(tile.id)
                                },
                                onDeleteTile = { tile ->
                                    repository.deleteTile(tile.id)
                                },
                                onAddTileClick = {
                                    editingTile = null
                                    selectedTileIds = emptySet()
                                    currentDestination = MainDestination.CREATE_OR_EDIT
                                }
                            )
                        } else {
                            TilesListScreen(
                                tiles = inactiveTiles,
                                isActiveTab = false,
                                isGridView = isGridViewEnabled,
                                isGridDynamic = isGridDynamic,
                                gridColumns = gridColumns,
                                gridRows = gridRows,
                                listState = inactiveListState,
                                gridState = inactiveGridState,
                                showCategories = showCategories,
                                searchQuery = searchQuery,
                                selectedTileIds = selectedTileIds,
                                onTileClick = { tile ->
                                    editingTile = tile
                                    selectedTileIds = emptySet()
                                    currentDestination = MainDestination.CREATE_OR_EDIT
                                },
                                onTileLongClick = { tile ->
                                    selectedTileIds = selectedTileIds + tile.id
                                },
                                onTileSelectToggle = { tile ->
                                    selectedTileIds = if (tile.id in selectedTileIds) {
                                        selectedTileIds - tile.id
                                    } else {
                                        selectedTileIds + tile.id
                                    }
                                },
                                onToggleAddToQs = { tile, added ->
                                    repository.setTileAddedToQs(tile.id, added)
                                },
                                onInactivateTile = { tile ->
                                    repository.inactivateTile(tile.id)
                                },
                                onActivateTile = { tile ->
                                    repository.activateTile(tile.id)
                                },
                                onDeleteTile = { tile ->
                                    repository.deleteTile(tile.id)
                                },
                                onAddTileClick = {
                                    editingTile = null
                                    selectedTileIds = emptySet()
                                    currentDestination = MainDestination.CREATE_OR_EDIT
                                }
                            )
                        }
                    }
                }

                MainDestination.CREATE_OR_EDIT -> {
                    CreateTileScreen(
                        initialTile = editingTile,
                        onBack = { currentDestination = MainDestination.LIST },
                        onOpenActivityPicker = {
                            currentDestination = MainDestination.ACTIVITY_PICKER
                        },
                        onSaveTile = { tileToSave ->
                            val isNew = (editingTile == null)
                            repository.saveTile(tileToSave)
                            if (isNew) {
                                selectedTab = 0
                            }
                            currentDestination = MainDestination.LIST
                        }
                    )
                }

                MainDestination.ACTIVITY_PICKER -> {
                    ActivityPickerScreen(
                        onBack = { currentDestination = MainDestination.CREATE_OR_EDIT },
                        onActivitySelected = { app, act ->
                            // Update editingTile with selected activity and app icon
                            val current = editingTile ?: TileItem(
                                name = act.simpleName,
                                type = TileType.ACTIVITY,
                                targetData = "${app.packageName}/${act.fullName}",
                                iconConfig = IconConfig(
                                    sourceType = IconSourceType.APP_ICON,
                                    sourceData = app.packageName,
                                    outlineThickness = 2.5f,
                                    outlineThreshold = 0.4f,
                                    iconSize = 32f,
                                    outlineStyle = "OUTLINE"
                                )
                            )
                            editingTile = current.copy(
                                name = if (current.name.isBlank() || current.name == context.getString(R.string.model_tile)) act.simpleName else current.name,
                                type = TileType.ACTIVITY,
                                targetData = "${app.packageName}/${act.fullName}",
                                iconConfig = current.iconConfig.copy(
                                    sourceType = IconSourceType.APP_ICON,
                                    sourceData = app.packageName,
                                    outlineThickness = if (current.iconConfig.outlineThickness > 0.1f) current.iconConfig.outlineThickness else 2.5f,
                                    outlineThreshold = 0.4f,
                                    iconSize = 32f,
                                    outlineStyle = current.iconConfig.outlineStyle.ifBlank { "OUTLINE" }
                                )
                            )
                            currentDestination = MainDestination.CREATE_OR_EDIT
                        }
                    )
                }

                MainDestination.SETTINGS -> {
                    SettingsScreen(
                        onBack = { currentDestination = MainDestination.LIST }
                    )
                }
            }
        }
    }

    if (showBatchDeleteDialog && selectedTileIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text(stringResource(R.string.main_delete_tiles)) },
            text = { Text(stringResource(R.string.main_are_you_sure_you_want_to_permanently_delete_selected, selectedTileIds.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        repository.deleteTiles(selectedTileIds)
                        selectedTileIds = emptySet()
                        showBatchDeleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.main_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text(stringResource(R.string.main_cancel))
                }
            }
        )
    }
}
