package com.example.sdkcollectorlab.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class PermissionStatusProvider(private val context: Context) {

    fun snapshot(): List<PermissionStatus> {
        return trackedPermissions.map { permission ->
            PermissionStatus(
                permission = permission,
                granted = ContextCompat.checkSelfPermission(
                    context,
                    permission,
                ) == PackageManager.PERMISSION_GRANTED,
            )
        }
    }

    companion object {
        val trackedPermissions = listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }
}
