package com.example.ui.shortcut

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.example.data.local.AppDatabase
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.SettingsDataStore
import com.example.util.AppLifecycleController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Invisible, no-recents activity triggered by the launcher long-press dynamic shortcut.
 * Executes Activate or Shut down immediately, displays a toast, updates shortcuts/widgets, and finishes.
 */
class ShortcutActionActivity : Activity() {

    companion object {
        const val ACTION_ACTIVATE = "com.example.action.SHORTCUT_ACTIVATE"
        const val ACTION_SHUTDOWN = "com.example.action.SHORTCUT_SHUTDOWN"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val action = intent?.action
        val appCtx = applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        when (action) {
            ACTION_ACTIVATE -> {
                AppActiveStorage.setSuppressInactiveDialogOnce(appCtx, true)
                Toast.makeText(appCtx, "Tasky is active - reminders synced", Toast.LENGTH_SHORT).show()
                scope.launch {
                    val db = AppDatabase.getDatabase(appCtx, this)
                    val settings = SettingsDataStore(appCtx)
                    AppLifecycleController.activateApp(appCtx, db, settings)
                }
            }
            ACTION_SHUTDOWN -> {
                Toast.makeText(appCtx, "Tasky is shut down", Toast.LENGTH_SHORT).show()
                scope.launch {
                    val db = AppDatabase.getDatabase(appCtx, this)
                    val settings = SettingsDataStore(appCtx)
                    AppLifecycleController.shutDownApp(appCtx, db, settings)
                }
            }
        }

        finish()
    }
}
