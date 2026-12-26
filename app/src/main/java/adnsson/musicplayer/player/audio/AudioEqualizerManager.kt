package adnsson.musicplayer.player.audio

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqPreset(
    val name: String,
    val preampDb: Float,
    val bandsDb: List<Float>
)

data class EqualizerUiState(
    /** Status efektif: false bila dikunci oleh bit-perfect walau pengguna sebelumnya menyalakannya. */
    val isEnabled: Boolean = false,
    /** true saat jalur USB bit-perfect aktif: EQ tidak berfungsi dan tidak bisa diaktifkan. */
    val isLocked: Boolean = false,
    val preampDb: Float = 0f,
    val bandLevelsDb: List<Float> = List(10) { 0f },
    val activePresetName: String = "Flat"
)

@OptIn(UnstableApi::class)
class AudioEqualizerManager(context: Context) {

    companion object {
        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31.25f, 62.5f, 125f, 250f, 500f,
            1000f, 2000f, 4000f, 8000f, 16000f
        )

        val BAND_LABELS = listOf(
            "31", "62", "125", "250", "500",
            "1k", "2k", "4k", "8k", "16k"
        )

        val PRESETS = listOf(
            EqPreset("Flat", 0f, listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Rock", -1.5f, listOf(4.5f, 3.5f, 1.5f, -0.5f, -1.5f, 0.5f, 2.5f, 4.0f, 4.5f, 3.5f)),
            EqPreset("Pop", -1.0f, listOf(-1.5f, 1.0f, 3.0f, 4.0f, 2.5f, 0f, -1.0f, -1.0f, 1.5f, 2.5f)),
            EqPreset("Metal / Djent", -1.5f, listOf(4.5f, 3.5f, 1.0f, -2.0f, -1.5f, 1.0f, 3.0f, 4.5f, 5.0f, 4.0f)),
            EqPreset("Bass Boost", -2.5f, listOf(7.5f, 6.0f, 4.0f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Jazz", -1.0f, listOf(3.0f, 2.0f, 1.0f, 1.5f, -1.5f, -1.5f, 0f, 1.5f, 3.0f, 3.5f)),
            EqPreset("Classical", -1.0f, listOf(3.5f, 2.5f, 1.5f, 0f, -1.0f, -1.0f, 0f, 2.0f, 3.0f, 4.0f)),
            EqPreset("Hip-Hop / R&B", -2.0f, listOf(6.0f, 5.0f, 2.5f, 0.5f, -1.0f, -0.5f, 1.5f, 1.0f, 2.5f, 3.0f)),
            EqPreset("Electronic / EDM", -2.0f, listOf(5.5f, 4.5f, 1.5f, -1.0f, -2.0f, 0.5f, 2.0f, 3.5f, 4.5f, 5.0f)),
            EqPreset("Acoustic", -1.0f, listOf(2.5f, 2.0f, 1.0f, 0.5f, 1.5f, 1.5f, 2.5f, 3.0f, 2.5f, 1.5f)),
            EqPreset("Vocal", -1.0f, listOf(-2.0f, -1.5f, 0f, 2.0f, 4.5f, 5.0f, 3.5f, 1.5f, 0f, -1.0f)),
            EqPreset("Treble", -1.5f, listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.5f, 5.5f, 6.5f, 7.0f))
        )
    }

    private val prefs = context.getSharedPreferences("equalizer_settings", Context.MODE_PRIVATE)

    val processor = BiquadEqualizerProcessor(BAND_FREQUENCIES_HZ)

    // Pilihan EQ dari pengguna (disimpan). Tetap tersimpan walau EQ sementara dikunci bit-perfect.
    private var userEnabled: Boolean = prefs.getBoolean("eq_enabled", false)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    init {
        applyCurrentStateToDsp()
    }

    fun reloadFromPrefs() {
        userEnabled = prefs.getBoolean("eq_enabled", false)
        val locked = _state.value.isLocked
        _state.value = loadInitialState().copy(isLocked = locked, isEnabled = userEnabled && !locked)
        applyCurrentStateToDsp()
    }

    private fun loadInitialState(): EqualizerUiState {
        val enabled = prefs.getBoolean("eq_enabled", false)
        val preamp = prefs.getFloat("eq_preamp", 0f).coerceIn(-12f, 12f)
        val presetName = prefs.getString("eq_preset", "Flat") ?: "Flat"
        val bands = (0 until 10).map { idx ->
            prefs.getFloat("eq_band_$idx", 0f).coerceIn(-15f, 15f)
        }
        return EqualizerUiState(
            isEnabled = enabled,
            preampDb = preamp,
            bandLevelsDb = bands,
            activePresetName = presetName
        )
    }

    fun setEnabled(enabled: Boolean) {
        if (_state.value.isLocked) return
        userEnabled = enabled
        val updated = _state.value.copy(isEnabled = enabled)
        _state.value = updated
        saveState(updated)
        applyCurrentStateToDsp()
    }

    /**
     * Dikunci saat jalur USB bit-perfect aktif: processor dilewati dan EQ tampil nonaktif.
     * Saat kunci dibuka, EQ kembali ke pilihan terakhir pengguna.
     */
    fun setLocked(locked: Boolean) {
        if (_state.value.isLocked == locked) return
        _state.value = _state.value.copy(
            isLocked = locked,
            isEnabled = userEnabled && !locked
        )
        applyCurrentStateToDsp()
    }

    fun setPreamp(db: Float) {
        val clamped = db.coerceIn(-12f, 12f)
        val updated = _state.value.copy(preampDb = clamped)
        _state.value = updated
        saveState(updated)
        applyCurrentStateToDsp()
    }

    fun setBandLevel(bandIndex: Int, db: Float) {
        if (bandIndex !in 0..9) return
        val clamped = db.coerceIn(-15f, 15f)
        val nextBands = _state.value.bandLevelsDb.toMutableList().apply {
            this[bandIndex] = clamped
        }
        val updated = _state.value.copy(
            bandLevelsDb = nextBands,
            activePresetName = "Custom"
        )
        _state.value = updated
        saveState(updated)
        applyCurrentStateToDsp()
    }

    fun applyPreset(preset: EqPreset) {
        val updated = _state.value.copy(
            preampDb = preset.preampDb,
            bandLevelsDb = preset.bandsDb,
            activePresetName = preset.name
        )
        _state.value = updated
        saveState(updated)
        applyCurrentStateToDsp()
    }

    fun resetToFlat() {
        applyPreset(PRESETS.first())
    }

    private fun applyCurrentStateToDsp() {
        val current = _state.value
        val active = current.isEnabled && !current.isLocked
        processor.setPreampDb(if (active) current.preampDb else 0f)
        processor.setAllBands(if (active) current.bandLevelsDb.toFloatArray() else FloatArray(10))
        processor.setEnabled(active)
    }

    private fun saveState(state: EqualizerUiState) {
        prefs.edit().apply {
            putBoolean("eq_enabled", userEnabled)
            putFloat("eq_preamp", state.preampDb)
            putString("eq_preset", state.activePresetName)
            state.bandLevelsDb.forEachIndexed { idx, value ->
                putFloat("eq_band_$idx", value)
            }
            apply()
        }
    }

    fun release() {
        processor.setEnabled(false)
    }
}
