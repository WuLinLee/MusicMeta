package com.wulinlee.musicmeta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusFeedbackPolicyTest {
    @Test
    fun actionableFailuresStayVisibleForOneSecond() {
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("下载失败：网络暂时不可用"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("未授予读取音频权限；请检查系统设置"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("下载完成：《测试歌曲》已保存至音乐目录"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("需要先授予显示在其他应用上层的权限"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("无法确认唯一匹配项，请手动选择"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("排入下一首失败：播放服务正在恢复，请稍后重试"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("当前播放曲目已变化，未覆盖新的下一首排队请求。"),
        )
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("目标曲目尚未加载，请先重新同步。"),
        )
    }

    @Test
    fun conciseActionConfirmationsStayVisibleForHalfASecond() {
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("已复制歌曲和艺人"))
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("播放模式：顺序播放"))
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("找到 4 个候选版本，请核对歌手和专辑。"))
        assertEquals(
            BRIEF_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("当前没有正在播放的歌曲，立即开始播放《测试歌曲》。"),
        )
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("本地音乐扫描完成，共 120 首"))
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("歌单歌曲排序：加入时间：新到旧"))
        assertEquals(
            BRIEF_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("已将《测试歌曲》排入下一首，当前歌曲结束后播放。"),
        )
        assertEquals(
            BRIEF_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("已将本地歌曲《测试歌曲》排入下一首，当前歌曲结束后播放。"),
        )
        assertEquals(BRIEF_STATUS_DURATION_MILLIS, statusFeedbackDurationMillis("已定位到歌单歌曲：测试歌曲"))
    }

    @Test
    fun sourceUnavailableAndSessionReadyStatesAreVisible() {
        assertEquals(
            IMPORTANT_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("GD Studio 暂无可用候选音源"),
        )
        assertEquals(
            BRIEF_STATUS_DURATION_MILLIS,
            statusFeedbackDurationMillis("下载站会话 Cookie 已就绪，请重新搜索"),
        )
    }

    @Test
    fun progressAndUnclassifiedChatterStaySilent() {
        assertNull(statusFeedbackDurationMillis("正在加载更多歌曲……"))
        assertNull(statusFeedbackDurationMillis("已确认歌曲，正在解析试听地址……"))
        assertNull(statusFeedbackDurationMillis("当前任务还没完成，请稍候。"))
        assertNull(statusFeedbackDurationMillis("已经是歌单最后一首。"))
        assertNull(statusFeedbackDurationMillis("已切换到红心歌单。"))
        assertNull(statusFeedbackDurationMillis("已载入更多歌曲。"))
        assertNull(statusFeedbackDurationMillis(""))
        assertNull(statusFeedbackDurationMillis("一个没有实际操作结果的状态文本"))
    }
}
