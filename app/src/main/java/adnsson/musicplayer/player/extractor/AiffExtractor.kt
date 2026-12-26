package adnsson.musicplayer.player.extractor

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

@UnstableApi
class AiffExtractor : Extractor {

    private var extractorOutput: ExtractorOutput? = null
    private var trackOutput: TrackOutput? = null

    private var isAifc = false
    private var isLittleEndian = false
    private var channels = 0
    private var sampleRate = 44100
    private var bitsPerSample = 16
    private var bytesPerSample = 2
    private var blockAlign = 4

    private var dataStartPosition = -1L
    private var dataSize = -1L
    private var bytesReadFromData = 0L
    private var headerParsed = false

    private val scratch = ByteArray(8192)

    override fun sniff(input: ExtractorInput): Boolean {
        val header = ByteArray(12)
        if (!input.peekFully(header, 0, 12, true)) return false
        val form = String(header, 0, 4, Charsets.US_ASCII)
        val type = String(header, 8, 4, Charsets.US_ASCII)
        return form == "FORM" && (type == "AIFF" || type == "AIFC")
    }

    override fun init(output: ExtractorOutput) {
        extractorOutput = output
        trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (!headerParsed) {
            parseHeaders(input)
            headerParsed = true
        }

        if (input.position < dataStartPosition) {
            input.skipFully((dataStartPosition - input.position).toInt())
        }

        val remaining = dataSize - bytesReadFromData
        if (remaining <= 0L) {
            return Extractor.RESULT_END_OF_INPUT
        }

        val maxRead = min(scratch.size.toLong(), remaining).toInt()
        val alignedTarget = (maxRead / blockAlign) * blockAlign
        if (alignedTarget <= 0) {
            return Extractor.RESULT_END_OF_INPUT
        }

        var totalRead = input.read(scratch, 0, alignedTarget)
        if (totalRead == C.RESULT_END_OF_INPUT) {
            return Extractor.RESULT_END_OF_INPUT
        }

        // Lengkapi sisa byte jika input.read() mengembalikan potongan yang tidak habis dibagi blockAlign
        val remainder = totalRead % blockAlign
        if (remainder != 0) {
            val needed = blockAlign - remainder
            if (!input.readFully(scratch, totalRead, needed, true)) {
                totalRead -= remainder
            } else {
                totalRead += needed
            }
        }

        if (totalRead <= 0) {
            return Extractor.RESULT_END_OF_INPUT
        }

        if (!isLittleEndian && bytesPerSample > 1) {
            swapEndianInPlace(scratch, totalRead, bytesPerSample)
        }

        val currentFrame = bytesReadFromData / blockAlign
        val timeUs = (currentFrame * C.MICROS_PER_SECOND) / sampleRate

        trackOutput?.sampleData(ParsableByteArray(scratch, totalRead), totalRead)
        trackOutput?.sampleMetadata(
            timeUs,
            C.BUFFER_FLAG_KEY_FRAME,
            totalRead,
            0,
            null
        )

        bytesReadFromData += totalRead
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        if (!headerParsed || blockAlign <= 0) {
            bytesReadFromData = 0L
            return
        }
        val targetFrame = (timeUs.coerceAtLeast(0L) * sampleRate) / C.MICROS_PER_SECOND
        val alignedByteOffset = (targetFrame * blockAlign).coerceIn(0L, dataSize)
        bytesReadFromData = alignedByteOffset
    }

    override fun release() {
        extractorOutput = null
        trackOutput = null
    }

