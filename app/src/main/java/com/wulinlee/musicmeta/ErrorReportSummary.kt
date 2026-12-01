package com.wulinlee.musicmeta

import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale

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

private fun selectReportCause(error: Throwable): Throwable {
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    val chain = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && chain.size < 10 && seen.add(current)) {
        chain += current
        current = current.cause
    }

    // Prefer the deepest HTTP failure so UI wrappers from search / preview share one entry.
    return chain.lastOrNull {
        Regex("""\\bHTTP\\s+\\d{3}\\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(it.message.orEmpty())
    } ?: chain.lastOrNull { !it.message.isNullOrBlank() } ?: error
}

private fun sanitizeReportMessage(value: String): String =
    value.replace(Regex("""(?i)https?://\\S+"""), "<URL已隐藏>")
        .replace(
            Regex("""(?i)(cookie|authorization|token|api[_-]?key|signature|sign)\\s*[:=]\\s*[^\\s,;]+"""),
            "<敏感字段已隐藏>",
        )
        .replace(Regex("""(?i)([?&](?:s|sign|signature|token|key)=)[^&\\s]+""")) {
            it.groupValues[1] + "<已隐藏>"
        }
        .replace(Regex("""[\\r\\n\\t]+"""), " ")
        .trim()
        .take(360)

internal fun addErrorReportSummary(
    existing: List<ErrorReportSummary>,
    stage: String,
    error: Throwable,
    maximumDistinctErrors: Int = 10,
): List<ErrorReportSummary> {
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
}
