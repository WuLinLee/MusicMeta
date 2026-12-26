package com.wulinlee.musicmeta

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Accent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.Ink
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SoftAccent
import com.wulinlee.musicmeta.ui.theme.MusicMetaPalette.SubInk

private val lyricTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
private val lyricCreditLineRegex = Regex(
    """^\s*(?:作词|作詞|作曲|编曲|編曲|词曲|詞曲|演唱|演奏|制作人|製作人|制作|製作|监制|監製|混音|母带|母帶|录音|錄音|翻译|翻譯|译者|譯者|歌词翻译|歌詞翻譯|字幕|composer|arranger|producer|translator|translation(?:\s+by)?|translated\s+by|composed\s+by|arranged\s+by|produced\s+by|lyrics?\s+by|music\s+by|lyricist)\s*(?:[:：/\-]\s*|\s+).+""",
    RegexOption.IGNORE_CASE,
)

private fun isLyricCreditLine(text: String): Boolean = lyricCreditLineRegex.containsMatchIn(text.trim())

internal data class TimedLyricLine(val timeMs: Int, val text: String)

/** Parse only rows with explicit LRC timestamps for time-synchronized display. */
internal fun parseTimedLyricLines(raw: String): List<TimedLyricLine> {
    val lines = mutableListOf<TimedLyricLine>()
    for (line in raw.lineSequence()) {
        val matches = lyricTimestampRegex.findAll(line).toList()
        val text = lyricTimestampRegex.replace(line, "").trim()
        if (text.isBlank() || matches.isEmpty()) continue
        for (match in matches) {
            val minutes = match.groupValues[1].toIntOrNull() ?: continue
            val seconds = match.groupValues[2].toIntOrNull() ?: continue
            if (seconds >= 60) continue
            val fraction = match.groupValues.getOrElse(3) { "" }
            val fractionMs = when (fraction.length) {
                1 -> (fraction.toIntOrNull() ?: 0) * 100
                2 -> (fraction.toIntOrNull() ?: 0) * 10
                3 -> fraction.toIntOrNull() ?: 0
                else -> 0
            }
            val timeMs = (minutes * 60 + seconds) * 1_000 + fractionMs
            lines += TimedLyricLine(timeMs, text)
        }
    }
    return lines.sortedBy { it.timeMs }
}

private fun currentTimedLine(lines: List<TimedLyricLine>, positionMs: Int): String =
    lines.lastOrNull { it.timeMs <= positionMs.coerceAtLeast(0) }?.text ?: lines.firstOrNull()?.text.orEmpty()

/**
 * Prefer timestamps on the selected lyrics. Untimed translations use the original timeline
 * when available, mapping rows proportionally if the providers return different row counts.
 * This is display logic only; the underlying lyric text is never removed or rewritten.
 */
internal fun currentLyricLine(
    activeLyrics: String,
    originalLyrics: String,
    positionMs: Int,
    isTranslation: Boolean = false,
): String {
    if (activeLyrics.isBlank()) return ""
    val timed = parseTimedLyricLines(activeLyrics)
    if (timed.isNotEmpty()) {
        // Filter only clearly labeled credits for display; never rewrite the underlying raw lyrics.
        return currentTimedLine(timed.filterNot { isLyricCreditLine(it.text) }, positionMs)
    }

    val plain = activeLyrics.lineSequence()
        .map { lyricTimestampRegex.replace(it, "").trim() }
        .filter { it.isNotBlank() && !isLyricCreditLine(it) }
        .toList()
    if (plain.isEmpty()) return ""

    if (isTranslation) {
        val originalTimed = parseTimedLyricLines(originalLyrics).filterNot { isLyricCreditLine(it.text) }
        if (originalTimed.isNotEmpty()) {
            // Translation providers often return plain translated text with a different number
            // of rows than the original LRC (credits, merged verses, etc.). Map the active
            // original timestamp row proportionally onto the translation rows rather than
            // pinning the translation to row zero or dropping credit lines.
            val originalIndex = originalTimed.indexOfLast { it.timeMs <= positionMs.coerceAtLeast(0) }
                .coerceAtLeast(0)
            val translatedIndex = ((originalIndex.toLong() * plain.size) / originalTimed.size)
                .toInt().coerceIn(0, plain.lastIndex)
            return plain[translatedIndex]
        }
        // No reliable timeline is available: preserve the translation and show its first line.
    }
    return plain.first()
}


