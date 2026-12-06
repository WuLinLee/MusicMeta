package com.wulinlee.musicmeta

internal const val IMPORTANT_STATUS_DURATION_MILLIS = 1_000L
internal const val BRIEF_STATUS_DURATION_MILLIS = 500L

/**
 * Returns a short, intentional feedback duration for messages worth surfacing.
 *
 * Progress chatter and routine internal state updates stay silent. Actionable failures
 * remain visible slightly longer than compact confirmations.
 */
internal fun statusFeedbackDurationMillis(message: String): Long? {
    val value = message.trim()
    if (value.isBlank()) return null

    if (value.startsWith("正在") || value.contains("请稍候") || value.contains("正在")) {
        return null
    }
    if (value.startsWith("已切换到") && (value.contains("歌单") || value.contains("本地"))) {
        return null
    }

    val importantMarkers = listOf(
        "失败",
        "错误",
        "无法",
        "未能",
        "未授予",
        "未授权",
        "未找到",
        "暂无",
        "没有找到",
        "没有可用",
        "暂不可用",
        "不支持",
        "缺少",
        "请检查",
        "请输入",
        "请先",
        "未修改",
        "未加入",
        "无效",
        "超时",
        "拒绝",
        "尚未准备好",
        "未完成",
        "异常",
        "需要先",
        "下载完成",
        "已保存到",
    )
    if (importantMarkers.any(value::contains)) {
        return IMPORTANT_STATUS_DURATION_MILLIS
    }

    val briefMarkers = listOf(
        "已复制",
        "已切换",
        "已开启",
        "已关闭",
        "已完成",
        "已保存",
        "已设置",
        "已加入",
        "已将",
        "已定位",
        "已读取",
        "扫描完成",
        "已恢复",
        "已清理",
        "播放已暂停",
        "播放模式：",
        "本地音乐排序：",
        "歌单歌曲排序：",
        "已将",
        "筛选完成",
        "补全完成",
        "已排入",
        "已取消",
        "已开始",
        "已启动",
        "已就绪",
        "完成",
    )
    return if (briefMarkers.any(value::contains)) BRIEF_STATUS_DURATION_MILLIS else null
}
