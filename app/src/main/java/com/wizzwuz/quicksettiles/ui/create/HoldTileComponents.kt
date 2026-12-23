package com.wizzwuz.quicksettiles.ui.create

import android.content.Intent
import android.provider.ContactsContract
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import com.wizzwuz.quicksettiles.data.TileRepository
import com.wizzwuz.quicksettiles.model.HoldTileAction
import com.wizzwuz.quicksettiles.model.HoldTileMode
import com.wizzwuz.quicksettiles.model.TileItem
import com.wizzwuz.quicksettiles.model.TileType
import com.wizzwuz.quicksettiles.model.TileVisualState
import com.wizzwuz.quicksettiles.util.ShellMode
import org.json.JSONObject

val NullableHoldTileActionSaver: Saver<HoldTileAction?, String> = Saver(
    save = { it?.toJson()?.toString() ?: "" },
    restore = { str ->
        if (str.isBlank()) null
        else try {
            HoldTileAction.fromJson(JSONObject(str))
        } catch (_: Throwable) {
            null
        }
    }
)

@Stable
class HoldTileUiState {
    var showTypePicker by mutableStateOf(false)
    var showAppPicker by mutableStateOf(false)
    var showSplitAppsDialog by mutableStateOf(false)
    var showWebsiteDialog by mutableStateOf(false)
    var showShortcutDialog by mutableStateOf(false)
    var showActivityPicker by mutableStateOf(false)
    var showIntentDialog by mutableStateOf(false)
    var showShellDialog by mutableStateOf(false)
    var showMultipleShellDialog by mutableStateOf(false)
    var showContactsDialog by mutableStateOf(false)
    var showCollectionPicker by mutableStateOf(false)
    var showShellFullscreenEditor by mutableStateOf(false)
    var contactPickerMode by mutableStateOf("dial")
}

@Composable
fun rememberHoldTileUiState(): HoldTileUiState = remember { HoldTileUiState() }

