package adnsson.musicplayer.player.extractor

import androidx.media3.extractor.ExtractorInput
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun le(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

internal fun ExtractorInput.readBytes(length: Int): ByteArray =
    ByteArray(length).also { readFully(it, 0, length) }

/** Mengisi [target]; false jika file habis sebelum penuh. */
internal fun ExtractorInput.tryRead(target: ByteArray, offset: Int = 0): Boolean = try {
    readFully(target, offset, target.size - offset, true)
} catch (_: EOFException) {
    false
}

/** Header 16 byte yang dibaca patch ffmpeg_jni.cc, diikuti extradata codec. */
internal fun codecData(
    channels: Int,
    bits: Int,
    sampleRate: Int,
    blockAlign: Int,
    bitRate: Int,
    extra: ByteArray
): ByteArray = ByteBuffer.allocate(16 + extra.size).order(ByteOrder.LITTLE_ENDIAN)
    .putShort(channels.toShort()).putShort(bits.toShort())
    .putInt(sampleRate).putInt(blockAlign).putInt(bitRate)
    .put(extra).array()
