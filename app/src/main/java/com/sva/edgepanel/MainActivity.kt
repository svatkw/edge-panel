package com.sva.edgepanel

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings

class MainActivity : Activity() {

    override fun onResume() {
        super.onResume()
        val pkg = Uri.parse("package:$packageName")
        when {
            !Settings.canDrawOverlays(this) ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))

            !Settings.System.canWrite(this) ->
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg))

            else -> {
                startForegroundService(Intent(this, PanelService::class.java))
                finish()
            }
        }
    }
}
