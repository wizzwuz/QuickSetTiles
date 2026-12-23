package com.wizzwuz.quicksettiles.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.wizzwuz.quicksettiles.data.TileRepository
import com.wizzwuz.quicksettiles.model.HoldTileAction
import com.wizzwuz.quicksettiles.model.TileItem
import com.wizzwuz.quicksettiles.model.TileType
import com.wizzwuz.quicksettiles.model.TileVisualState
import com.wizzwuz.quicksettiles.ui.CollectionPopupActivity
import com.wizzwuz.quicksettiles.ui.InternalPluginActivity
import com.wizzwuz.quicksettiles.ui.split.LaunchSplitActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object HoldTileExecutor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun execute(context: Context, tile: TileItem, action: HoldTileAction) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        ProcessManager.onTileTaskStarted()
        var asyncTask = false

        try {
            when (action.type) {
                TileType.APPS -> {
                    val launchIntent = pm.getLaunchIntentForPackage(action.targetData)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startSafely(appContext, launchIntent, "App")
                    } else {
                        showToast(appContext, "App not installed: ${action.targetData}")
                    }
                }

                TileType.WEBSITE -> {
                    try {
                        var url = action.targetData.trim()
                        if (!url.startsWith("http://") && !url.startsWith("https://")) {
                            url = "https://$url"
                        }
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startSafely(appContext, browserIntent, "URL")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to open URL: ${e.message}")
                    }
                }

                TileType.SHORTCUT -> {
                    try {
                        val intent = Intent.parseUri(action.targetData, Intent.URI_INTENT_SCHEME).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startSafely(appContext, intent, "shortcut")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to launch shortcut: ${e.message}")
                    }
                }

                TileType.ACTIVITY -> {
                    try {
                        val comp = ComponentName.unflattenFromString(action.targetData)
                        if (comp == null) {
                            showToast(appContext, "Invalid activity component: ${action.targetData}")
                        } else {
                            val isExported = try {
                                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    pm.getActivityInfo(comp, PackageManager.ComponentInfoFlags.of(0))
                                } else {
                                    @Suppress("DEPRECATION")
                                    pm.getActivityInfo(comp, 0)
                                }
                                info.exported
                            } catch (e: Throwable) {
                                false
                            }

                            val canLaunchDirectly = isExported || comp.packageName == appContext.packageName
                            if (canLaunchDirectly) {
                                val intent = Intent(Intent.ACTION_MAIN).apply {
                                    component = comp
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                startSafely(appContext, intent, "activity")
                            } else {
                                val launchIntent = Intent(appContext, InternalPluginActivity::class.java).apply {
                                    this.action = InternalPluginActivity.ACTION_LAUNCH_ACTIVITY
                                    val targetIntent = Intent(Intent.ACTION_MAIN).apply {
                                        component = comp
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    putExtra(
                                        InternalPluginActivity.EXTRA_INTENT,
                                        targetIntent.toUri(Intent.URI_INTENT_SCHEME)
                                    )
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                                }
                                startSafely(appContext, launchIntent, "activity")
                            }
                        }
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to launch activity: ${e.message}")
                    }
                }

                TileType.INTENT -> {
                    try {
                        val intent = if (action.targetData.startsWith("intent:")) {
                            Intent.parseUri(action.targetData, Intent.URI_INTENT_SCHEME)
                        } else {
                            Intent(action.targetData)
                        }
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startSafely(appContext, intent, "intent")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to execute intent: ${e.message}")
                    }
                }

                TileType.SHELL -> {
                    asyncTask = true
                    scope.launch {
                        try {
                            val repo = TileRepository.getInstance(appContext)
                            val latestTile = repo.getTileById(tile.id) ?: tile
                            val currentAction = latestTile.holdTileAction ?: action
                            val cmdToRun: String
                            if (currentAction.multiShellSteps.isNotEmpty()) {
                                val stepIndex = if (!currentAction.multiShellHasExecutedFirst) {
                                    0
                                } else {
                                    (currentAction.currentMultiShellIndex.coerceAtLeast(0) + 1) % currentAction.multiShellSteps.size
                                }
                                val step = currentAction.multiShellSteps[stepIndex]
                                cmdToRun = step.command
                                val updatedAction = currentAction.copy(
                                    currentMultiShellIndex = stepIndex,
                                    multiShellHasExecutedFirst = true
                                )
                                repo.saveTile(latestTile.copy(holdTileAction = updatedAction))
                            } else {
                                when (currentAction.visualState) {
                                    TileVisualState.TOGGLE -> {
                                        val nextToggleState: Boolean
                                        if (currentAction.currentToggleOn) {
                                            cmdToRun = currentAction.offCommand.ifBlank { currentAction.targetData }
                                            nextToggleState = false
                                        } else {
                                            cmdToRun = currentAction.onCommand.ifBlank { currentAction.targetData }
                                            nextToggleState = true
                                        }
                                        repo.saveTile(
                                            latestTile.copy(
                                                holdTileAction = currentAction.copy(currentToggleOn = nextToggleState)
                                            )
                                        )
                                    }
                                    TileVisualState.ENABLED -> {
                                        cmdToRun = currentAction.onCommand.ifBlank { currentAction.targetData }
                                    }
                                    TileVisualState.DISABLED -> {
                                        cmdToRun = currentAction.offCommand.ifBlank { currentAction.targetData }
                                    }
                                }
                            }

                            val result = ShizukuHelper.executeCommand(cmdToRun)

                            if (currentAction.showPopups && result.output.isNotBlank()) {
                                val lines = result.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                for (line in lines) {
                                    PopupToastHelper.showToast(appContext, line)
                                    if (lines.size > 1) {
                                        delay(1200)
                                    }
                                }
                            }

                            if (result.exitCode != 0) {
                                LogManager.logError(
                                    "HoldTileExecution",
                                    "Hold action for tile '${latestTile.name}' Shell (${result.executionMode}) failed with exit code ${result.exitCode}: ${result.output}"
                                )
                            }
                        } catch (e: Throwable) {
                            LogManager.logError("HoldTileExecution", "Hold shell execution failed", e)
                            showToast(appContext, "Failed to run hold shell command: ${e.message}")
                        } finally {
                            ProcessManager.onTileTaskFinished()
                        }
                    }
                }

                TileType.FILES -> {
                    try {
                        val uri = Uri.parse(action.targetData)
                        val mimeType = appContext.contentResolver.getType(uri) ?: "*/*"
                        val fileIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, mimeType)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startSafely(appContext, fileIntent, "file")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to open file: ${e.message}")
                    }
                }

                TileType.FOLDERS -> {
                    try {
                        val treeUri = Uri.parse(action.targetData)
                        val folderIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(treeUri, "vnd.android.document/root")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startSafely(appContext, folderIntent, "folder")
                    } catch (e: Throwable) {
                        try {
                            val treeUri = Uri.parse(action.targetData)
                            val fallbackIntent = Intent(Intent.ACTION_VIEW, treeUri).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startSafely(appContext, fallbackIntent, "folder")
                        } catch (err: Throwable) {
                            showToast(appContext, "Failed to open folder: ${err.message}")
                        }
                    }
                }

                TileType.COLLECTION -> {
                    try {
                        val intent = Intent(appContext, CollectionPopupActivity::class.java).apply {
                            putExtra("collectionId", action.targetData)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startSafely(appContext, intent, "collection")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to open collection: ${e.message}")
                    }
                }

                TileType.CONTACTS -> {
                    try {
                        val uri = Uri.parse(action.targetData)
                        if (action.targetData.startsWith("smsto:")) {
                            val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            startSafely(appContext, intent, "contact message")
                        } else {
                            try {
                                val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                appContext.startActivity(callIntent)
                            } catch (e: SecurityException) {
                                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                startSafely(appContext, dialIntent, "contact dial")
                            }
                        }
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to open contact: ${e.message}")
                    }
                }

                TileType.SPLIT_APPS -> {
                    try {
                        val intent = Intent(appContext, LaunchSplitActivity::class.java).apply {
                            putExtra(LaunchSplitActivity.EXTRA_SPLIT_DATA, action.targetData)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        }
                        startSafely(appContext, intent, "split apps")
                    } catch (e: Throwable) {
                        showToast(appContext, "Failed to launch split apps: ${e.message}")
                    }
                }
            }
        } finally {
            if (!asyncTask) {
                ProcessManager.onTileTaskFinished()
            }
        }
    }

    private fun startSafely(context: Context, intent: Intent, label: String) {
        try {
            context.startActivity(intent)
        } catch (e: Throwable) {
            LogManager.logError("HoldTileExecutor", "Failed to launch $label", e)
            showToast(context, "Failed to open $label: ${e.message}")
        }
    }

    private fun showToast(context: Context, message: String) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }
}