@Composable
fun HoldTileOptionSection(
    holdTileMode: HoldTileMode,
    holdTileAction: HoldTileAction?,
    onModeChange: (HoldTileMode) -> Unit,
    onOpenCustomPicker: () -> Unit,
    onExpandShellPreview: () -> Unit,
    onEditShellAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "Hold quicktile",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (holdTileMode == HoldTileMode.CUSTOM && holdTileAction != null) {
                    Text(
                        text = holdTileAction.summaryLabel(),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpenCustomPicker() }
                    )
                }
            }

            Box {
                Surface(
                    onClick = { dropdownExpanded = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = holdTileMode.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = if (dropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Hold quicktile action",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Edit Tile",
                                fontWeight = if (holdTileMode == HoldTileMode.EDIT_TILE) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (holdTileMode == HoldTileMode.EDIT_TILE) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        onClick = {
                            dropdownExpanded = false
                            onModeChange(HoldTileMode.EDIT_TILE)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Custom",
                                fontWeight = if (holdTileMode == HoldTileMode.CUSTOM) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (holdTileMode == HoldTileMode.CUSTOM) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        onClick = {
                            dropdownExpanded = false
                            onOpenCustomPicker()
                        }
                    )
                }
            }
        }

        // Small scrollable preview of shell command with Expand button on its left side
        if (holdTileMode == HoldTileMode.CUSTOM && holdTileAction?.type == TileType.SHELL) {
            val previewText = holdTileAction.commandPreviewText()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExpandShellPreview,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = "Expand shell command",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Expand",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp, max = 96.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .clickable { onEditShellAction() }
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    Text(
                        text = if (previewText.isNotBlank()) previewText else "(Tap to configure shell command)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = if (previewText.isNotBlank()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

/**
 * Renders the Hold quicktile dialogs and overlay sheets.
 * Place inside the screen's root Box so ShellDialog / MultipleShellDialog cover the full screen cleanly.
 */
@Composable
fun HoldTileActionOverlayHost(
    uiState: HoldTileUiState,
    holdTileAction: HoldTileAction?,
    excludeCollectionId: String? = null,
    onActionConfigured: (HoldTileAction) -> Unit,
    onCancelTypePicker: () -> Unit
) {
    val context = LocalContext.current

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* handled when invoking */ }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            val fileName = it.lastPathSegment?.substringAfterLast('/') ?: "File"
            onActionConfigured(
                HoldTileAction(
                    type = TileType.FILES,
                    name = fileName,
                    targetData = it.toString()
                )
            )
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            val folderName = it.lastPathSegment?.substringAfterLast(':') ?: "Folder"
            onActionConfigured(
                HoldTileAction(
                    type = TileType.FOLDERS,
                    name = folderName,
                    targetData = it.toString()
                )
            )
        }
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data?.data != null) {
            val contactUri = result.data!!.data!!
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            try {
                context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val name = if (nameIndex >= 0) cursor.getString(nameIndex) ?: "" else ""
                        val number = if (numberIndex >= 0) cursor.getString(numberIndex) ?: "" else ""
                        val mode = uiState.contactPickerMode
                        onActionConfigured(
                            HoldTileAction(
                                type = TileType.CONTACTS,
                                name = name.ifBlank { number },
                                targetData = if (mode == "dial") "tel:$number" else "smsto:$number"
                            )
                        )
                    }
                }
            } catch (e: Throwable) {
                Toast.makeText(context, "Error picking contact: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (uiState.showTypePicker) {
        HoldTileTypePickerDialog(
            selectedType = holdTileAction?.type,
            onDismiss = {
                uiState.showTypePicker = false
                onCancelTypePicker()
            },
            onSelectType = { type ->
                uiState.showTypePicker = false
                when (type) {
                    TileType.APPS -> uiState.showAppPicker = true
                    TileType.SPLIT_APPS -> uiState.showSplitAppsDialog = true
                    TileType.WEBSITE -> uiState.showWebsiteDialog = true
                    TileType.SHORTCUT -> uiState.showShortcutDialog = true
                    TileType.ACTIVITY -> uiState.showActivityPicker = true
                    TileType.INTENT -> uiState.showIntentDialog = true
                    TileType.SHELL -> {
                        if (holdTileAction?.type == TileType.SHELL && holdTileAction.multiShellSteps.isNotEmpty()) {
                            uiState.showMultipleShellDialog = true
                        } else {
                            uiState.showShellDialog = true
                        }
                    }
                    TileType.FILES -> filePicker.launch(arrayOf("*/*"))
                    TileType.FOLDERS -> folderPicker.launch(null)
                    TileType.CONTACTS -> uiState.showContactsDialog = true
                    TileType.COLLECTION -> uiState.showCollectionPicker = true
                }
            }
        )
    }

    if (uiState.showAppPicker) {
        AppPickerSheet(
            onDismiss = { uiState.showAppPicker = false },
            onAppSelected = { app ->
                uiState.showAppPicker = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.APPS,
                        name = app.label,
                        targetData = app.packageName
                    )
                )
            },
            onOpenSplit = {
                uiState.showAppPicker = false
                uiState.showSplitAppsDialog = true
            }
        )
    }

    if (uiState.showSplitAppsDialog) {
        val parts = if (holdTileAction?.type == TileType.SPLIT_APPS) holdTileAction.targetData.split("|") else emptyList()
        SplitAppsDialog(
            initialPkg1 = parts.getOrNull(0),
            initialPkg2 = parts.getOrNull(1),
            onBack = {
                uiState.showSplitAppsDialog = false
                uiState.showAppPicker = true
            },
            onDismiss = { uiState.showSplitAppsDialog = false },
            onConfirm = { p1, p2, l1, l2, _, _ ->
                uiState.showSplitAppsDialog = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.SPLIT_APPS,
                        name = "$l1 | $l2",
                        targetData = "$p1|$p2"
                    )
                )
            }
        )
    }

    if (uiState.showWebsiteDialog) {
        WebsiteDialog(
            initialName = if (holdTileAction?.type == TileType.WEBSITE) holdTileAction.name else "",
            initialUrl = if (holdTileAction?.type == TileType.WEBSITE) holdTileAction.targetData else "https://",
            onDismiss = { uiState.showWebsiteDialog = false },
            onConfirm = { name, url ->
                uiState.showWebsiteDialog = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.WEBSITE,
                        name = name,
                        targetData = url
                    )
                )
            }
        )
    }

    if (uiState.showShortcutDialog) {
        ShortcutDialog(
            onDismiss = { uiState.showShortcutDialog = false },
            onSelect = { name, shortcutUri, _, _ ->
                uiState.showShortcutDialog = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.SHORTCUT,
                        name = name,
                        targetData = shortcutUri
                    )
                )
            }
        )
    }

    if (uiState.showActivityPicker) {
        Dialog(
            onDismissRequest = { uiState.showActivityPicker = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = false
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface
            ) {
                ActivityPickerScreen(
                    onBack = { uiState.showActivityPicker = false },
                    onActivitySelected = { app, activity ->
                        uiState.showActivityPicker = false
                        onActionConfigured(
                            HoldTileAction(
                                type = TileType.ACTIVITY,
                                name = activity.simpleName,
                                targetData = "${app.packageName}/${activity.fullName}"
                            )
                        )
                    }
                )
            }
        }
    }

    if (uiState.showIntentDialog) {
        IntentDialog(
            initialName = if (holdTileAction?.type == TileType.INTENT) holdTileAction.name else "",
            initialAction = if (holdTileAction?.type == TileType.INTENT) holdTileAction.targetData else "",
            onDismiss = { uiState.showIntentDialog = false },
            onConfirm = { name, action, pkg ->
                uiState.showIntentDialog = false
                val target = if (pkg.isNotBlank()) "intent:#Intent;action=$action;package=$pkg;end" else action
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.INTENT,
                        name = name,
                        targetData = target
                    )
                )
            }
        )
    }

    if (uiState.showContactsDialog) {
        ContactsChoiceDialog(
            onDismiss = { uiState.showContactsDialog = false },
            onSelectPhoneDial = {
                uiState.contactPickerMode = "dial"
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    callPermissionLauncher.launch(android.Manifest.permission.CALL_PHONE)
                }
                try {
                    contactPickerLauncher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                } catch (e: Throwable) {
                    Toast.makeText(context, "Could not open contacts: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            onSelectMessage = {
                uiState.contactPickerMode = "message"
                try {
                    contactPickerLauncher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                } catch (e: Throwable) {
                    Toast.makeText(context, "Could not open contacts: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (uiState.showCollectionPicker) {
        HoldTileCollectionPickerDialog(
            excludeCollectionId = excludeCollectionId,
            onDismiss = { uiState.showCollectionPicker = false },
            onSelectCollection = { collection ->
                uiState.showCollectionPicker = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.COLLECTION,
                        name = collection.name,
                        targetData = collection.id
                    )
                )
            }
        )
    }

    if (uiState.showShellDialog) {
        val current = if (holdTileAction?.type == TileType.SHELL) holdTileAction else null
        ShellDialog(
            initialName = current?.name ?: "",
            initialCommand = current?.targetData ?: "",
            initialOnCommand = current?.onCommand ?: "",
            initialOffCommand = current?.offCommand ?: "",
            initialVisualState = current?.visualState ?: TileVisualState.ENABLED,
            initialOnTileName = current?.onTileName ?: "",
            initialOffTileName = current?.offTileName ?: "",
            initialOnIconConfig = current?.onIconConfig,
            initialOffIconConfig = current?.offIconConfig,
            initialShowPopups = current?.showPopups ?: false,
            initialMultiShellSteps = current?.multiShellSteps ?: emptyList(),
            onDismiss = { uiState.showShellDialog = false },
            onSwitchToMultipleShell = {
                uiState.showShellDialog = false
                uiState.showMultipleShellDialog = true
            },
            onConfirm = { name, cmd, onCmd, offCmd, vState, onName, offName, onIcon, offIcon, popups, steps ->
                uiState.showShellDialog = false
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.SHELL,
                        name = name,
                        targetData = cmd,
                        visualState = vState,
                        onCommand = onCmd,
                        offCommand = offCmd,
                        onTileName = onName,
                        offTileName = offName,
                        onIconConfig = onIcon,
                        offIconConfig = offIcon,
                        showPopups = popups,
                        multiShellSteps = steps,
                        currentMultiShellIndex = 0,
                        multiShellHasExecutedFirst = false,
                        currentToggleOn = true
                    )
                )
            }
        )
    }

    if (uiState.showMultipleShellDialog) {
        val current = if (holdTileAction?.type == TileType.SHELL) holdTileAction else null
        MultipleShellDialog(
            initialSteps = current?.multiShellSteps ?: emptyList(),
            initialShowPopups = current?.showPopups ?: false,
            onDismiss = { uiState.showMultipleShellDialog = false },
            onBackToSingleShell = {
                uiState.showMultipleShellDialog = false
                uiState.showShellDialog = true
            },
            onConfirm = { steps, popups ->
                uiState.showMultipleShellDialog = false
                val first = steps.firstOrNull()
                onActionConfigured(
                    HoldTileAction(
                        type = TileType.SHELL,
                        name = first?.name?.ifBlank { "Multiple Shell" } ?: "Multiple Shell",
                        targetData = first?.command ?: "",
                        visualState = first?.visualState ?: TileVisualState.ENABLED,
                        onCommand = first?.command ?: "",
                        offCommand = "",
                        onTileName = first?.name ?: "",
                        offTileName = "",
                        onIconConfig = first?.iconConfig,
                        offIconConfig = null,
                        showPopups = popups,
                        multiShellSteps = steps,
                        currentMultiShellIndex = 0,
                        multiShellHasExecutedFirst = false,
                        currentToggleOn = true
                    )
                )
            }
        )
    }

    if (uiState.showShellFullscreenEditor && holdTileAction?.type == TileType.SHELL) {
        val isDisabledState = holdTileAction.visualState == TileVisualState.DISABLED
        val initialScript = if (isDisabledState) {
            holdTileAction.offCommand.ifBlank { holdTileAction.targetData }
        } else {
            holdTileAction.onCommand.ifBlank { holdTileAction.targetData }
        }
        FullscreenScriptEditorDialog(
            title = if (isDisabledState) "Hold Shell (Disabled state)" else "Hold Shell Command",
            initialScript = initialScript,
            selectedMode = ShellMode.AUTO,
            onDismissAndSave = { updated ->
                uiState.showShellFullscreenEditor = false
                val trimmed = updated.trim()
                onActionConfigured(
                    if (isDisabledState) {
                        holdTileAction.copy(offCommand = trimmed, targetData = trimmed)
                    } else {
                        holdTileAction.copy(onCommand = trimmed, targetData = trimmed)
                    }
                )
            }
        )
    }
}

