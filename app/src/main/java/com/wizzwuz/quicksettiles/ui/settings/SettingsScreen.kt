package com.wizzwuz.quicksettiles.ui.settings

import androidx.compose.ui.res.stringResource

import com.wizzwuz.quicksettiles.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.wizzwuz.quicksettiles.BuildConfig
import com.wizzwuz.quicksettiles.ui.theme.AppThemeMode
import com.wizzwuz.quicksettiles.ui.theme.ThemeManager
import com.wizzwuz.quicksettiles.util.BackupRestoreManager
import com.wizzwuz.quicksettiles.util.DiagnosticsInfo
import com.wizzwuz.quicksettiles.util.LogManager
import com.wizzwuz.quicksettiles.util.LogStats
import com.wizzwuz.quicksettiles.util.RootManagerType
import com.wizzwuz.quicksettiles.util.ShizukuHelper
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val repository = remember { com.wizzwuz.quicksettiles.data.TileRepository.getInstance(context) }
    val isPrivateLaunchable by repository.privateActivityLaunchableFlow.collectAsState()

    var diagnostics by remember { mutableStateOf(ShizukuHelper.getDiagnostics(context)) }
    var logStats by remember { mutableStateOf<LogStats?>(null) }
    var logContent by remember { mutableStateOf(context.getString(R.string.settings_loading_logs)) }
    var showClearDialog by remember { mutableStateOf(false) }

    val logUpdateTrigger by LogManager.updateFlow.collectAsState()

    // Refresh logs whenever trigger or screen loads
    LaunchedEffect(logUpdateTrigger) {
        diagnostics = ShizukuHelper.getDiagnostics(context)
        logStats = LogManager.getStats()
        logContent = LogManager.readLogs(300)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.main_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.activity_picker_back))
                    }
                },
                actions = {
                    IconButton(onClick = {
                        coroutineScope.launch {
                            ShizukuHelper.updateStatus()
                            diagnostics = ShizukuHelper.getDiagnostics(context)
                            logStats = LogManager.getStats()
                            logContent = LogManager.readLogs(300)
                            Toast.makeText(context, context.getString(R.string.settings_refreshed_diagnostics_logs), Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.settings_refresh))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. App Theme Flyout Menu Card
            var showThemeFlyout by remember { mutableStateOf(false) }
            val currentTheme by ThemeManager.themeFlow.collectAsState()

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showThemeFlyout = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = when (currentTheme) {
                                    AppThemeMode.LIGHT -> Icons.Default.LightMode
                                    AppThemeMode.DARK -> Icons.Default.DarkMode
                                    AppThemeMode.AMOLED -> Icons.Default.Brightness1
                                    AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_theme),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(currentTheme.titleRes),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(onClick = { showThemeFlyout = true }) {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = stringResource(R.string.settings_choose_theme),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showThemeFlyout,
                        onDismissRequest = { showThemeFlyout = false }
                    ) {
                        AppThemeMode.values().forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(mode.titleRes),
                                        fontWeight = if (mode == currentTheme) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (mode) {
                                            AppThemeMode.LIGHT -> Icons.Default.LightMode
                                            AppThemeMode.DARK -> Icons.Default.DarkMode
                                            AppThemeMode.AMOLED -> Icons.Default.Brightness1
                                            AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                        },
                                        contentDescription = null,
                                        tint = if (mode == currentTheme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingIcon = {
                                    if (mode == currentTheme) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = stringResource(R.string.main_selected_2),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    ThemeManager.setTheme(context, mode)
                                    showThemeFlyout = false
                                }
                            )
                        }
                    }
                }
            }

            // 2b. Tile Layout Style Toggle Card
            val isGridViewEnabled by repository.gridViewFlow.collectAsState()

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            repository.setGridViewEnabled(!isGridViewEnabled)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isGridViewEnabled) Icons.Default.GridView else Icons.Default.ViewAgenda,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_tile_layout_style),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isGridViewEnabled) stringResource(R.string.settings_grid_view) else stringResource(R.string.settings_classic_card_view),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isGridViewEnabled,
                        onCheckedChange = {
                            repository.setGridViewEnabled(it)
                        }
                    )
                }
            }

            // 2c. Grid Dimensions & Arrangement Configuration Card (visible only when Grid View is enabled)
            AnimatedVisibility(visible = isGridViewEnabled) {
                val isGridDynamic by repository.gridDynamicFlow.collectAsState()
                val gridColumns by repository.gridColumnsFlow.collectAsState()
                val gridRows by repository.gridRowsFlow.collectAsState()

                var columnsInput by remember(gridColumns) { mutableStateOf("$gridColumns") }
                var rowsInput by remember(gridRows) { mutableStateOf("$gridRows") }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_grid_dimensions),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isGridDynamic) stringResource(R.string.settings_dynamic_arrangement) else stringResource(R.string.settings_columns_rows, gridColumns, gridRows),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Option called Dynamic
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isGridDynamic,
                                onClick = { repository.setGridDynamic(true) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.settings_dynamic),
                                        fontWeight = if (isGridDynamic) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 12.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = !isGridDynamic,
                                onClick = { repository.setGridDynamic(false) },
                                label = {
                                    Text(
                                        text = stringResource(R.string.settings_custom_grid),
                                        fontWeight = if (!isGridDynamic) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 12.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (isGridDynamic) {
                            Text(
                                text = stringResource(R.string.settings_dynamic_original_grid_arrangement_when_app_is_resize),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = columnsInput,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }.take(2)
                                        columnsInput = digits
                                        val num = digits.toIntOrNull()
                                        if (num != null && num in 1..12) {
                                            repository.setGridColumns(num)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.settings_columns)) },
                                    placeholder = { Text("3") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = rowsInput,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }.take(2)
                                        rowsInput = digits
                                        val num = digits.toIntOrNull()
                                        if (num != null && num in 1..12) {
                                            repository.setGridRows(num)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.settings_rows)) },
                                    placeholder = { Text("4") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = stringResource(R.string.settings_enter_number_of_columns_and_rows_to_arrange_the_tile),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 3. Categories Display Toggle Card
            val showCategories by repository.showCategoriesFlow.collectAsState()

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            repository.setShowCategories(!showCategories)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_categories),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (showCategories) stringResource(R.string.settings_categories_panel_enabled) else stringResource(R.string.settings_categories_panel_disabled),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = showCategories,
                        onCheckedChange = {
                            repository.setShowCategories(it)
                        }
                    )
                }
            }

            // 4. Private Activity Launching Configuration Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                repository.setPrivateActivityLaunchable(!isPrivateLaunchable)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Launch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_private_activity_launchable),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.settings_allow_selecting_and_launching_non_exported_private_a),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isPrivateLaunchable,
                            onCheckedChange = {
                                repository.setPrivateActivityLaunchable(it)
                            }
                        )
                    }

                    if (isPrivateLaunchable) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_execution_engine, stringResource(when { diagnostics.isRootGranted -> R.string.common_root_access_granted; diagnostics.hasShizukuPermission -> R.string.common_shizuku_service; else -> R.string.common_permission_required })),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 4. Backup & Restore Card
            var showRestoreConfirmDialog by remember { mutableStateOf(false) }
            var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
            var restoreTileCountPreview by remember { mutableStateOf(0) }
            var restoreIconCountPreview by remember { mutableStateOf(0) }
            var restoreShellCountPreview by remember { mutableStateOf(0) }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                if (uri != null) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            BackupRestoreManager.createBackup(context, output)
                        }
                        Toast.makeText(context, context.getString(R.string.settings_backup_exported_successfully_bak), Toast.LENGTH_LONG).show()
                    } catch (e: Throwable) {
                        Toast.makeText(context, context.getString(R.string.settings_export_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
                    }
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    try {
                        val peekResult = BackupRestoreManager.peekBackup(context, uri)
                        if (peekResult.isSuccess) {
                            val preview = peekResult.getOrThrow()
                            restoreTileCountPreview = preview.tileCount
                            restoreIconCountPreview = preview.iconCount
                            restoreShellCountPreview = preview.shellTileCount
                            pendingRestoreUri = uri
                            showRestoreConfirmDialog = true
                        } else {
                            Toast.makeText(context, context.getString(R.string.settings_failed_to_read_backup, peekResult.exceptionOrNull()?.message), Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Throwable) {
                        Toast.makeText(context, context.getString(R.string.settings_failed_to_read_backup_2, e.message ?: ""), Toast.LENGTH_LONG).show()
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_backup_restore),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_export_or_restore_your_quick_settings_tiles_custom_i),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                                exportBackupLauncher.launch("QuickSetTiles_backup_$timestamp.bak")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_backup), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                importBackupLauncher.launch(arrayOf("*/*", "application/octet-stream", "application/zip", "application/json"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_restore), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (showRestoreConfirmDialog && pendingRestoreUri != null) {
                AlertDialog(
                    onDismissRequest = {
                        showRestoreConfirmDialog = false
                        pendingRestoreUri = null
                    },
                    title = { Text(stringResource(R.string.settings_restore_backup)) },
                    text = {
                        val iconText = if (restoreIconCountPreview > 0) stringResource(R.string.settings_and_custom_icons, restoreIconCountPreview) else ""
                        val shellWarning = if (restoreShellCountPreview > 0) "\n\n⚠️ Caution: This backup contains $restoreShellCountPreview shell script tile(s). Only restore backups from trusted sources." else ""
                        Text(stringResource(R.string.settings_this_backup_contains_tiles_and_application_settings, restoreTileCountPreview, iconText, shellWarning))
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val uri = pendingRestoreUri
                                showRestoreConfirmDialog = false
                                pendingRestoreUri = null
                                if (uri != null) {
                                    val result = BackupRestoreManager.restoreBackup(context, uri)
                                    if (result.isSuccess) {
                                        val summary = result.getOrNull()
                                        val iconsSummary = if ((summary?.restoredIconsCount ?: 0) > 0) context.getString(R.string.settings_icons_restored, summary?.restoredIconsCount) else ""
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.settings_restored_tiles_and_settings_successfully, summary?.tileCount ?: 0, iconsSummary),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.settings_restore_error, result.exceptionOrNull()?.message),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        ) {
                            Text(stringResource(R.string.settings_restore))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showRestoreConfirmDialog = false
                                pendingRestoreUri = null
                            }
                        ) {
                            Text(stringResource(R.string.main_cancel))
                        }
                    }
                )
            }

            // 5. Privileged Access / Root & Shizuku Diagnostics
            Text(
                text = stringResource(R.string.settings_privileged_access),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Root Access Card — shown prominently when root is granted
            if (diagnostics.isRootGranted) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.common_root_access_granted),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.settings_manager, stringResource(diagnostics.rootManagerType.displayNameRes)),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DiagnosticRow(
                                label = stringResource(R.string.settings_root_manager),
                                value = stringResource(diagnostics.rootManagerType.displayNameRes),
                                isOk = true
                            )
                            DiagnosticRow(
                                label = stringResource(R.string.settings_superuser_su_binary),
                                value = stringResource(R.string.settings_present_authorized_uid_0),
                                isOk = true
                            )
                            DiagnosticRow(
                                label = stringResource(R.string.settings_active_execution_engine),
                                value = stringResource(R.string.settings_root_su_uid_0_highest_priority),
                                isOk = true
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_shell_commands_will_use_root_access_automatically_sh),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Shizuku diagnostics card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        diagnostics.isRootGranted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        diagnostics.isShizukuRunning && diagnostics.hasShizukuPermission ->
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        diagnostics.isShizukuRunning ->
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (diagnostics.isShizukuRunning) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            tint = if (diagnostics.isShizukuRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = if (diagnostics.isShizukuRunning) stringResource(R.string.settings_shizuku_service_running) else stringResource(R.string.settings_shizuku_service_disconnected),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        if (diagnostics.isRootGranted) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text(stringResource(R.string.settings_optional_root_active), fontSize = 10.sp) }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DiagnosticRow(
                            label = stringResource(R.string.settings_permission_status),
                            value = if (diagnostics.hasShizukuPermission) stringResource(R.string.settings_granted_uid_2000_adb) else if (diagnostics.isRootGranted) stringResource(R.string.settings_not_needed_root_active) else stringResource(R.string.settings_not_granted),
                            isOk = diagnostics.hasShizukuPermission || diagnostics.isRootGranted
                        )
                        DiagnosticRow(
                            label = stringResource(R.string.settings_shizuku_version_uid),
                            value = if (diagnostics.isShizukuRunning) "v${diagnostics.shizukuVersion} (UID ${diagnostics.shizukuUid})" else stringResource(R.string.settings_unavailable),
                            isOk = diagnostics.isShizukuRunning
                        )
                        DiagnosticRow(
                            label = stringResource(R.string.settings_shevery_app),
                            value = if (diagnostics.isSheveryInstalled) stringResource(R.string.settings_installed_com_hamondev_shevery) else stringResource(R.string.settings_not_detected),
                            isOk = diagnostics.isSheveryInstalled
                        )
                        if (!diagnostics.isRootGranted) {
                            DiagnosticRow(
                                label = stringResource(R.string.settings_superuser_su_binary),
                                value = if (diagnostics.isRootBinaryPresent) stringResource(R.string.settings_present_in_path) else stringResource(R.string.settings_not_found),
                                isOk = diagnostics.isRootBinaryPresent
                            )
                        }
                    }

                    // Only show Shizuku permission button if root is NOT available
                    if (!diagnostics.isRootGranted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!diagnostics.hasShizukuPermission) {
                                Button(
                                    onClick = { ShizukuHelper.requestShizukuPermission(context) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.settings_request_shizuku_permission), fontSize = 12.sp)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val pm = context.packageManager
                                    val sheveryIntent = pm.getLaunchIntentForPackage("com.hamondev.shevery")
                                    val shizukuIntent = pm.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                    val target = sheveryIntent ?: shizukuIntent
                                    if (target != null) {
                                        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(target)
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.settings_neither_shevery_nor_shizuku_app_is_installed), Toast.LENGTH_LONG).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.settings_open_manager), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // About Section (Under Privileged Access)
            var isAboutExpanded by rememberSaveable { mutableStateOf(false) }

            Text(
                text = stringResource(R.string.settings_about),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isAboutExpanded) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { isAboutExpanded = !isAboutExpanded }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_about_quicksettiles),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isAboutExpanded) stringResource(R.string.settings_tap_to_hide_details) else stringResource(R.string.settings_version_tap_to_view_details, BuildConfig.VERSION_NAME),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = if (isAboutExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isAboutExpanded) stringResource(R.string.settings_collapse_about) else stringResource(R.string.settings_expand_about),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isAboutExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AboutSection(context = context)
                }
            }

            // Error Logging Section (log.txt) - Debug Build Only
            if (BuildConfig.DEBUG) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_error_log_log_txt),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    logStats?.let { stats ->
                        Text(
                            text = stringResource(R.string.settings_lines, stats.formattedSize, stats.lineCount),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_errors_and_shell_command_output_are_automatically_lo),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Export / Share Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val file = LogManager.getLogFileForExport()
                                    if (file != null && file.exists()) {
                                        try {
                                            val uri: Uri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                putExtra(Intent.EXTRA_SUBJECT, "QuickSetTiles log.txt")
                                                putExtra(Intent.EXTRA_TEXT, "QuickSetTiles Debug Log File (v${BuildConfig.VERSION_NAME})")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.settings_export_log_txt_via)))
                                        } catch (e: Throwable) {
                                            Toast.makeText(context, context.getString(R.string.settings_export_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                                        }
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.settings_log_file_is_empty_or_not_found), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_export_log_txt), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            // Copy to Clipboard Button
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.settings_quicksettiles_log), logContent))
                                    Toast.makeText(context, context.getString(R.string.settings_copied_log_txt_to_clipboard), Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            }

                            // Clear Logs Button
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }

                        // Monospace Log Content Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 320.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(8.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = logContent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation dialog for clearing logs
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.settings_clear_log_file)) },
            text = { Text(stringResource(R.string.settings_are_you_sure_you_want_to_erase_all_entries_from_log)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        coroutineScope.launch {
                            LogManager.clearLogs()
                            logStats = LogManager.getStats()
                            logContent = LogManager.readLogs(300)
                            Toast.makeText(context, context.getString(R.string.settings_log_file_cleared), Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.activity_picker_clear), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.main_cancel))
                }
            }
        )
    }
}

