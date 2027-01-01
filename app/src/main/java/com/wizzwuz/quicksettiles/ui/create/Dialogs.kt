package com.wizzwuz.quicksettiles.ui.create

import androidx.compose.ui.res.pluralStringResource

import androidx.compose.ui.res.stringResource

import com.wizzwuz.quicksettiles.R

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.wizzwuz.quicksettiles.model.ShellStep
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.wizzwuz.quicksettiles.model.IconConfig
import com.wizzwuz.quicksettiles.model.IconSourceType
import com.wizzwuz.quicksettiles.model.TileVisualState
import com.wizzwuz.quicksettiles.util.AppHelper
import com.wizzwuz.quicksettiles.util.CommandResult
import com.wizzwuz.quicksettiles.util.IconProcessor
import com.wizzwuz.quicksettiles.util.PopupToastHelper
import com.wizzwuz.quicksettiles.util.ShellMode
import com.wizzwuz.quicksettiles.util.ShortcutProviderItem
import com.wizzwuz.quicksettiles.util.ShizukuHelper
import kotlinx.coroutines.launch

@Composable
fun WebsiteDialog(
    initialName: String = "",
    initialUrl: String = "",
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl.ifBlank { "https://" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.dialog_add_website_tile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.dialog_website_name)) },
                    placeholder = { Text(stringResource(R.string.dialog_e_g_github)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.dialog_website_url)) },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (url.isNotBlank()) {
                        val finalName = if (name.isNotBlank()) name else url.substringAfter("://").substringBefore("/")
                        onConfirm(finalName, url.trim())
                    }
                },
                enabled = url.isNotBlank() && url != "https://"
            ) {
                Text(stringResource(R.string.dialog_select))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        }
    )
}

