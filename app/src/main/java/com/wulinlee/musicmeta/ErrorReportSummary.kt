package com.wulinlee.musicmeta

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException

/**
 * One distinct problem in the in-memory error summary.
 * Repeated occurrences increment count and stageCounts instead of duplicating stack traces.
 */
internal data class ErrorReportSummary(
    val fingerprint: String,
    val exceptionType: String,
    val message: String,
    val stackFrames: List<String>,
    val stageCounts: Map<String, Int>,
    val count: Int = 1,
)


/** A small, synchronized FIFO of safe operational events; it never stores request payloads. */
internal data class RecentOperationEvent(
    val time: String,
    val service: String,
    val platform: String,
    val sourceType: String,
    val operation: String,
    val route: String,
    val result: String,
    val elapsedMillis: Long,
    val attempt: Int = 1,
    val networkPhases: List<NetworkPhaseTiming> = emptyList(),
)

internal object RecentOperationTrace {
    const val MAX_EVENTS = 24
    private val lock = Any()
    private val events = ArrayDeque<RecentOperationEvent>()

    fun start(): Long = System.nanoTime()

    fun record(
        startedAtNanos: Long,
        service: String,
        platform: String,
        operation: String,
        route: String,
        result: String,
        sourceType: String = "网络请求",
        attempt: Int = 1,
        networkPhases: List<NetworkPhaseTiming> = emptyList(),
    ) {
        val elapsed = ((System.nanoTime() - startedAtNanos) / 1_000_000L).coerceAtLeast(0L)
        val event = RecentOperationEvent(
            time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()),
            service = sanitizeService(service),
            platform = sanitizePlatform(platform),
            sourceType = sanitizeSourceType(sourceType),
            operation = sanitizeOperation(operation),
            route = sanitizeRoute(route),
            result = sanitizeOperationResult(result),
            elapsedMillis = elapsed,
            attempt = attempt.coerceIn(1, 9),
            networkPhases = sanitizeNetworkPhases(networkPhases),
        )
        synchronized(lock) {
            events.addLast(event)
            while (events.size > MAX_EVENTS) events.removeFirst()
        }
        DiagnosticLog.write(event)
    }

    fun snapshot(): List<RecentOperationEvent> = synchronized(lock) { events.toList() }

    fun clear() {
        synchronized(lock) { events.clear() }
    }

    internal fun clearForTests() = clear()

    private fun sanitizeService(value: String): String = when (value.trim().lowercase(Locale.ROOT)) {
        "gd studio", "gdstudio", "gd" -> "GD Studio"
        "flac.music.hi.cn", "hi.cn", "flac" -> "hi.cn"
        "local", "本地文件" -> "本地"
        else -> "未知服务"
    }

    private fun sanitizePlatform(value: String): String = when (
        value.trim().lowercase(Locale.ROOT).removePrefix("gd:")
    ) {
        "netease", "wyy" -> "网易云"
        "kuwo" -> "酷我"
        "joox" -> "JOOX"
        "bilibili", "bili" -> "哔哩哔哩"
        "qq", "tencent" -> "QQ音乐"
        "kugou" -> "酷狗"
        "local", "本地" -> "本地"
        else -> "其他平台"
    }

    private fun sanitizeSourceType(value: String): String = when (value.trim().lowercase(Locale.ROOT)) {
        "本地文件", "local" -> "本地文件"
        "在线试听流", "online", "stream" -> "在线试听流"
        else -> "网络请求"
    }

    private fun sanitizeOperation(value: String): String = when (value.trim().lowercase(Locale.ROOT)) {
        "search" -> "search"
        "url" -> "url"
        "pic" -> "pic"
        "lyric" -> "lyric"
        "试听", "preview", "playback" -> "试听"
        else -> "其他操作"
    }

    private fun sanitizeRoute(value: String): String = when (value.trim().lowercase(Locale.ROOT)) {
        "缓存", "cache" -> "缓存"
        "直连", "direct", "h i.cn直连", "hi.cn直连" -> "直连"
        "otter代理", "otter" -> "Otter代理"
        "旧签名镜像", "旧签名接口", "legacy", "legacy mirror" -> "旧签名镜像"
        "mediaplayer", "播放器" -> "MediaPlayer"
        "media3", "mediacontroller", "media controller" -> "Media3"
        "http探测", "流探测", "audio probe" -> "HTTP探测"
        "本地播放器" -> "本地播放器"
        else -> "其他通路"
    }

    private fun sanitizeOperationResult(value: String): String {
        val text = value.trim()
        Regex("""(?i)\bHTTP\s+(\d{3})\b""").find(text)?.let { status ->
            val mime = Regex("""(?i)content-type\s*=\s*([a-z0-9.+-]+/[a-z0-9.+-]+)""")
                .find(text)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
            return "HTTP ${status.groupValues[1]}" + (mime?.let { " · $it" } ?: "")
        }
        Regex("""(?i)API\s*code\s*=\s*(-?\d+)""").find(text)?.let {
            return "API code=${it.groupValues[1]}"
        }
        return when {
            text.contains("自动刷新直链重试") -> "自动刷新直链重试"
            text.contains("开始播放") || text.contains("播放开始") || text.contains("播放已开始") -> "播放开始"
            text.contains("播放失败") || text.contains("试听失败") -> "播放失败"
            text.contains("HTTP探测失败") -> "HTTP探测失败"
            text.contains("DNS", true) || text.contains("域名解析") -> "DNS 失败"
            text.contains("SSL", true) -> "SSL 失败"
            text.contains("timeout", true) || text.contains("超时") -> "超时"
            text.contains("reset", true) || text.contains("重置") -> "连接重置"
            text.contains("取消") -> "已取消"
            text.contains("失败") || text.contains("error", true) -> "失败"
            text.contains("成功") || text.contains("完成") -> "成功"
            else -> "结果未知"
        }
    }

    private fun sanitizeNetworkPhases(values: List<NetworkPhaseTiming>): List<NetworkPhaseTiming> {
        val allowed = setOf("DNS", "TCP", "TLS", "首包", "响应体", "总计")
        val totals = linkedMapOf<String, Long>()
        values.take(8).forEach { timing ->
            if (timing.label !in allowed) return@forEach
            totals[timing.label] = (totals[timing.label] ?: 0L) +
                timing.durationMillis.coerceIn(0L, 10 * 60 * 1000L)
        }
        return totals.map { (label, duration) -> NetworkPhaseTiming(label, duration) }
    }
}