/**
 * Builds visible lyric rows from the existing LRC parser. Plain translations borrow the original
 * LRC timestamps using the same proportional mapping as [currentLyricLine].
 */
internal fun lyricsTimelineLines(
    activeLyrics: String,
    originalLyrics: String,
    isTranslation: Boolean,
): List<TimedLyricLine> {
    if (activeLyrics.isBlank()) return emptyList()
    val timed = parseTimedLyricLines(activeLyrics).filterNot { isLyricCreditLine(it.text) }
    if (timed.isNotEmpty()) return timed

    val plain = activeLyrics.lineSequence()
        .map { lyricTimestampRegex.replace(it, "").trim() }
        .filter { it.isNotBlank() && !isLyricCreditLine(it) }
        .toList()
    if (plain.isEmpty()) return emptyList()

    if (isTranslation) {
        val originalTimed = parseTimedLyricLines(originalLyrics).filterNot { isLyricCreditLine(it.text) }
        if (originalTimed.isNotEmpty()) {
            return plain.mapIndexed { index, text ->
                val originalIndex = (
                    (index.toLong() * originalTimed.size + plain.size - 1) / plain.size
                ).toInt().coerceIn(0, originalTimed.lastIndex)
                TimedLyricLine(originalTimed[originalIndex].timeMs, text)
            }
        }
    }
    return plain.map { TimedLyricLine(-1, it) }
}

/**
 * Scrollable lyric rows for NowPlayingSheet. It reuses the same LRC parser and active-line
 * mapping as the existing playback / floating lyric display; tapping a timestamp seeks playback.
 */
@Composable
internal fun LyricsTimeline(
    originalLyrics: String,
    translatedLyrics: String,
    positionMs: Int,
    showTranslation: Boolean,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeLyrics = if (showTranslation && translatedLyrics.isNotBlank()) translatedLyrics else originalLyrics
    val isTranslation = showTranslation && translatedLyrics.isNotBlank()
    val rows = remember(activeLyrics, originalLyrics, isTranslation) {
        lyricsTimelineLines(activeLyrics, originalLyrics, isTranslation)
    }
    val currentLine = currentLyricLine(
        activeLyrics = activeLyrics,
        originalLyrics = originalLyrics,
        positionMs = positionMs + 180,
        isTranslation = isTranslation,
    )
    val activeIndex = rows.indexOfLast { row ->
        row.text == currentLine && (row.timeMs < 0 || row.timeMs <= positionMs + 180)
    }.coerceAtLeast(0)
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex, rows.size) {
        if (rows.isNotEmpty()) listState.animateScrollToItem(activeIndex)
    }

    if (rows.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "暂未找到歌词",
                modifier = Modifier.padding(vertical = 28.dp),
                color = SubInk,
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
            )
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(rows, key = { index, row -> "$index-${row.timeMs}-${row.text}" }) { index, row ->
                val selected = index == activeIndex
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (row.timeMs >= 0) Modifier.clickable { onSeek(row.timeMs) } else Modifier),
                    color = if (selected) SoftAccent else androidx.compose.ui.graphics.Color.Transparent,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (row.timeMs >= 0) {
                            Text(
                                formatLyricsTimelineTime(row.timeMs),
                                modifier = Modifier.width(42.dp),
                                color = if (selected) Accent else SubInk,
                                fontSize = 10.sp,
                                textAlign = TextAlign.End,
                            )
                        }
                        Text(
                            row.text,
                            color = if (selected) Accent else Ink,
                            fontSize = if (selected) 14.sp else 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }
        }
    }
}

private fun formatLyricsTimelineTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1_000
    return (seconds / 60).toString() + ":" + (seconds % 60).toString().padStart(2, '0')
}
