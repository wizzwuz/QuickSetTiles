package com.wizzwuz.quicksettiles.ui.create

import androidx.compose.ui.res.stringResource

import com.wizzwuz.quicksettiles.R

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wizzwuz.quicksettiles.util.ActivityItem
import com.wizzwuz.quicksettiles.util.AppHelper
import com.wizzwuz.quicksettiles.util.AppItem
import com.wizzwuz.quicksettiles.util.IconProcessor
import com.wizzwuz.quicksettiles.util.ShizukuHelper
import kotlinx.coroutines.launch

data class AppPickerItem(
    val app: AppItem,
    val matchingActivities: List<ActivityItem>,
    val appMatches: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ActivityPickerScreen(
    onBack: () -> Unit,
    onActivitySelected: (app: AppItem, activity: ActivityItem) -> Unit
) {
    // Intercept hardware/system back button to go back to tile edit page
    BackHandler(onBack = onBack)

    // Reclaim memory when the activity picker screen closes
    DisposableEffect(Unit) {
        onDispose {
            AppHelper.clearCaches()
        }
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { com.wizzwuz.quicksettiles.data.TileRepository.getInstance(context) }
    val isPrivateLaunchable by repository.privateActivityLaunchableFlow.collectAsState()
    // Detect root access once for the lifetime of this screen
    var isRootGranted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isRootGranted = ShizukuHelper.isRootGranted()
    }

    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var showSystemApps by remember { mutableStateOf(false) }

    // Map of packageName to activities list
    val activitiesMap = remember { mutableStateMapOf<String, List<ActivityItem>>() }
    // Set of currently expanded packageNames
    var expandedApps by remember { mutableStateOf(setOf<String>()) }
    var manuallyCollapsedApps by remember { mutableStateOf(setOf<String>()) }
    var manuallyExpandedApps by remember { mutableStateOf(setOf<String>()) }

    // Instant cached display + background refresh every time activity picker opens
    LaunchedEffect(Unit) {
        val cached = AppHelper.getCachedApps()
        if (cached != null) {
            apps = cached
            isLoading = false
        }
        val loadedApps = AppHelper.refreshInstalledApps(context)
        apps = loadedApps
        isLoading = false

        // Background preload all activities for instant search across both short and full activity names
        AppHelper.preloadAllActivities(context, loadedApps) { batch ->
            activitiesMap.putAll(batch)
        }
    }

    val q = searchQuery.trim().lowercase()

    // Filter system apps based on toggle
    val visibleApps = remember(apps, showSystemApps) {
        if (showSystemApps) apps else apps.filter { !it.isSystemApp }
    }

    val filteredItems = remember(visibleApps, q, if (q.isBlank()) Unit else activitiesMap.size) {
        if (q.isBlank()) {
            visibleApps.map { app ->
                AppPickerItem(
                    app = app,
                    matchingActivities = emptyList(),
                    appMatches = true
                )
            }
        } else {
            visibleApps.mapNotNull { app ->
                val appMatches = app.label.lowercase().contains(q) || app.packageName.lowercase().contains(q)
                val activities = activitiesMap[app.packageName]
                val matchingActivities = activities?.filter { act ->
                    act.simpleName.lowercase().contains(q) || act.fullName.lowercase().contains(q)
                } ?: emptyList()

                if (appMatches || matchingActivities.isNotEmpty()) {
                    AppPickerItem(
                        app = app,
                        matchingActivities = matchingActivities,
                        appMatches = appMatches
                    )
                } else {
                    null
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.activity_picker_app_activities_browser)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.activity_picker_back))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    manuallyCollapsedApps = emptySet()
                    manuallyExpandedApps = emptySet()
                },
                label = { Text(stringResource(R.string.activity_picker_search_apps_activities)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.activity_picker_search)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            manuallyCollapsedApps = emptySet()
                            manuallyExpandedApps = emptySet()
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.activity_picker_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )

            // System apps toggle + tip row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.activity_picker_tap_to_select_and_long_press_to_test),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                FilterChip(
                    selected = showSystemApps,
                    onClick = { showSystemApps = !showSystemApps },
                    label = {
                        Text(
                            text = if (showSystemApps) stringResource(R.string.activity_picker_system_on) else stringResource(R.string.activity_picker_system_off),
                            fontSize = 11.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (showSystemApps) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.activity_picker_no_apps_or_activities_match, searchQuery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = {
                            searchQuery = ""
                            manuallyCollapsedApps = emptySet()
                            manuallyExpandedApps = emptySet()
                        }) {
                            Text(stringResource(R.string.main_clear_search))
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredItems, key = { it.app.packageName }) { item ->
                        val app = item.app
                        val isExpanded = if (q.isNotBlank()) {
                            if (app.packageName in manuallyCollapsedApps) {
                                false
                            } else {
                                item.matchingActivities.isNotEmpty() || app.packageName in manuallyExpandedApps
                            }
                        } else {
                            expandedApps.contains(app.packageName)
                        }
                        val allActivities = activitiesMap[app.packageName]
                        val displayedActivities = if (q.isNotBlank() && item.matchingActivities.isNotEmpty()) {
                            item.matchingActivities
                        } else {
                            allActivities ?: emptyList()
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isExpanded)
                                    MaterialTheme.colorScheme.surfaceVariant
                                else
                                    MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // App Header Row (Tap to expand/collapse)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                if (isExpanded) {
                                                    if (q.isNotBlank()) {
                                                        manuallyCollapsedApps = manuallyCollapsedApps + app.packageName
                                                        manuallyExpandedApps = manuallyExpandedApps - app.packageName
                                                    } else {
                                                        expandedApps = expandedApps - app.packageName
                                                    }
                                                } else {
                                                    if (q.isNotBlank()) {
                                                        manuallyExpandedApps = manuallyExpandedApps + app.packageName
                                                        manuallyCollapsedApps = manuallyCollapsedApps - app.packageName
                                                    } else {
                                                        expandedApps = expandedApps + app.packageName
                                                    }
                                                    if (allActivities == null) {
                                                        coroutineScope.launch {
                                                            val acts = AppHelper.getAppActivities(context, app.packageName)
                                                            activitiesMap[app.packageName] = acts
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val bmp = remember(app.packageName) { IconProcessor.drawableToBitmap(app.icon) }
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = app.label,
                                        modifier = Modifier.size(40.dp)
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.label,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = app.packageName,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }

                                    if (q.isNotBlank() && item.matchingActivities.isNotEmpty()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = stringResource(R.string.activity_picker_match, item.matchingActivities.size),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isExpanded) stringResource(R.string.activity_picker_collapse) else stringResource(R.string.activity_picker_expand)
                                    )
                                }

                                // Expanded Activities List
                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (allActivities == null && displayedActivities.isEmpty()) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                            }
                                        } else if (displayedActivities.isEmpty()) {
                                            Text(
                                                text = if (q.isNotBlank()) stringResource(R.string.activity_picker_no_matching_activities_in_this_app) else stringResource(R.string.activity_picker_no_declared_activities_found),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        } else {
                                            if (q.isNotBlank() && item.matchingActivities.isNotEmpty() && allActivities != null && allActivities.size > item.matchingActivities.size) {
                                                Text(
                                                    text = stringResource(R.string.activity_picker_showing_matching_of_activities, item.matchingActivities.size, allActivities.size),
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                            displayedActivities.forEach { act ->
                                                Surface(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .combinedClickable(
                                                            onClick = {
                                                                if (!act.isExported && !isPrivateLaunchable && !isRootGranted) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        context.getString(R.string.activity_picker_private_activity_enable_root_or_private_activity_lau),
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                } else {
                                                                    onActivitySelected(app, act)
                                                                }
                                                            },
                                                            onLongClick = {
                                                                if (!act.isExported && !isPrivateLaunchable && !isRootGranted) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        context.getString(R.string.activity_picker_launch_test_failed_enable_root_or_private_activity_l),
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                    return@combinedClickable
                                                                }
                                                                // Execute activity immediately for testing!
                                                                coroutineScope.launch {
                                                                    val result = AppHelper.testLaunchActivity(
                                                                        context,
                                                                        app.packageName,
                                                                        act.fullName,
                                                                        act.isExported
                                                                    )
                                                                    result.onSuccess { msg ->
                                                                        Toast.makeText(
                                                                            context,
                                                                            context.getString(R.string.activity_picker_testing, msg),
                                                                            Toast.LENGTH_SHORT
                                                                        ).show()
                                                                    }.onFailure { err ->
                                                                        Toast.makeText(
                                                                            context,
                                                                            context.getString(R.string.activity_picker_launch_test_failed, err.message ?: ""),
                                                                            Toast.LENGTH_LONG
                                                                        ).show()
                                                                    }
                                                                }
                                                            }
                                                        ),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    tonalElevation = 2.dp
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = act.simpleName,
                                                                fontWeight = FontWeight.SemiBold,
                                                                fontSize = 13.sp
                                                            )
                                                            Text(
                                                                text = act.fullName,
                                                                fontSize = 10.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                softWrap = true
                                                            )
                                                        }

                                                        // Compact access-mode chip (fixed narrow width)
                                                        if (!act.isExported) {
                                                            val (chipLabel, chipColor) = when {
                                                                isRootGranted ->
                                                                    "Root" to MaterialTheme.colorScheme.tertiary
                                                                isPrivateLaunchable ->
                                                                    "Shizuku" to MaterialTheme.colorScheme.primary
                                                                else ->
                                                                    stringResource(R.string.activity_picker_off) to MaterialTheme.colorScheme.error
                                                            }
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = chipColor.copy(alpha = 0.12f),
                                                                modifier = Modifier.padding(start = 4.dp)
                                                            ) {
                                                                Text(
                                                                    text = chipLabel,
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = chipColor,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        } else {
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                                                modifier = Modifier.padding(start = 4.dp)
                                                            ) {
                                                                Text(
                                                                    text = stringResource(R.string.activity_picker_public),
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
