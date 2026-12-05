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

internal data class SystemManagedPermissionRequirement(
    val permissionName: String,
    val title: String,
    val description: String,
)

internal fun systemManagedPermissionRequirements(
    declaredPermissions: Set<String>,
    apiLevel: Int,
): List<SystemManagedPermissionRequirement> = buildList {
    if ("android.permission.INTERNET" in declaredPermissions) {
        add(
            SystemManagedPermissionRequirement(
                permissionName = "android.permission.INTERNET",
                title = "网络访问",
                description = "用于在线搜索、音源解析和获取歌曲信息；普通权限，由系统自动授予。",
            ),
        )
    }
    if ("android.permission.FOREGROUND_SERVICE" in declaredPermissions) {
        add(
            SystemManagedPermissionRequirement(
                permissionName = "android.permission.FOREGROUND_SERVICE",
                title = "前台服务",
                description = "用于持续播放媒体或执行后台任务；系统管理，无需单独开启。",
            ),
        )
    }
    if (apiLevel >= 34 && "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" in declaredPermissions) {
        add(
            SystemManagedPermissionRequirement(
                permissionName = "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                title = "媒体播放前台服务",
                description = "Android 14+ 的媒体播放服务类型声明，由系统检查，不是用户可手动开关的权限。",
            ),
        )
    }
    if (apiLevel >= 34 && "android.permission.FOREGROUND_SERVICE_DATA_SYNC" in declaredPermissions) {
        add(
            SystemManagedPermissionRequirement(
                permissionName = "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
                title = "后台数据同步前台服务",
                description = "Android 14+ 的下载 / 数据同步服务类型声明，由系统检查，不是用户可手动开关的权限。",
            ),
        )
    }
}

internal fun shouldOpenAppPermissionSettings(
    isGranted: Boolean,
    requestedBefore: Boolean,
    shouldShowRationale: Boolean,
): Boolean = !isGranted && requestedBefore && !shouldShowRationale
