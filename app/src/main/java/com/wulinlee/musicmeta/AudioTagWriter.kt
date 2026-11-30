package com.wulinlee.musicmeta

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.io.IOException

object AudioTagWriter {
    fun write(
        file: File,
        track: MusicTrack,
        assets: TrackAssets,
        lyrics: String? = assets.bilingualLyrics,
        includeCover: Boolean = true,
    ) {
        val audioFile = try {
            AudioFileIO.read(file)
        } catch (e: Exception) {
            throw IOException("音频格式暂不支持写入内嵌标签：${file.extension}", e)
        }
        val tag: Tag = audioFile.tag ?: audioFile.createDefaultTag().also { audioFile.tag = it }
        setField(tag, FieldKey.TITLE, track.title)
        setField(tag, FieldKey.ARTIST, track.artists)
        if (track.album.isNotBlank()) setField(tag, FieldKey.ALBUM, track.album)
        if (!lyrics.isNullOrBlank()) {
            tag.setField(tag.createField(FieldKey.LYRICS, lyrics))
        }
        val cover = assets.coverBytes
        if (includeCover && cover != null && cover.isNotEmpty()) {
            val artwork = ArtworkFactory.getNew()
            artwork.binaryData = cover
            artwork.mimeType = detectImageMime(cover, assets.coverMimeType)
            artwork.pictureType = 3
            tag.setField(artwork)
        }
        try {
            audioFile.commit()
        } catch (e: Exception) {
            throw IOException("标签保存失败：${e.message ?: "未知错误"}", e)
        }
    }

    private fun setField(tag: Tag, key: FieldKey, value: String) {
        if (value.isBlank()) return
        tag.setField(tag.createField(key, value))
    }

    internal fun detectImageMime(data: ByteArray, reported: String?): String = when {
        data.size >= 3 && data[0] == 0xff.toByte() && data[1] == 0xd8.toByte() -> "image/jpeg"
        data.size >= 8 && data.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) -> "image/png"
        else -> reported?.substringBefore(';')?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
    }
}