@Composable
fun DiagnosticRow(
    label: String,
    value: String,
    isOk: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AboutSection(context: Context) {
    val appIconBitmap = remember(context) {
        try {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, 160, 160)
            drawable.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    // 1. Top Center Card
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // App Icon
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.settings_app_icon),
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DashboardCustomize,
                        contentDescription = stringResource(R.string.settings_app_icon),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // App Name
            Text(
                text = "QuickSetTiles",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Tagline
            Text(
                text = stringResource(R.string.settings_this_app_is_made_entirely_with_google_antigravity),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Version Pill
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
            ) {
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }

    // 2. Section: Made by
    Text(
        text = stringResource(R.string.settings_made_by),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Developer row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/wizzwuz"))
                        context.startActivity(intent)
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wizzwuz",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "github.com/wizzwuz",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = stringResource(R.string.settings_open_in_browser),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Source code row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/wizzwuz/QuickSetTiles"))
                        context.startActivity(intent)
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_source_code),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "github.com/wizzwuz/QuickSetTiles",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = stringResource(R.string.settings_open_in_browser),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    // Support Section
    Text(
        text = stringResource(R.string.settings_support),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://buymeacoffee.com/wizzwuz"))
                    context.startActivity(intent)
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFDD00)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "☕",
                    fontSize = 20.sp
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_buy_me_a_coffee),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "buymeacoffee.com/wizzwuz",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.OpenInNew,
                contentDescription = stringResource(R.string.settings_support_on_buy_me_a_coffee),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    // 3. Section: License
    Text(
        text = stringResource(R.string.settings_license),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "GNU General Public License v3.0",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = stringResource(R.string.settings_open_source),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_free_and_open_source_copyleft_software_permissions_a),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.gnu.org/licenses/gpl-3.0.html"))
                        context.startActivity(intent)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_read_the_full_license),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }

    // 4. Section: Credits
    Text(
        text = stringResource(R.string.settings_credits),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val creditsList = remember {
            listOf(
                Triple(context.getString(R.string.settings_activity_launcher_shizuku_plugin), "GPL 3.0", context.getString(R.string.settings_inspiration_for_launching_private_activities_via_shi) to "https://github.com/ActivityLauncher/ActivityLauncherShizukuPlugin"),
                Triple("Shizuku", "Apache 2.0", context.getString(R.string.settings_elevated_permissions_interface_adb_shell_root_for_ro) to "https://github.com/RikkaApps/Shizuku"),
                Triple("AndroidSVG", "Apache 2.0", context.getString(R.string.settings_vector_parsing_rendering_engine_rasterizing_57_000_p) to "https://github.com/BigBadaboom/androidsvg"),
                Triple("Coil", "Apache 2.0", context.getString(R.string.settings_fast_lightweight_kotlin_coroutine_first_image_loadin) to "https://github.com/coil-kt/coil"),
                Triple("ProGuard", "GPL 2.0", context.getString(R.string.settings_optimizer_shrinker_and_obfuscator_minifying_release) to "https://github.com/Guardsquare/proguard"),
                Triple("Material Symbols", "Apache 2.0", context.getString(R.string.settings_57_000_material_vector_glyph_dataset_across_outlined) to "https://icon-sets.iconify.design/material-symbols/"),
                Triple(context.getString(R.string.settings_google_material_design_icons), "Apache 2.0", context.getString(R.string.settings_official_baseline_material_design_vector_icon_specif) to "https://github.com/google/material-design-icons"),
                Triple(context.getString(R.string.settings_kotlin_coroutines), "Apache 2.0", context.getString(R.string.settings_programming_language_jetpack_compose_compiler_and_as) to "https://github.com/JetBrains/kotlin"),
                Triple("Gradle", "Apache 2.0", context.getString(R.string.settings_build_automation_system_and_wrapper_powering_ci_and) to "https://github.com/gradle/gradle"),
                Triple("Pillow (PIL)", "HPND", context.getString(R.string.settings_python_imaging_library_used_for_ci_adaptive_launcher) to "https://github.com/python-pillow/Pillow")
            )
        }

        Column {
            creditsList.forEachIndexed { index, (name, license, details) ->
                val (description, url) = details
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = license,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = stringResource(R.string.settings_open, name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (index < creditsList.size - 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                }
            }
        }
    }
}
