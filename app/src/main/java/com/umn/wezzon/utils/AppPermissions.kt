package com.umn.wezzon.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Central place to declare and check app permissions.
 * Extend this object when you need more permission groups.
 */
object AppPermissions {

    // Location-related permissions (fine + coarse)
    val Location: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    // In the future you can add more groups here, e.g.:
    // val Notifications = arrayOf(Manifest.permission.POST_NOTIFICATIONS)
    // val Storage = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, ...)

    /** All permissions the app currently cares about. */
    val AllRequired: Array<String>
        get() = Location
    // If you add more groups later, combine them here, e.g.:
    // (Location + Notifications + Storage)

    /**
     * Returns the subset of [permissions] that are NOT yet granted.
     */
    fun getMissingPermissions(
        context: Context,
        permissions: Array<String>
    ): List<String> {
        return permissions.filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
    }
}
