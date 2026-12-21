package com.example.service

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity

class NightLiteTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileVisual()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            val openApp = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(
                    android.app.PendingIntent.getActivity(
                        this,
                        201,
                        openApp,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(openApp)
            }
            return
        }

        val active = DimmerController.runtimeState.value.isActive
        if (active) {
            DimmerController.stopOverlay(this)
        } else {
            DimmerController.startOrUpdateOverlay(this)
        }
        syncTileVisual(overrideActive = !active)
    }

    private fun syncTileVisual(overrideActive: Boolean? = null) {
        val tile = qsTile ?: return
        val hasPerm = Settings.canDrawOverlays(this)
        val isActive = overrideActive ?: DimmerController.runtimeState.value.isActive

        tile.state = when {
            !hasPerm -> Tile.STATE_INACTIVE
            isActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasPerm -> "Setup needed"
                isActive -> "On"
                else -> "Off"
            }
        }
        tile.updateTile()
    }
}
