package com.wulinlee.musicmeta

internal const val IMPORTANT_STATUS_DURATION_MILLIS = 1_000L
internal const val BRIEF_STATUS_DURATION_MILLIS = 500L

/**
 * Returns a short, intentional feedback duration for messages worth surfacing.
 *
 * Actionable failures take priority over incidental progress wording. Routine navigation
 * and ongoing work stay silent so a long playlist does not produce a stream of notices.
 */
internal fun statusFeedbackDurationMillis(message: String): Long? {
    val value = message.trim()
    if (value.isBlank()) return null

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
        "未覆盖",
        "尚未加载",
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

    if (value.startsWith("已切换到") && (value.contains("歌单") || value.contains("本地"))) {
        return null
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
        "已排入",
        "已定位",
        "已读取",
        "扫描完成",
        "已恢复",
        "已清理",
        "播放已暂停",
        "播放模式：",
        "本地音乐排序：",
        "歌单歌曲排序：",
        "筛选完成",
        "补全完成",
        "已取消",
        "已开始",
        "已启动",
        "已就绪",
        "立即开始播放",
        "找到 ",
        "完成",
    )
    if (briefMarkers.any(value::contains)) {
        return BRIEF_STATUS_DURATION_MILLIS
    }

    if (value.startsWith("正在") || value.contains("请稍候") || value.contains("正在")) {
        return null
    }
    return null
}
