package com.wizzwuz.quicksettiles.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import com.wizzwuz.quicksettiles.data.TileRepository
import com.wizzwuz.quicksettiles.model.HoldTileMode
import com.wizzwuz.quicksettiles.util.HoldTileExecutor
import com.wizzwuz.quicksettiles.util.TileEditChannel

/**
 * Translucent trampoline activity that receives QS tile long-press (ACTION_QS_TILE_PREFERENCES).
 * Runs custom hold actions without flashing MainActivity, or opens MainActivity to Edit Tile.
 */
class TilePreferencesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handlePreferencesIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePreferencesIntent(intent)
    }

    private fun handlePreferencesIntent(incoming: Intent?) {
        if (incoming?.action != TileService.ACTION_QS_TILE_PREFERENCES) {
            cleanFinish()
            return
        }

        val component = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            incoming.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
        } else {
            @Suppress("DEPRECATION")
            incoming.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME)
        }
        val slot = component?.className?.substringAfter("QuickTileService")?.toIntOrNull()
        val repo = TileRepository.getInstance(this)
        val tile = if (slot != null) repo.getTileBySlot(slot) else null

        if (tile != null && tile.holdTileMode == HoldTileMode.CUSTOM && tile.holdTileAction != null) {
            val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val isLocked = keyguard?.isKeyguardLocked == true
            if (isLocked && !tile.allowOnLockScreen) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguard != null) {
                    keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            cleanFinish()
                        }

                        override fun onDismissCancelled() {
                            cleanFinish()
                        }

                        override fun onDismissError() {
                            cleanFinish()
                        }
                    })
                    return
                }
                cleanFinish()
                return
            }

            HoldTileExecutor.execute(this, tile, tile.holdTileAction)
            cleanFinish()
            return
        }

        // Default ("Edit Tile"): open MainActivity straight to the held tile's edit screen
        if (slot != null) {
            TileEditChannel.requestEditSlot(slot)
        }
        val editIntent = Intent(this, MainActivity::class.java).apply {
            action = TileService.ACTION_QS_TILE_PREFERENCES
            if (component != null) {
                putExtra(Intent.EXTRA_COMPONENT_NAME, component)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(editIntent)
        cleanFinish()
    }

    private fun cleanFinish() {
        if (!isFinishing && !isDestroyed) {
            finish()
            overridePendingTransition(0, 0)
        }
    }
}