/** Classify a JSON API payload without retaining its body or business message. */
internal fun safeOperationBodyResult(body: String): String {
    val json = runCatching { org.json.JSONObject(body) }.getOrNull()
    if (json != null && json.has("code")) {
        val code = json.optInt("code", 0)
        if (code != 0 && code != 200) return "API code=$code"
    }
    return "HTTP 200"
}

/** Classify a failure for the timeline without retaining the exception text. */
internal fun safeOperationFailureResult(error: Throwable): String {
    val causes = generateSequence(error as Throwable?) { it.cause }.take(12).toList()
    val messages = causes.mapNotNull { it.message }.joinToString(" ")
    Regex("""(?i)API\s*code\s*=\s*(-?\d+)""").find(messages)?.let {
        return "API code=${it.groupValues[1]}"
    }
    Regex("""(?i)HTTP\s+(\d{3})""").find(messages)?.let {
        return "HTTP ${it.groupValues[1]}"
    }
    return when {
        causes.any { it is SocketTimeoutException } || messages.contains("timeout", true) || messages.contains("超时") -> "超时"
        causes.any { it is java.net.UnknownHostException } -> "DNS 失败"
        causes.any { it is javax.net.ssl.SSLException } -> "SSL 失败"
        causes.any { it is java.net.SocketException } -> "连接重置"
        isUserInitiatedCancellation(error) -> "已取消"
        else -> "失败"
    }
}