@Composable
fun ShortcutDialog(
    onDismiss: () -> Unit,
    onSelect: (name: String, intentUri: String, packageName: String, iconBitmap: Bitmap?) -> Unit
) {
    val context = LocalContext.current
    var appsWithShortcuts by remember { mutableStateOf<List<com.wizzwuz.quicksettiles.util.AppWithShortcuts>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val expandedApps = remember { mutableStateMapOf<String, Boolean>() }

    var pendingProviderName by remember { mutableStateOf<String?>(null) }
    var pendingProviderPkg by remember { mutableStateOf<String?>(null) }
    var pendingProviderAct by remember { mutableStateOf<String?>(null) }
    var pendingProviderIcon by remember { mutableStateOf<Bitmap?>(null) }

    val createShortcutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val data = result.data!!
            val shortcutIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                data.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT)
            }
            val name = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME) ?: pendingProviderName ?: ""
            val icon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data.getParcelableExtra(Intent.EXTRA_SHORTCUT_ICON, Bitmap::class.java)
            } else {
                @Suppress("DEPRECATION")
                data.getParcelableExtra(Intent.EXTRA_SHORTCUT_ICON)
            } ?: pendingProviderIcon

            if (shortcutIntent != null) {
                onSelect(name, shortcutIntent.toUri(Intent.URI_INTENT_SCHEME), pendingProviderPkg ?: "", icon)
            } else {
                val fallbackIntent = Intent().apply {
                    component = ComponentName(pendingProviderPkg ?: "", pendingProviderAct ?: "")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                onSelect(name, fallbackIntent.toUri(Intent.URI_INTENT_SCHEME), pendingProviderPkg ?: "", icon)
            }
        }
    }

    // Instant cached display + background refresh every time dialog opens
    LaunchedEffect(Unit) {
        val cached = com.wizzwuz.quicksettiles.util.AppHelper.getCachedShortcuts()
        if (cached != null) {
            appsWithShortcuts = cached
            isLoading = false
        }
        val fresh = com.wizzwuz.quicksettiles.util.AppHelper.refreshAppsWithShortcuts(context)
        appsWithShortcuts = fresh
        isLoading = false
    }

    // Filter apps based on search
    val filteredApps = remember(appsWithShortcuts, searchQuery) {
        if (searchQuery.isBlank()) {
            appsWithShortcuts
        } else {
            val q = searchQuery.trim().lowercase()
            appsWithShortcuts.filter { app ->
                app.appLabel.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q) ||
                app.shortcuts.any { s ->
                    s.label.lowercase().contains(q) ||
                    (s.longLabel?.lowercase()?.contains(q) == true)
                }
            }
        }
    }

    // Auto-expand apps when searching so matching shortcuts are visible
    LaunchedEffect(searchQuery, filteredApps) {
        if (searchQuery.isNotBlank()) {
            filteredApps.forEach { app -> expandedApps[app.packageName] = true }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Card(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
                // Header with title and close X button
                Row(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dialog_app_shortcuts),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (!isLoading) {
                            Text(
                                text = stringResource(R.string.dialog_apps_with_shortcuts, filteredApps.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.Close,
                            contentDescription = stringResource(R.string.app_picker_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 6.dp))

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.dialog_search_apps_shortcuts), fontSize = 14.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.Search,
                            contentDescription = stringResource(R.string.activity_picker_search),
                            modifier = androidx.compose.ui.Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.activity_picker_clear),
                                    modifier = androidx.compose.ui.Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )

                // Content
                when {
                    isLoading -> {
                        Box(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = androidx.compose.ui.Modifier.height(12.dp))
                                Text(stringResource(R.string.dialog_loading_app_shortcuts), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    filteredApps.isEmpty() && appsWithShortcuts.isEmpty() -> {
                        Box(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.dialog_no_apps_with_shortcuts_found_on_this_device),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = androidx.compose.ui.Modifier.padding(24.dp)
                            )
                        }
                    }
                    filteredApps.isEmpty() -> {
                        Box(
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.dialog_no_results_for, searchQuery),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = androidx.compose.ui.Modifier.padding(24.dp)
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = androidx.compose.ui.Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 12.dp, top = 4.dp)
                        ) {
                            items(filteredApps) { app ->
                                val isExpanded = expandedApps[app.packageName] == true
                                val matchingShortcuts = if (searchQuery.isBlank()) app.shortcuts else {
                                    val q = searchQuery.trim().lowercase()
                                    app.shortcuts.filter { s ->
                                        s.label.lowercase().contains(q) ||
                                        (s.longLabel?.lowercase()?.contains(q) == true)
                                    }.ifEmpty { app.shortcuts }
                                }

                                Card(
                                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    // App header row (tap to expand/collapse)
                                    Row(
                                        modifier = androidx.compose.ui.Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedApps[app.packageName] = !isExpanded }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // App icon
                                        val appBmp = remember(app.packageName) {
                                            IconProcessor.drawableToBitmap(app.appIcon, 80, 80)
                                        }
                                        Image(
                                            bitmap = appBmp.asImageBitmap(),
                                            contentDescription = app.appLabel,
                                            modifier = androidx.compose.ui.Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )

                                        // App name + shortcut count
                                        Column(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                                            Text(
                                                text = app.appLabel,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = pluralStringResource(R.plurals.dialog_shortcut_count, app.shortcuts.size, app.shortcuts.size),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        // Dropdown arrow
                                        Icon(
                                            imageVector = if (isExpanded)
                                                androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp
                                            else
                                                androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                                            contentDescription = if (isExpanded) stringResource(R.string.activity_picker_collapse) else stringResource(R.string.activity_picker_expand),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Expanded shortcuts list
                                    if (isExpanded) {
                                        HorizontalDivider(
                                            modifier = androidx.compose.ui.Modifier.padding(horizontal = 8.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                        Column(
                                            modifier = androidx.compose.ui.Modifier.padding(bottom = 6.dp)
                                        ) {
                                            matchingShortcuts.forEach { shortcut ->
                                                Row(
                                                    modifier = androidx.compose.ui.Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            if (shortcut.isShortcutProvider && !shortcut.providerActivityName.isNullOrBlank()) {
                                                                pendingProviderName = shortcut.label
                                                                pendingProviderPkg = shortcut.packageName
                                                                pendingProviderAct = shortcut.providerActivityName
                                                                pendingProviderIcon = shortcut.iconBitmap
                                                                try {
                                                                    val intent = Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                                                                        component = ComponentName(shortcut.packageName, shortcut.providerActivityName)
                                                                    }
                                                                    createShortcutLauncher.launch(intent)
                                                                } catch (e: Throwable) {
                                                                    val fallbackIntent = Intent().apply {
                                                                        component = ComponentName(shortcut.packageName, shortcut.providerActivityName)
                                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                    }
                                                                    onSelect(shortcut.label, fallbackIntent.toUri(Intent.URI_INTENT_SCHEME), shortcut.packageName, shortcut.iconBitmap)
                                                                }
                                                            } else {
                                                                onSelect(
                                                                    shortcut.label,
                                                                    shortcut.intentUri,
                                                                    shortcut.packageName,
                                                                    shortcut.iconBitmap
                                                                )
                                                            }
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    // Shortcut icon or fallback
                                                    Box(modifier = androidx.compose.ui.Modifier.size(32.dp)) {
                                                        if (shortcut.iconBitmap != null) {
                                                            Image(
                                                                bitmap = shortcut.iconBitmap.asImageBitmap(),
                                                                contentDescription = shortcut.label,
                                                                modifier = androidx.compose.ui.Modifier
                                                                    .fillMaxSize()
                                                                    .clip(RoundedCornerShape(6.dp))
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = androidx.compose.material.icons.Icons.Filled.OpenInNew,
                                                                contentDescription = shortcut.label,
                                                                modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                                            )
                                                        }
                                                        if (shortcut.isShortcutProvider) {
                                                            Icon(
                                                                imageVector = androidx.compose.material.icons.Icons.Filled.OpenInNew,
                                                                contentDescription = null,
                                                                modifier = androidx.compose.ui.Modifier
                                                                    .size(12.dp)
                                                                    .align(Alignment.BottomEnd)
                                                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(2.dp))
                                                                    .padding(1.dp),
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }

                                                    // Shortcut label + long label
                                                    Column(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                                                        Text(
                                                            text = shortcut.label,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 13.sp,
                                                            maxLines = 1
                                                        )
                                                        if (!shortcut.longLabel.isNullOrBlank() && shortcut.longLabel != shortcut.label) {
                                                            Text(
                                                                text = shortcut.longLabel,
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }

                                                    Icon(
                                                        imageVector = androidx.compose.material.icons.Icons.Filled.ChevronRight,
                                                        contentDescription = stringResource(R.string.dialog_select),
                                                        modifier = androidx.compose.ui.Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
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


@Composable
fun IntentDialog(
    initialName: String = "",
    initialAction: String = "",
    initialPackage: String = "",
    onDismiss: () -> Unit,
    onConfirm: (name: String, action: String, targetPackage: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var action by remember { mutableStateOf(initialAction.ifBlank { "android.settings.SETTINGS" }) }
    var targetPackage by remember { mutableStateOf(initialPackage) }

    val popularActions = listOf(
        stringResource(R.string.main_settings) to "android.settings.SETTINGS",
        stringResource(R.string.common_wi_fi) to "android.settings.WIFI_SETTINGS",
        stringResource(R.string.dialog_bluetooth) to "android.settings.BLUETOOTH_SETTINGS",
        stringResource(R.string.dialog_developer) to "android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
        stringResource(R.string.dialog_display) to "android.settings.DISPLAY_SETTINGS"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.dialog_configure_intent_tile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tile_name)) },
                    placeholder = { Text(stringResource(R.string.dialog_e_g_wi_fi_settings)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = action,
                    onValueChange = { action = it },
                    label = { Text(stringResource(R.string.dialog_intent_action)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetPackage,
                    onValueChange = { targetPackage = it },
                    label = { Text(stringResource(R.string.dialog_target_package_optional)) },
                    placeholder = { Text("e.g. com.android.settings") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.dialog_suggestions), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    popularActions.take(3).forEach { (label, act) ->
                        SuggestionChip(
                            onClick = {
                                action = act
                                if (name.isBlank()) name = label
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (action.isNotBlank()) {
                        val finalName = if (name.isNotBlank()) name else action.substringAfterLast('.')
                        onConfirm(finalName, action.trim(), targetPackage.trim())
                    }
                },
                enabled = action.isNotBlank()
            ) {
                Text(stringResource(R.string.dialog_select))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenScriptEditorDialog(
    title: String,
    initialScript: String,
    selectedMode: ShellMode = ShellMode.AUTO,
    onDismissAndSave: (String) -> Unit
) {
    var script by remember { mutableStateOf(initialScript) }
    var currentMode by remember { mutableStateOf(selectedMode) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<CommandResult?>(null) }

    BackHandler {
        onDismissAndSave(script)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Scaffold(
            modifier = Modifier.windowInsetsPadding(WindowInsets.ime),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(title, maxLines = 1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.dialog_fullscreen_script_editor),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { onDismissAndSave(script) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.dialog_back_save))
                        }
                    },
                    actions = {
                        Button(
                            onClick = { onDismissAndSave(script) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.create_tile_save), fontSize = 13.sp)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.dialog_execution_mode), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        onClick = {
                            if (script.isNotBlank() && !isTesting) {
                                isTesting = true
                                testResult = null
                                coroutineScope.launch {
                                    val res = ShizukuHelper.executeCommand(script.trim(), currentMode)
                                    testResult = res
                                    isTesting = false
                                    if (res.output.isNotBlank()) {
                                        val lines = res.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        for (line in lines) {
                                            PopupToastHelper.showToast(context, line)
                                            if (lines.size > 1) {
                                                kotlinx.coroutines.delay(1200)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        enabled = script.isNotBlank() && !isTesting,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.dialog_running), fontSize = 11.sp)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.dialog_test_script), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShellMode.values().forEach { mode ->
                        FilterChip(
                            selected = currentMode == mode,
                            onClick = { currentMode = mode },
                            label = { Text(mode.name, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = script,
                    onValueChange = {
                        script = it
                        testResult = null
                    },
                    placeholder = { Text("echo 'Hello'\ninput tap 500 500\npm list packages") },
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                testResult?.let { result ->
                    val isSuccess = result.exitCode == 0
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSuccess)
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(8.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isSuccess) stringResource(R.string.dialog_exit_0_success) else stringResource(R.string.dialog_exit, result.exitCode),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "${result.executionMode} • ${result.durationMs}ms",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (result.output.isNotBlank()) result.output else stringResource(R.string.dialog_no_output_produced),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShellCommandInputField(
    label: String,
    command: String,
    onCommandChange: (String) -> Unit,
    selectedMode: ShellMode = ShellMode.AUTO,
    placeholder: String = "e.g. input tap 500 500\npm list packages",
    minLines: Int = 2,
    maxLines: Int = 4,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<CommandResult?>(null) }
    var showFullscreenEditor by remember { mutableStateOf(false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    val isImeVisible = remember(imeInsets, density) {
        imeInsets.getBottom(density) > 0
    }

    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            kotlinx.coroutines.delay(120)
            bringIntoViewRequester.bringIntoView()
        }
    }

    if (showFullscreenEditor) {
        FullscreenScriptEditorDialog(
            title = label,
            initialScript = command,
            selectedMode = selectedMode,
            onDismissAndSave = { updated ->
                showFullscreenEditor = false
                onCommandChange(updated)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            OutlinedButton(
                onClick = { showFullscreenEditor = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
            ) {
                Text(
                    text = stringResource(R.string.dialog_expand),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }

        OutlinedTextField(
            value = command,
            onValueChange = {
                onCommandChange(it)
                testResult = null
            },
            placeholder = { Text(placeholder) },
            minLines = minLines,
            maxLines = maxLines,
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        coroutineScope.launch {
                            kotlinx.coroutines.delay(100)
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = {
                    if (command.isNotBlank() && !isTesting) {
                        isTesting = true
                        testResult = null
                        coroutineScope.launch {
                            val res = ShizukuHelper.executeCommand(
                                command = command.trim(),
                                mode = selectedMode
                            )
                            testResult = res
                            isTesting = false
                            if (res.output.isNotBlank()) {
                                val lines = res.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                for (line in lines) {
                                    PopupToastHelper.showToast(context, line)
                                    if (lines.size > 1) {
                                        kotlinx.coroutines.delay(1200)
                                    }
                                }
                            }
                        }
                    }
                },
                enabled = command.isNotBlank() && !isTesting,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.dialog_testing), fontSize = 11.sp)
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.dialog_test_command), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        testResult?.let { result ->
            val isSuccess = result.exitCode == 0
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSuccess)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    else
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Default.Check else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isSuccess) stringResource(R.string.dialog_exit_0_success) else stringResource(R.string.dialog_exit, result.exitCode),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = "${result.executionMode} • ${result.durationMs}ms",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(6.dp)
                    ) {
                        Text(
                            text = if (result.output.isNotBlank()) result.output else stringResource(R.string.dialog_no_stdout_or_stderr_produced),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 6
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultipleShellDialog(
    initialSteps: List<ShellStep> = emptyList(),
    initialShowPopups: Boolean = false,
    onDismiss: () -> Unit,
    onBackToSingleShell: (() -> Unit)? = null,
    onConfirm: (steps: List<ShellStep>, showPopups: Boolean) -> Unit
) {
    val context = LocalContext.current
    var steps by remember {
        mutableStateOf(
            if (initialSteps.isNotEmpty()) {
                initialSteps.toMutableList()
            } else {
                mutableListOf(
                    ShellStep(name = "Shell 1", command = "", visualState = TileVisualState.ENABLED),
                    ShellStep(name = "Shell 2", command = "", visualState = TileVisualState.ENABLED)
                )
            }
        )
    }
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showPopups by remember { mutableStateOf(initialShowPopups) }
    var advanceExpanded by remember { mutableStateOf(false) }
    val shizukuStatus by ShizukuHelper.statusFlow.collectAsState()
    var isRootGranted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isRootGranted = ShizukuHelper.isRootGranted() }

    var showPresetPickerForStep by remember { mutableStateOf(false) }
    var isCustomizeExpandedForStep by remember(selectedIndex) { mutableStateOf(false) }

    val safeIndex = selectedIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val currentStep = if (steps.isNotEmpty()) steps[safeIndex] else ShellStep()

    if (showPresetPickerForStep && steps.isNotEmpty()) {
        IconPresetsDialog(
            currentKey = currentStep.iconConfig.sourceData,
            onDismiss = { showPresetPickerForStep = false },
            onSelectPreset = { key ->
                showPresetPickerForStep = false
                val updated = steps.toMutableList()
                updated[safeIndex] = updated[safeIndex].copy(
                    iconConfig = updated[safeIndex].iconConfig.copy(
                        sourceType = IconSourceType.PRESET,
                        sourceData = key
                    )
                )
                steps = updated
            },
            onSelectCustomFile = { path ->
                showPresetPickerForStep = false
                val updated = steps.toMutableList()
                updated[safeIndex] = updated[safeIndex].copy(
                    iconConfig = updated[safeIndex].iconConfig.copy(
                        sourceType = IconSourceType.CUSTOM_FILE,
                        sourceData = path
                    )
                )
                steps = updated
            },
            onSelectAppIcon = { pkg ->
                showPresetPickerForStep = false
                val updated = steps.toMutableList()
                updated[safeIndex] = updated[safeIndex].copy(
                    iconConfig = IconConfig(
                        sourceType = IconSourceType.APP_ICON,
                        sourceData = pkg,
                        outlineThickness = 2.5f,
                        outlineThreshold = 0.4f,
                        iconSize = 32f,
                        outlineStyle = "OUTLINE"
                    )
                )
                steps = updated
            }
        )
    }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.ime)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    // Title Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.dialog_multiple_shells), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        if (onBackToSingleShell != null) {
                            OutlinedButton(
                                onClick = onBackToSingleShell,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.activity_picker_back), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.dialog_single_shell), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Scrollable content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Horizontal list of shells with "+" button to the right of added shells
                        Text(stringResource(R.string.dialog_shells, steps.size), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            steps.forEachIndexed { index, step ->
                                val isSelected = index == safeIndex
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedIndex = index },
                                    label = {
                                        Text(
                                            text = if (step.name.isNotBlank()) step.name else "Shell ${index + 1}",
                                            fontSize = 12.sp
                                        )
                                    },
                                    trailingIcon = if (steps.size > 1) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.dialog_remove),
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clickable {
                                                        if (steps.size > 1) {
                                                            val newSteps = steps.toMutableList()
                                                            newSteps.removeAt(index)
                                                            steps = newSteps
                                                            if (selectedIndex >= newSteps.size) {
                                                                selectedIndex = newSteps.size - 1
                                                            }
                                                        }
                                                    }
                                            )
                                        }
                                    } else null
                                )
                            }

                            // Small square shape "+" button shifting to right of added shells
                            Surface(
                                onClick = {
                                    val nextNum = steps.size + 1
                                    val newSteps = steps.toMutableList()
                                    newSteps.add(ShellStep(name = "Shell $nextNum", command = "", visualState = TileVisualState.ENABLED))
                                    steps = newSteps
                                    selectedIndex = newSteps.size - 1
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.dialog_add_shell),
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        if (steps.isNotEmpty()) {
                            // Visual State: Enabled, Disabled (NO stringResource(R.string.create_tile_both) button!)
                            Text(stringResource(R.string.dialog_tile_appearance_state), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = currentStep.visualState == TileVisualState.ENABLED,
                                    onClick = {
                                        val updated = steps.toMutableList()
                                        updated[safeIndex] = updated[safeIndex].copy(visualState = TileVisualState.ENABLED)
                                        steps = updated
                                    },
                                    label = { Text(stringResource(R.string.tile_service_enabled), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = currentStep.visualState == TileVisualState.DISABLED,
                                    onClick = {
                                        val updated = steps.toMutableList()
                                        updated[safeIndex] = updated[safeIndex].copy(visualState = TileVisualState.DISABLED)
                                        steps = updated
                                    },
                                    label = { Text(stringResource(R.string.tile_service_disabled), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Tile Name for this shell
                            OutlinedTextField(
                                value = currentStep.name,
                                onValueChange = { newName ->
                                    val updated = steps.toMutableList()
                                    updated[safeIndex] = updated[safeIndex].copy(name = newName)
                                    steps = updated
                                },
                                label = { Text(stringResource(R.string.tile_name)) },
                                placeholder = { Text(stringResource(R.string.dialog_e_g_shell, safeIndex + 1)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Tile Icon for this shell
                            Text(stringResource(R.string.dialog_tile_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            val stepBmp = remember(currentStep.iconConfig, isDark) {
                                IconProcessor.processIconBitmap(context, currentStep.iconConfig, 40, isDarkTheme = isDark)
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Image(bitmap = stepBmp.asImageBitmap(), contentDescription = stringResource(R.string.icon_category), modifier = Modifier.size(32.dp))
                                        Column {
                                            Text(if (currentStep.visualState == TileVisualState.DISABLED) stringResource(R.string.dialog_disabled_icon) else stringResource(R.string.dialog_enabled_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (currentStep.iconConfig.sourceType == IconSourceType.CUSTOM_FILE) stringResource(R.string.dialog_file, currentStep.iconConfig.sourceData.substringAfterLast('/')) else stringResource(R.string.dialog_preset, currentStep.iconConfig.sourceData),
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { isCustomizeExpandedForStep = !isCustomizeExpandedForStep },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(if (isCustomizeExpandedForStep) stringResource(R.string.create_tile_hide) else stringResource(R.string.create_tile_customize), fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { showPresetPickerForStep = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text(stringResource(R.string.dialog_change), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isCustomizeExpandedForStep) {
                                IconCustomizationControls(
                                    iconConfig = currentStep.iconConfig,
                                    onConfigChange = { newConfig ->
                                        val updated = steps.toMutableList()
                                        updated[safeIndex] = updated[safeIndex].copy(iconConfig = newConfig)
                                        steps = updated
                                    }
                                )
                            }

                            // Shell Execution Mode
                            val currentMode = try { ShellMode.valueOf(currentStep.executionMode) } catch (e: Exception) { ShellMode.AUTO }
                            Text(stringResource(R.string.dialog_execution_mode), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ShellMode.values().forEach { mode ->
                                    FilterChip(
                                        selected = currentMode == mode,
                                        onClick = {
                                            val updated = steps.toMutableList()
                                            updated[safeIndex] = updated[safeIndex].copy(executionMode = mode.name)
                                            steps = updated
                                        },
                                        label = { Text(mode.name, fontSize = 11.sp) }
                                    )
                                }
                            }

                            // Execution access status card
                            if (isRootGranted) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.dialog_root_access_granted),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            } else {
                                val isPermRequired = shizukuStatus == com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = when (shizukuStatus) {
                                            com.wizzwuz.quicksettiles.util.ShizukuStatus.AUTHORIZED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                                            com.wizzwuz.quicksettiles.util.ShizukuStatus.NOT_RUNNING -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = when (shizukuStatus) {
                                                com.wizzwuz.quicksettiles.util.ShizukuStatus.AUTHORIZED -> stringResource(R.string.dialog_shizuku_connected_authorized)
                                                com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.dialog_shizuku_permission_required)
                                                com.wizzwuz.quicksettiles.util.ShizukuStatus.NOT_RUNNING -> stringResource(R.string.dialog_shizuku_not_running_will_use_root_or_sh)
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp
                                        )
                                        if (isPermRequired) {
                                            Button(
                                                onClick = { ShizukuHelper.requestShizukuPermission(context) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text(stringResource(R.string.dialog_grant_shizuku_permission), fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            // Shell Command for this step
                            ShellCommandInputField(
                                label = if (currentStep.visualState == TileVisualState.DISABLED) stringResource(R.string.dialog_shell_command_disabled_state) else stringResource(R.string.dialog_shell_command_enabled_state),
                                command = currentStep.command,
                                onCommandChange = { newCmd ->
                                    val updated = steps.toMutableList()
                                    updated[safeIndex] = updated[safeIndex].copy(command = newCmd)
                                    steps = updated
                                },
                                selectedMode = currentMode,
                                placeholder = "e.g. echo 'Running step ${safeIndex + 1}'"
                            )

                            // Collapse panel toggle for this shell
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val updated = steps.toMutableList()
                                        updated[safeIndex] = updated[safeIndex].copy(collapsePanel = !currentStep.collapsePanel)
                                        steps = updated
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.dialog_collapse_panel), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            stringResource(R.string.dialog_collapse_notification_shade_tray_after_executing_thi),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = currentStep.collapsePanel,
                                        onCheckedChange = { checked ->
                                            val updated = steps.toMutableList()
                                            updated[safeIndex] = updated[safeIndex].copy(collapsePanel = checked)
                                            steps = updated
                                        }
                                    )
                                }
                            }
                        }

                        // Advance option dropdown menu
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { advanceExpanded = !advanceExpanded },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(R.string.dialog_advance_option), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Icon(
                                        imageVector = if (advanceExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null
                                    )
                                }
                                if (advanceExpanded) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.dialog_pop_up_message), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                stringResource(R.string.dialog_output_echo_commands_as_pop_up_messages_if_or_else_o),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = showPopups,
                                            onCheckedChange = { showPopups = it }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
                        Spacer(modifier = Modifier.width(8.dp))
                        val canSave = steps.isNotEmpty() && steps.any { it.command.isNotBlank() }
                        Button(
                            onClick = {
                                if (canSave) {
                                    onConfirm(steps, showPopups)
                                }
                            },
                            enabled = canSave
                        ) {
                            Text(stringResource(R.string.dialog_select))
                        }
                    }
                }
            }
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShellDialog(
    initialName: String = "",
    initialCommand: String = "",
    initialOnCommand: String = "",
    initialOffCommand: String = "",
    initialVisualState: TileVisualState = TileVisualState.ENABLED,
    initialOnTileName: String = "",
    initialOffTileName: String = "",
    initialOnIconConfig: IconConfig? = null,
    initialOffIconConfig: IconConfig? = null,
    initialShowPopups: Boolean = false,
    initialMultiShellSteps: List<ShellStep> = emptyList(),
    onDismiss: () -> Unit,
    onSwitchToMultipleShell: (() -> Unit)? = null,
    onConfirm: (
        name: String,
        targetData: String,
        onCommand: String,
        offCommand: String,
        visualState: TileVisualState,
        onTileName: String,
        offTileName: String,
        onIconConfig: IconConfig?,
        offIconConfig: IconConfig?,
        showPopups: Boolean,
        multiShellSteps: List<ShellStep>
    ) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var visualState by remember { mutableStateOf(initialVisualState) }
    var onTileName by remember { mutableStateOf(initialOnTileName.ifBlank { initialName }) }
    var offTileName by remember { mutableStateOf(initialOffTileName.ifBlank { initialName }) }
    var onIconConfig by remember { mutableStateOf(initialOnIconConfig ?: IconConfig(sourceType = IconSourceType.PRESET, sourceData = "terminal")) }
    var offIconConfig by remember { mutableStateOf(initialOffIconConfig ?: IconConfig(sourceType = IconSourceType.PRESET, sourceData = "power")) }
    var onCommand by remember { mutableStateOf(initialOnCommand.ifBlank { initialCommand }) }
    var offCommand by remember { mutableStateOf(initialOffCommand) }
    var selectedMode by remember { mutableStateOf(ShellMode.AUTO) }
    val shizukuStatus by ShizukuHelper.statusFlow.collectAsState()
    var isRootGranted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isRootGranted = ShizukuHelper.isRootGranted() }

    var showPopups by remember { mutableStateOf(initialShowPopups) }
    var showMultipleShellDialog by remember { mutableStateOf(false) }
    var advanceExpanded by remember { mutableStateOf(false) }

    var showPresetPickerForOn by remember { mutableStateOf(false) }
    var showPresetPickerForOff by remember { mutableStateOf(false) }
    var isCustomizeExpandedForOn by remember { mutableStateOf(false) }
    var isCustomizeExpandedForOff by remember { mutableStateOf(false) }

    if (showMultipleShellDialog) {
        MultipleShellDialog(
            initialSteps = initialMultiShellSteps,
            initialShowPopups = showPopups,
            onDismiss = { showMultipleShellDialog = false },
            onBackToSingleShell = { showMultipleShellDialog = false },
            onConfirm = { steps, popups ->
                showMultipleShellDialog = false
                val firstStep = steps.firstOrNull()
                val primaryName = firstStep?.name?.ifBlank { context.getString(R.string.dialog_multiple_shell) } ?: context.getString(R.string.dialog_multiple_shell)
                val primaryCmd = firstStep?.command ?: ""
                val primaryIcon = firstStep?.iconConfig
                val primaryVisual = firstStep?.visualState ?: TileVisualState.ENABLED
                onConfirm(
                    primaryName,
                    primaryCmd,
                    primaryCmd,
                    "",
                    primaryVisual,
                    primaryName,
                    primaryName,
                    primaryIcon,
                    null,
                    popups,
                    steps
                )
            }
        )
    }

    if (showPresetPickerForOn) {
        IconPresetsDialog(
            currentKey = onIconConfig.sourceData,
            onDismiss = { showPresetPickerForOn = false },
            onSelectPreset = { key ->
                showPresetPickerForOn = false
                onIconConfig = onIconConfig.copy(
                    sourceType = IconSourceType.PRESET,
                    sourceData = key
                )
            },
            onSelectCustomFile = { path ->
                showPresetPickerForOn = false
                onIconConfig = onIconConfig.copy(
                    sourceType = IconSourceType.CUSTOM_FILE,
                    sourceData = path
                )
            },
            onSelectAppIcon = { pkg ->
                showPresetPickerForOn = false
                onIconConfig = IconConfig(
                    sourceType = IconSourceType.APP_ICON,
                    sourceData = pkg,
                    outlineThickness = 2.5f,
                    outlineThreshold = 0.4f,
                    iconSize = 32f,
                    outlineStyle = "OUTLINE"
                )
            }
        )
    }

    if (showPresetPickerForOff) {
        IconPresetsDialog(
            currentKey = offIconConfig.sourceData,
            onDismiss = { showPresetPickerForOff = false },
            onSelectPreset = { key ->
                showPresetPickerForOff = false
                offIconConfig = offIconConfig.copy(
                    sourceType = IconSourceType.PRESET,
                    sourceData = key
                )
            },
            onSelectCustomFile = { path ->
                showPresetPickerForOff = false
                offIconConfig = offIconConfig.copy(
                    sourceType = IconSourceType.CUSTOM_FILE,
                    sourceData = path
                )
            },
            onSelectAppIcon = { pkg ->
                showPresetPickerForOff = false
                offIconConfig = IconConfig(
                    sourceType = IconSourceType.APP_ICON,
                    sourceData = pkg,
                    outlineThickness = 2.5f,
                    outlineThreshold = 0.4f,
                    iconSize = 32f,
                    outlineStyle = "OUTLINE"
                )
            }
        )
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.ime)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    // Title Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.create_tile_configure_shell_tile),
                            modifier = Modifier.weight(1f),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = {
                                if (onSwitchToMultipleShell != null) {
                                    onSwitchToMultipleShell()
                                } else {
                                    showMultipleShellDialog = true
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(stringResource(R.string.dialog_multiple_shell_2), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Scrollable content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                // Visual State: Enabled, Disabled, Toggle (Both)
                Text(stringResource(R.string.dialog_tile_appearance_state), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = visualState == TileVisualState.ENABLED,
                        onClick = { visualState = TileVisualState.ENABLED },
                        label = { Text(stringResource(R.string.tile_service_enabled), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = visualState == TileVisualState.DISABLED,
                        onClick = { visualState = TileVisualState.DISABLED },
                        label = { Text(stringResource(R.string.tile_service_disabled), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = visualState == TileVisualState.TOGGLE,
                        onClick = { visualState = TileVisualState.TOGGLE },
                        label = { Text(stringResource(R.string.create_tile_both), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Tile Name(s) based on visual state
                if (visualState == TileVisualState.TOGGLE) {
                    OutlinedTextField(
                        value = onTileName,
                        onValueChange = { onTileName = it },
                        label = { Text(stringResource(R.string.dialog_tile_name_when_enabled_on)) },
                        placeholder = { Text(stringResource(R.string.dialog_e_g_wifi_on)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = offTileName,
                        onValueChange = { offTileName = it },
                        label = { Text(stringResource(R.string.dialog_tile_name_when_disabled_off)) },
                        placeholder = { Text(stringResource(R.string.dialog_e_g_wifi_off)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.tile_name)) },
                        placeholder = { Text(stringResource(R.string.dialog_e_g_restart_systemui)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Tile Icon(s) based on visual state
                val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                Text(stringResource(R.string.dialog_tile_icon_s), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (visualState == TileVisualState.TOGGLE) {
                    // Enabled Icon row
                    val onBmp = remember(onIconConfig, isDark) { IconProcessor.processIconBitmap(context, onIconConfig, 40, isDarkTheme = isDark) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(bitmap = onBmp.asImageBitmap(), contentDescription = stringResource(R.string.dialog_enabled_icon), modifier = Modifier.size(32.dp))
                                Column {
                                    Text(stringResource(R.string.dialog_enabled_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (onIconConfig.sourceType == IconSourceType.CUSTOM_FILE) stringResource(R.string.dialog_file_2, onIconConfig.sourceData.substringAfterLast('/')) else stringResource(R.string.dialog_preset_2, onIconConfig.sourceData),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { isCustomizeExpandedForOn = !isCustomizeExpandedForOn },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(if (isCustomizeExpandedForOn) stringResource(R.string.create_tile_hide) else stringResource(R.string.create_tile_customize), fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { showPresetPickerForOn = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(stringResource(R.string.dialog_change), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isCustomizeExpandedForOn) {
                        IconCustomizationControls(
                            iconConfig = onIconConfig,
                            onConfigChange = { onIconConfig = it }
                        )
                    }

                    // Disabled Icon row
                    val offBmp = remember(offIconConfig, isDark) { IconProcessor.processIconBitmap(context, offIconConfig, 40, isDarkTheme = isDark) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(bitmap = offBmp.asImageBitmap(), contentDescription = stringResource(R.string.dialog_disabled_icon), modifier = Modifier.size(32.dp))
                                Column {
                                    Text(stringResource(R.string.dialog_disabled_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (offIconConfig.sourceType == IconSourceType.CUSTOM_FILE) stringResource(R.string.dialog_file_3, offIconConfig.sourceData.substringAfterLast('/')) else stringResource(R.string.dialog_preset_3, offIconConfig.sourceData),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { isCustomizeExpandedForOff = !isCustomizeExpandedForOff },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(if (isCustomizeExpandedForOff) stringResource(R.string.create_tile_hide) else stringResource(R.string.create_tile_customize), fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { showPresetPickerForOff = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(stringResource(R.string.dialog_change), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isCustomizeExpandedForOff) {
                        IconCustomizationControls(
                            iconConfig = offIconConfig,
                            onConfigChange = { offIconConfig = it }
                        )
                    }
                } else {
                    // Single icon
                    val currentCfg = if (visualState == TileVisualState.DISABLED) offIconConfig else onIconConfig
                    val bmp = remember(currentCfg, isDark) { IconProcessor.processIconBitmap(context, currentCfg, 40, isDarkTheme = isDark) }
                    val isOffState = visualState == TileVisualState.DISABLED
                    val isExpanded = if (isOffState) isCustomizeExpandedForOff else isCustomizeExpandedForOn
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = stringResource(R.string.dialog_tile_icon), modifier = Modifier.size(32.dp))
                                Column {
                                    Text(if (visualState == TileVisualState.DISABLED) stringResource(R.string.dialog_disabled_icon) else stringResource(R.string.dialog_enabled_icon), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (currentCfg.sourceType == IconSourceType.CUSTOM_FILE) stringResource(R.string.dialog_file_4, currentCfg.sourceData.substringAfterLast('/')) else stringResource(R.string.dialog_preset_4, currentCfg.sourceData),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (isOffState) {
                                            isCustomizeExpandedForOff = !isCustomizeExpandedForOff
                                        } else {
                                            isCustomizeExpandedForOn = !isCustomizeExpandedForOn
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(if (isExpanded) stringResource(R.string.create_tile_hide) else stringResource(R.string.create_tile_customize), fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (isOffState) showPresetPickerForOff = true else showPresetPickerForOn = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(stringResource(R.string.dialog_change), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        IconCustomizationControls(
                            iconConfig = if (isOffState) offIconConfig else onIconConfig,
                            onConfigChange = {
                                if (isOffState) offIconConfig = it else onIconConfig = it
                            }
                        )
                    }
                }

                // Shell Mode Selection
                Text(stringResource(R.string.dialog_execution_mode), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ShellMode.values().forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.name, fontSize = 11.sp) }
                        )
                    }
                }

                // Execution access status card
                if (isRootGranted) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_root_access_granted),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                } else {
                    // Shizuku status indicator card
                    val isPermRequired = shizukuStatus == com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = when (shizukuStatus) {
                                com.wizzwuz.quicksettiles.util.ShizukuStatus.AUTHORIZED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                                com.wizzwuz.quicksettiles.util.ShizukuStatus.NOT_RUNNING -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = when (shizukuStatus) {
                                    com.wizzwuz.quicksettiles.util.ShizukuStatus.AUTHORIZED -> stringResource(R.string.dialog_shizuku_connected_authorized)
                                    com.wizzwuz.quicksettiles.util.ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.dialog_shizuku_permission_required)
                                    com.wizzwuz.quicksettiles.util.ShizukuStatus.NOT_RUNNING -> stringResource(R.string.dialog_shizuku_not_running_will_use_root_or_sh)
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                            if (isPermRequired) {
                                Button(
                                    onClick = { ShizukuHelper.requestShizukuPermission(context) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text(stringResource(R.string.dialog_grant_shizuku_permission), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                // Commands based on visual state
                if (visualState == TileVisualState.TOGGLE) {
                    ShellCommandInputField(
                        label = stringResource(R.string.dialog_enabled_command_turning_on),
                        command = onCommand,
                        onCommandChange = { onCommand = it },
                        selectedMode = selectedMode,
                        placeholder = "e.g. svc wifi enable"
                    )
                    ShellCommandInputField(
                        label = stringResource(R.string.dialog_disabled_command_turning_off),
                        command = offCommand,
                        onCommandChange = { offCommand = it },
                        selectedMode = selectedMode,
                        placeholder = "e.g. svc wifi disable"
                    )
                } else if (visualState == TileVisualState.ENABLED) {
                    ShellCommandInputField(
                        label = stringResource(R.string.dialog_shell_command_enabled_state),
                        command = onCommand,
                        onCommandChange = { onCommand = it },
                        selectedMode = selectedMode,
                        placeholder = "e.g. echo 'Tile active'"
                    )
                } else {
                    ShellCommandInputField(
                        label = stringResource(R.string.dialog_shell_command_disabled_state),
                        command = offCommand,
                        onCommandChange = { offCommand = it },
                        selectedMode = selectedMode,
                        placeholder = "e.g. echo 'Tile inactive'"
                    )
                }

                // Advance option dropdown menu
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { advanceExpanded = !advanceExpanded },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.dialog_advance_option), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Icon(
                                imageVector = if (advanceExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }
                        if (advanceExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.dialog_pop_up_message), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        stringResource(R.string.dialog_output_echo_commands_as_pop_up_messages_if_or_else_o),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = showPopups,
                                    onCheckedChange = { showPopups = it }
                                )
                            }
                        }
                    }
                }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
                        Spacer(modifier = Modifier.width(8.dp))
                        val canSave = when (visualState) {
                            TileVisualState.TOGGLE -> onCommand.isNotBlank() || offCommand.isNotBlank()
                            TileVisualState.ENABLED -> onCommand.isNotBlank()
                            TileVisualState.DISABLED -> offCommand.isNotBlank()
                        }
                        Button(
                            onClick = {
                                if (canSave) {
                                    val finalPrimaryName = if (visualState == TileVisualState.TOGGLE) {
                                        onTileName.ifBlank { offTileName.ifBlank { context.getString(R.string.dialog_shell_toggle_tile) } }
                                    } else {
                                        name.ifBlank { context.getString(R.string.dialog_shell_command) }
                                    }
                                    val effectiveCmd = when (visualState) {
                                        TileVisualState.TOGGLE -> onCommand.ifBlank { offCommand }
                                        TileVisualState.DISABLED -> offCommand
                                        TileVisualState.ENABLED -> onCommand
                                    }
                                    onConfirm(
                                        finalPrimaryName,
                                        effectiveCmd.trim(),
                                        onCommand.trim(),
                                        offCommand.trim(),
                                        visualState,
                                        onTileName.trim(),
                                        offTileName.trim(),
                                        onIconConfig,
                                        offIconConfig,
                                        showPopups,
                                        emptyList()
                                    )
                                }
                            },
                            enabled = canSave
                        ) {
                            Text(stringResource(R.string.dialog_select))
                        }
                    }
                }
            }
        }
}

@Composable
fun IconPresetsDialog(
    currentKey: String,
    onDismiss: () -> Unit,
    onSelectPreset: (key: String) -> Unit,
    onSelectCustomFile: ((filePath: String) -> Unit)? = null,
    onSelectAppIcon: ((packageName: String) -> Unit)? = null
) {
    val context = LocalContext.current
    var showAppPickerInPresets by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(true) }

    val allPresets = remember { IconProcessor.getPresetIcons(context) }
    val filteredPresets = remember(searchQuery, allPresets) {
        if (searchQuery.isBlank()) {
            allPresets
        } else {
            val q = searchQuery.trim().lowercase()
            val qNorm = q.replace(' ', '_').replace('-', '_')
            allPresets.filter { (key, label) ->
                key.lowercase().contains(q) ||
                label.lowercase().contains(q) ||
                key.replace('-', '_').contains(qNorm)
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val savedPath = IconProcessor.saveCustomImage(context, it)
            if (savedPath != null) {
                onSelectCustomFile?.invoke(savedPath)
            }
        }
    }

    if (showAppPickerInPresets) {
        AppPickerSheet(
            onDismiss = { showAppPickerInPresets = false },
            onAppSelected = { app ->
                showAppPickerInPresets = false
                onSelectAppIcon?.invoke(app.packageName)
                onDismiss()
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.85f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.dialog_choose_preset_icon),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.dialog_icons_available, filteredPresets.size),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { isSearchVisible = !isSearchVisible },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.dialog_search_icons),
                                    tint = if (isSearchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.app_picker_close)
                                )
                            }
                        }
                    }

                    // Search input
                    if (isSearchVisible) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.dialog_search_by_name_e_g_wifi_battery_volume), fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.activity_picker_clear),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Icons Grid
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 68.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(filteredPresets, key = { it.first }) { (key, label) ->
                            val isSelected = currentKey == key
                            val bmp = remember(key, isDark) {
                                IconProcessor.getPresetBitmap(context, key, isDark)
                            }
                            Card(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectPreset(key)
                                        onDismiss()
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .fillMaxWidth()
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = label,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = label,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Bottom action buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onSelectCustomFile != null) {
                                OutlinedButton(
                                    onClick = { imagePicker.launch("*/*") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.create_tile_pick_file), fontSize = 11.sp)
                                }
                            }
                            if (onSelectAppIcon != null) {
                                OutlinedButton(
                                    onClick = { showAppPickerInPresets = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Apps,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.dialog_from_apps), fontSize = 11.sp)
                                }
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(stringResource(R.string.app_picker_close))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reusable icon customization controls with outline style selector and thickness, threshold, and size sliders.
 */
@Composable
fun IconCustomizationControls(
    iconConfig: IconConfig,
    onConfigChange: (IconConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.create_tile_icon_customization_controls), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)

        // Outline Style Selector
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.create_tile_outline_style), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "OUTLINE" to stringResource(R.string.create_tile_outline),
                    "GLOW" to stringResource(R.string.create_tile_glow),
                    "FROSTED" to stringResource(R.string.create_tile_frosted),
                    "SOLID" to stringResource(R.string.create_tile_solid)
                ).forEach { (styleKey, label) ->
                    FilterChip(
                        selected = iconConfig.outlineStyle.equals(styleKey, ignoreCase = true),
                        onClick = { onConfigChange(iconConfig.copy(outlineStyle = styleKey)) },
                        label = { Text(label, fontSize = 10.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Outline Thickness Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.outline_thickness), fontSize = 11.sp)
                Text("${String.format(java.util.Locale.US, "%.1f", iconConfig.outlineThickness)} dp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = iconConfig.outlineThickness,
                onValueChange = { onConfigChange(iconConfig.copy(outlineThickness = it)) },
                valueRange = 0f..10f
            )
        }

        // Outline Threshold Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.outline_threshold), fontSize = 11.sp)
                Text("${(iconConfig.outlineThreshold * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = iconConfig.outlineThreshold,
                onValueChange = { onConfigChange(iconConfig.copy(outlineThreshold = it)) },
                valueRange = 0.05f..1.0f
            )
        }

        // Icon Size Slider (16f..160f)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.icon_size), fontSize = 11.sp)
                Text("${iconConfig.iconSize.toInt()} dp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = iconConfig.iconSize,
                onValueChange = { onConfigChange(iconConfig.copy(iconSize = it)) },
                valueRange = 16f..160f
            )
        }
    }
}

