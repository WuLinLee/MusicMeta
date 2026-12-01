package com.wulinlee.musicmeta

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri

/**
 * Narrow platform boundary for the existing preview player.
 *
 * This interface intentionally mirrors only the MediaPlayer operations used by MusicMeta.
 * It does not own queue state, callbacks' business decisions, playback generation, service
 * lifecycle or floating-window state.
 */
internal interface PreviewPlayer {
    val isPlaying: Boolean
    val currentPosition: Int
    val duration: Int

    fun setAudioAttributes(attributes: AudioAttributes)
    fun setOnPreparedListener(listener: (PreviewPlayer) -> Unit)
    fun setOnCompletionListener(listener: (PreviewPlayer) -> Unit)
    fun setOnErrorListener(listener: (PreviewPlayer, what: Int, extra: Int) -> Boolean)

    fun setDataSource(context: Context, uri: Uri)
    fun setDataSource(context: Context, uri: Uri, headers: Map<String, String>)

    fun prepareAsync()
    fun start()
    fun pause()
    fun stop()
    fun seekTo(position: Int)
    fun release()
}

internal fun interface PreviewPlayerFactory {
    fun create(): PreviewPlayer
}

/** Production adapter; the underlying engine remains Android MediaPlayer in Phase 1A. */
internal class AndroidPreviewPlayerFactory : PreviewPlayerFactory {
    override fun create(): PreviewPlayer = AndroidPreviewPlayer(MediaPlayer())
}

private class AndroidPreviewPlayer(
    private val delegate: MediaPlayer,
) : PreviewPlayer {
    override val isPlaying: Boolean
        get() = delegate.isPlaying

    override val currentPosition: Int
        get() = delegate.currentPosition

    override val duration: Int
        get() = delegate.duration

    override fun setAudioAttributes(attributes: AudioAttributes) {
        delegate.setAudioAttributes(attributes)
    }

    override fun setOnPreparedListener(listener: (PreviewPlayer) -> Unit) {
        delegate.setOnPreparedListener { listener(this) }
    }

    override fun setOnCompletionListener(listener: (PreviewPlayer) -> Unit) {
        delegate.setOnCompletionListener { listener(this) }
    }

    override fun setOnErrorListener(listener: (PreviewPlayer, what: Int, extra: Int) -> Boolean) {
        delegate.setOnErrorListener { _, what, extra -> listener(this, what, extra) }
    }

    override fun setDataSource(context: Context, uri: Uri) {
        delegate.setDataSource(context, uri)
    }

    override fun setDataSource(context: Context, uri: Uri, headers: Map<String, String>) {
        delegate.setDataSource(context, uri, headers)
    }

    override fun prepareAsync() {
        delegate.prepareAsync()
    }

    override fun start() {
        delegate.start()
    }

    override fun pause() {
        delegate.pause()
    }

    override fun stop() {
        delegate.stop()
    }

    override fun seekTo(position: Int) {
        delegate.seekTo(position)
    }

    override fun release() {
        delegate.release()
    }
}