/** Format the newest operation trail in chronological order without exposing payload data. */
internal fun formatRecentOperationTrace(
    events: List<RecentOperationEvent> = RecentOperationTrace.snapshot(),
): String = buildString {
    appendLine("最近操作轨迹（最多 ${RecentOperationTrace.MAX_EVENTS} 条，已脱敏）")
    if (events.isEmpty()) {
        append("（暂无操作记录）")
    } else {
        events.takeLast(RecentOperationTrace.MAX_EVENTS).forEach { event ->
            appendLine(formatRecentOperationEvent(event))
        }
    }
}

internal fun formatRecentOperationEvent(event: RecentOperationEvent): String = buildString {
    append("${event.time} | ${event.service}/${event.platform} | ${event.sourceType} | ")
    append("${event.operation} | ${event.route} | ${event.result} | ${event.elapsedMillis}ms")
    if (event.attempt > 1) append(" | 重试#${event.attempt}")
    if (event.networkPhases.isNotEmpty()) {
        append(" | ")
        append(event.networkPhases.joinToString(" · ") { phase ->
            "${phase.label}=${phase.durationMillis}ms"
        })
    }
}

/**
 * True only for explicit coroutine cancellation or OkHttp's "Canceled" interruption.
 * SocketTimeoutException is a real timeout and must remain reportable.
 */
internal fun isUserInitiatedCancellation(error: Throwable): Boolean {
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    val pending = java.util.ArrayDeque<Throwable>()
    pending.addLast(error)
    val causes = mutableListOf<Throwable>()
    while (pending.isNotEmpty() && causes.size < 20) {
        val current = pending.removeFirst()
        if (!seen.add(current)) continue
        causes += current
        current.cause?.let { pending.addLast(it) }
        current.suppressed.forEach { pending.addLast(it) }
    }
    if (causes.any { it is CancellationException }) return true
    if (causes.any { it is SocketTimeoutException }) return false
    return causes.any { cause ->
        val message = cause.message.orEmpty().lowercase(Locale.ROOT)
        val isIoCancellation = cause is InterruptedIOException ||
            (cause is IOException && message.contains("cancel"))
        isIoCancellation && (
            message.contains("canceled") ||
                message.contains("cancelled") ||
                message == "cancel" ||
                message == "cancellation"
            )
    }
}

private fun selectReportCause(error: Throwable): Throwable {
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    val chain = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && chain.size < 10 && seen.add(current)) {
        chain += current
        current = current.cause
    }

    // Keep actionable gateway context (endpoint outcomes + operation + source) instead of
    // selecting only the lower-level HTTP cause and discarding the API adapter's diagnostics.
    // Accept the previous wording as well so older wrapped errors remain recognizable.
    chain.lastOrNull {
        val message = it.message.orEmpty()
        (message.contains("GD Studio 公开接口暂时不可用") ||
            message.contains("GD Studio 公开接口失败")) &&
            message.contains("操作=") &&
            (message.contains("平台=") || message.contains("音源="))
    }?.let { return it }

    // Otherwise prefer the deepest HTTP failure so ordinary UI wrappers still merge together.
    return chain.lastOrNull {
        Regex("""\bHTTP\s+\d{3}\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(it.message.orEmpty())
    } ?: chain.lastOrNull { !it.message.isNullOrBlank() } ?: error
}

private fun sanitizeReportMessage(value: String): String {
    // Preserve only the three non-secret state labels emitted by the hi.cn diagnostic.
    // Protect them before the general Cookie redaction, then restore them afterwards.
    val protectedStates = linkedMapOf<String, String>()
    val statePattern = Regex(
        """(?i)会话Cookie\s*=\s*(未提供|完整|不完整)(?=$|[\s,;，；、。)\]}）])""",
    )
    var sanitized = statePattern.replace(value) { match ->
        val placeholder = "\u0000MUSICMETA_SESSION_COOKIE_STATE_${protectedStates.size}\u0000"
        protectedStates[placeholder] = match.value
        placeholder
    }

    sanitized = sanitized
        .replace(Regex("""(?i)https?://\S+"""), "<URL已隐藏>")
        .replace(
            Regex("""(?i)(cookie|authorization|token|api[_-]?key|signature|sign)\s*[:=]\s*[^\s,;]+"""),
            "<敏感字段已隐藏>",
        )
        .replace(Regex("""(?i)([?&](?:s|sign|signature|token|key)=)[^&\s]+""")) {
            it.groupValues[1] + "<已隐藏>"
        }

    protectedStates.forEach { (placeholder, original) ->
        sanitized = sanitized.replace(placeholder, original)
    }
    return sanitized
        .replace(Regex("""[\r\n\t]+"""), " ")
        .trim()
        .take(360)
}

