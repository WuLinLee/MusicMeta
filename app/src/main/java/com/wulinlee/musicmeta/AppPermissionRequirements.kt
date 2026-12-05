package com.wulinlee.musicmeta

internal data class RuntimePermissionRequirements(
    val audioReadPermission: String,
    val notificationsPermission: String?,
)

internal fun runtimePermissionRequirements(apiLevel: Int): RuntimePermissionRequirements =
    RuntimePermissionRequirements(
        audioReadPermission = if (apiLevel >= 33) {
            "android.permission.READ_MEDIA_AUDIO"
        } else {
            "android.permission.READ_EXTERNAL_STORAGE"
        },
        notificationsPermission = if (apiLevel >= 33) {
            "android.permission.POST_NOTIFICATIONS"
        } else {
            null
        },
    )

internal fun shouldOpenAppPermissionSettings(
    isGranted: Boolean,
    requestedBefore: Boolean,
    shouldShowRationale: Boolean,
): Boolean = !isGranted && requestedBefore && !shouldShowRationale