    private fun parseHeaders(input: ExtractorInput) {
        val formHeader = ByteArray(12)
        input.readFully(formHeader, 0, 12)
        val formId = String(formHeader, 0, 4, Charsets.US_ASCII)
        val formType = String(formHeader, 8, 4, Charsets.US_ASCII)
        if (formId != "FORM" || (formType != "AIFF" && formType != "AIFC")) {
            throw ParserException.createForMalformedContainer("Invalid AIFF header", null)
        }
        isAifc = formType == "AIFC"

        val chunkHeader = ByteArray(8)
        var foundComm = false
        var foundSsnd = false

        while (!foundSsnd) {
            input.readFully(chunkHeader, 0, 8)
            val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL

            when (chunkId) {
                "COMM" -> {
                    val commData = ByteArray(chunkSize.toInt())
                    input.readFully(commData, 0, commData.size)
                    val buf = ByteBuffer.wrap(commData).order(ByteOrder.BIG_ENDIAN)

                    channels = buf.short.toInt() and 0xFFFF
                    buf.int // numSampleFrames
                    bitsPerSample = buf.short.toInt() and 0xFFFF

                    val exp = buf.short.toInt() and 0xFFFF
                    val mantissa = buf.long
                    sampleRate = parseExtended80(exp, mantissa).toInt().coerceAtLeast(8000)

                    if (isAifc && commData.size >= 22) {
                        val compType = String(commData, 18, 4, Charsets.US_ASCII)
                        when (compType) {
                            "NONE" -> isLittleEndian = false
                            "sowt" -> isLittleEndian = true
                            else -> throw ParserException.createForUnsupportedContainerFeature(
                                "Unsupported AIFC compression: $compType"
                            )
                        }
                    }
                    if ((chunkSize and 1L) != 0L) {
                        input.skipFully(1)
                    }
                    foundComm = true
                }

                "SSND" -> {
                    if (!foundComm) {
                        throw ParserException.createForMalformedContainer("SSND chunk before COMM chunk", null)
                    }
                    val ssndHeader = ByteArray(8)
                    input.readFully(ssndHeader, 0, 8)
                    val ssndBuf = ByteBuffer.wrap(ssndHeader).order(ByteOrder.BIG_ENDIAN)
                    val offset = ssndBuf.int.toLong() and 0xFFFFFFFFL
                    ssndBuf.int // blockSize

                    if (offset > 0) {
                        input.skipFully(offset.toInt())
                    }

                    dataStartPosition = input.position
                    dataSize = (chunkSize - 8L - offset).coerceAtLeast(0L)
                    foundSsnd = true
                }

                else -> {
                    val skipBytes = chunkSize + (chunkSize and 1L)
                    input.skipFully(skipBytes.toInt())
                }
            }
        }

        bytesPerSample = (bitsPerSample + 7) / 8
        blockAlign = (channels * bytesPerSample).coerceAtLeast(1)

        val pcmEncoding = when (bitsPerSample) {
            8 -> C.ENCODING_PCM_8BIT
            16 -> C.ENCODING_PCM_16BIT
            24 -> C.ENCODING_PCM_24BIT
            32 -> C.ENCODING_PCM_32BIT
            else -> throw ParserException.createForUnsupportedContainerFeature(
                "Unsupported AIFF bit depth: $bitsPerSample"
            )
        }

        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(channels)
            .setSampleRate(sampleRate)
            .setPcmEncoding(pcmEncoding)
            .setMaxInputSize(scratch.size)
            .setAverageBitrate(sampleRate * blockAlign * 8)
            .build()

        trackOutput?.format(format)

        val totalFrames = dataSize / blockAlign
        val durationUs = (totalFrames * C.MICROS_PER_SECOND) / sampleRate
        extractorOutput?.seekMap(AiffSeekMap(durationUs, dataStartPosition, blockAlign, sampleRate, dataSize))
        extractorOutput?.endTracks()
    }

    private fun swapEndianInPlace(buffer: ByteArray, length: Int, sampleBytes: Int) {
        var i = 0
        when (sampleBytes) {
            2 -> while (i + 1 < length) {
                val b0 = buffer[i]
                buffer[i] = buffer[i + 1]
                buffer[i + 1] = b0
                i += 2
            }
            3 -> while (i + 2 < length) {
                val b0 = buffer[i]
                buffer[i] = buffer[i + 2]
                buffer[i + 2] = b0
                i += 3
            }
            4 -> while (i + 3 < length) {
                val b0 = buffer[i]
                val b1 = buffer[i + 1]
                buffer[i] = buffer[i + 3]
                buffer[i + 1] = buffer[i + 2]
                buffer[i + 2] = b1
                buffer[i + 3] = b0
                i += 4
            }
        }
    }

    private fun parseExtended80(exponentRaw: Int, mantissa: Long): Double {
        val sign = if ((exponentRaw and 0x8000) != 0) -1.0 else 1.0
        val exponent = exponentRaw and 0x7FFF
        if (exponent == 0 && mantissa == 0L) return 0.0
        if (exponent == 0x7FFF) return Double.NaN
        val unsignedMantissa = (mantissa ushr 1).toDouble() * 2.0 + (mantissa and 1L).toDouble()
        return sign * Math.scalb(unsignedMantissa, exponent - 16383 - 63)
    }

    private class AiffSeekMap(
        private val durationUs: Long,
        private val dataStart: Long,
        private val blockAlign: Int,
        private val sampleRate: Int,
        private val dataSize: Long
    ) : SeekMap {
        override fun isSeekable(): Boolean = true
        override fun getDurationUs(): Long = durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val clampedTimeUs = timeUs.coerceIn(0L, durationUs)
            val frame = (clampedTimeUs * sampleRate) / C.MICROS_PER_SECOND
            val byteOffset = (frame * blockAlign).coerceIn(0L, dataSize)
            val actualTimeUs = ((byteOffset / blockAlign) * C.MICROS_PER_SECOND) / sampleRate
            val point = SeekPoint(actualTimeUs, dataStart + byteOffset)
            return SeekMap.SeekPoints(point)
        }
    }
}