internal fun addErrorReportSummary(
    existing: List<ErrorReportSummary>,
    stage: String,
    error: Throwable,
    maximumDistinctErrors: Int = 10,
): List<ErrorReportSummary> {
    if (isUserInitiatedCancellation(error)) return existing
    val cause = selectReportCause(error)
    val safeMessage = sanitizeReportMessage(cause.message?.takeIf { it.isNotBlank() } ?: cause.javaClass.simpleName)
    val exceptionType = cause.javaClass.simpleName.ifBlank { cause.javaClass.name }
    val fingerprint = exceptionType + "|" + safeMessage.lowercase(Locale.ROOT)
    val existingIndex = existing.indexOfFirst { it.fingerprint == fingerprint }

    if (existingIndex >= 0) {
        val updated = existing.toMutableList()
        val previous = updated[existingIndex]
        val stages = previous.stageCounts.toMutableMap()
        stages[stage] = (stages[stage] ?: 0) + 1
        updated[existingIndex] = previous.copy(
            stageCounts = stages,
            count = previous.count + 1,
        )
        return updated
    }

    val frames = cause.stackTrace.take(5).map { frame ->
        "${frame.className}.${frame.methodName}(${frame.fileName ?: "unknown"}:${frame.lineNumber})"
    }
    val entry = ErrorReportSummary(
        fingerprint = fingerprint,
        exceptionType = exceptionType,
        message = safeMessage,
        stackFrames = frames,
        stageCounts = mapOf(stage to 1),
    )
    return (existing + entry).takeLast(maximumDistinctErrors.coerceAtLeast(1))
}

internal fun formatErrorReportSummary(
    entries: List<ErrorReportSummary>,
    appVersion: String,
    device: String,
    androidVersion: String,
    recentOperations: List<RecentOperationEvent> = RecentOperationTrace.snapshot(),
): String = buildString {
    appendLine("音笺 MusicMeta 错误摘要")
    appendLine("问题类型: ${entries.size}")
    appendLine("发生次数: ${entries.sumOf { it.count }}")
    appendLine("应用版本: $appVersion")
    appendLine("设备: $device")
    appendLine("Android: $androidVersion")
    appendLine("说明: 相同错误已合并；每类只保留一份原因和最多 5 行调用位置。")
    appendLine()

    entries.forEachIndexed { index, entry ->
        appendLine("${index + 1}. ${entry.exceptionType}: ${entry.message}")
        appendLine("   发生次数: ${entry.count}")
        appendLine(
            "   阶段: " + entry.stageCounts.entries.joinToString("、") { (name, count) ->
                if (count > 1) "$name ×$count" else name
            },
        )
        if (entry.stackFrames.isNotEmpty()) {
            appendLine("   关键位置:")
            entry.stackFrames.forEach { appendLine("     at $it") }
        }
        appendLine()
    }
    appendLine()
    append(formatRecentOperationTrace(recentOperations))
}
