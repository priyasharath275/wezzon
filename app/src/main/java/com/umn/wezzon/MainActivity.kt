package com.umn.wezzon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.umn.wezzon.permissions.AppPermissions
import com.umn.wezzon.ui.WezzOnApp

/**
 * The main entry point for the WezzOn application.
 * This activity handles the initial setup, including edge-to-edge display,
 * permission requests, and setting up the root Compose UI.
 */
class MainActivity : ComponentActivity() {

    /**
     * A generic launcher to handle multiple permission requests.
     * The result contains a map of permissions and their grant status.
     */
    private val permissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            // You can inspect which permissions were granted if needed:
            // val allGranted = result.values.all { it }
            // For now we don't do anything special here.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Enable edge-to-edge display to allow content to be drawn behind system bars
        enableEdgeToEdge()

        // Check and request any missing permissions required by the app (e.g., Location)
        requestAppPermissions()

        // MainActivity delegates all UI logic to the WezzOnApp composable.
        setContent {
            WezzOnApp()
        }
    }

    /**
     * Identifies any missing permissions from the [AppPermissions.AllRequired] list
     * and triggers the system permission dialog if necessary.
     */
    private fun requestAppPermissions() {
        // Compute which of our required permissions are still missing
        val missing = AppPermissions.getMissingPermissions(
            context = this,
            permissions = AppPermissions.AllRequired
        )

        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing.toTypedArray())
        }
    }
}
