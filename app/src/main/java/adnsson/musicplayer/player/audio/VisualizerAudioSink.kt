package adnsson.musicplayer.player.audio

import adnsson.musicplayer.ui.components.player.AudioFrequencyState
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Menjaga visualizer tetap bergerak di jalur float output. Di jalur itu Media3 melewati
 * AudioProcessor untuk PCM hi-res, sehingga BiquadEqualizerProcessor tidak menerima datanya.
 */
@OptIn(UnstableApi::class)
class VisualizerAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {

    private var sampleRate = 0
    private var channelCount = 0
    private var encoding = C.ENCODING_INVALID

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        sampleRate = inputFormat.sampleRate
        channelCount = inputFormat.channelCount
        // PCM 16-bit tetap dianalisis oleh processor EQ, jadi di sini hanya hi-res.
        encoding = when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> inputFormat.pcmEncoding
            else -> C.ENCODING_INVALID
        }
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (encoding != C.ENCODING_INVALID) {
            AudioFrequencyState.analyzePcm(buffer, sampleRate, channelCount, encoding)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
}