@Composable
private fun HoldTileTypePickerDialog(
    selectedType: TileType?,
    onDismiss: () -> Unit,
    onSelectType: (TileType) -> Unit
) {
    val typeEntries = listOf(
        Triple(TileType.APPS, "Apps", Icons.Default.Apps),
        Triple(TileType.WEBSITE, "Website", Icons.Default.Language),
        Triple(TileType.SHORTCUT, "Shortcut", Icons.Default.OpenInNew),
        Triple(TileType.ACTIVITY, "Activity", Icons.Default.Extension),
        Triple(TileType.INTENT, "Intent", Icons.Default.Send),
        Triple(TileType.SHELL, "Shell", Icons.Default.Terminal),
        Triple(TileType.FILES, "Files", Icons.Default.InsertDriveFile),
        Triple(TileType.FOLDERS, "Folders", Icons.Default.Folder),
        Triple(TileType.CONTACTS, "Contacts", Icons.Default.Call),
        Triple(TileType.COLLECTION, "Collections", Icons.Default.Collections)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hold Quick Tile Action",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    typeEntries.chunked(2).forEach { rowEntries ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowEntries.forEach { (type, label, icon) ->
                                val isSelected = selectedType == type ||
                                    (type == TileType.APPS && selectedType == TileType.SPLIT_APPS)
                                CompactHoldTileTypeChip(
                                    modifier = Modifier.weight(1f),
                                    title = if (type == TileType.APPS && selectedType == TileType.SPLIT_APPS) "Split Apps" else label,
                                    icon = if (type == TileType.APPS && selectedType == TileType.SPLIT_APPS) Icons.Default.ViewStream else icon,
                                    isSelected = isSelected,
                                    onClick = { onSelectType(type) }
                                )
                            }
                            if (rowEntries.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHoldTileTypeChip(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HoldTileCollectionPickerDialog(
    excludeCollectionId: String?,
    onDismiss: () -> Unit,
    onSelectCollection: (TileItem) -> Unit
) {
    val context = LocalContext.current
    val repo = remember { TileRepository.getInstance(context) }
    val allTiles by repo.tilesFlow.collectAsState()
    val collections = remember(allTiles, excludeCollectionId) {
        allTiles.filter { it.type == TileType.COLLECTION && it.id != excludeCollectionId }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 400.dp)
                .heightIn(max = 380.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Collection", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (collections.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No collections created yet.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(collections, key = { it.id }) { collection ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectCollection(collection) },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Collections,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = collection.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${collection.collectionItemIds.size} tile(s)",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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
