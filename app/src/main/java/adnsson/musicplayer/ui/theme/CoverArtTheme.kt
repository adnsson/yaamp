package adnsson.musicplayer.ui.theme

import adnsson.musicplayer.data.artwork.ArtworkResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Durasi transisi warna tema saat lagu berganti; 0 = langsung berganti tanpa animasi. */
private const val COVER_THEME_TRANSITION_MS = 450

@Composable
fun rememberBooleanPref(prefs: SharedPreferences, key: String, default: Boolean): State<Boolean> {
    val state = remember(prefs, key) { mutableStateOf(prefs.getBoolean(key, default)) }
    DisposableEffect(prefs, key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, k ->
            if (k == key) state.value = p.getBoolean(key, default)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

/**
 * Skema warna mengikuti sampul album lagu yang sedang diputar, dengan transisi halus.
 * Bila [enabled] mati, tidak ada sampul, atau warna gagal diambil, dipakai [fallback] (Material You).
 */
@Composable
fun rememberCoverArtColorScheme(
    albumArtUri: Uri?,
    enabled: Boolean,
    isDark: Boolean,
    fallback: ColorScheme
): ColorScheme {
    val context = LocalContext.current
    val coverScheme = remember { mutableStateOf<ColorScheme?>(null) }
    val artKey = albumArtUri?.toString()

    LaunchedEffect(enabled, artKey, isDark) {
        if (!enabled || albumArtUri == null || artKey == null) {
            coverScheme.value = null
            return@LaunchedEffect
        }
        val seed = CoverSeed.load(context, albumArtUri, onUnavailable = { coverScheme.value = null })
        coverScheme.value = seed?.let { withContext(Dispatchers.Default) { coverArtColorScheme(it, isDark) } }
    }

    val target = coverScheme.value ?: fallback

    val from = remember { mutableStateOf(target) }
    val to = remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        if (target === to.value) return@LaunchedEffect
        if (COVER_THEME_TRANSITION_MS <= 0) {
            from.value = target
            to.value = target
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        from.value = from.value.lerpTo(to.value, progress.value)
        to.value = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(COVER_THEME_TRANSITION_MS))
    }

    val t = progress.value
    return if (t >= 1f) to.value else from.value.lerpTo(to.value, t)
}

/** Warna benih sampul, dipakai bersama oleh tema dan indikator lagu yang sedang diputar. */
internal object CoverSeed {
    /** Benih netral untuk sampul hitam putih. */
    private const val GRAY_SEED = 0xFF808080.toInt()
    private const val VIVID_CHROMA = 35.0
    private const val VIVID_MIN_SHARE = 0.002   // 0.2% (cukup buat 1 garis aksen kuat)
    private const val NORMAL_CHROMA = 12.0
    private const val NORMAL_MIN_SHARE = 0.04   // 4% (biar kulit/artefak tidak menang)
    private val RETRY_DELAYS_MS = longArrayOf(500L, 1500L, 3000L, 6000L)
    private val cache = LruCache<String, Int>(96)

    fun peek(uri: Uri): Int? = cache.get(uri.toString())

    /**
     * Null bila sampul belum bisa dimuat. Kegagalan memuat tidak disimpan, karena saat
     * aplikasi baru dibuka indeks artwork bisa belum siap; karena itu dicoba ulang beberapa kali.
     */
    suspend fun load(context: Context, uri: Uri, onUnavailable: () -> Unit = {}): Int? {
        cache.get(uri.toString())?.let { return it }
        var seed = extract(context, uri)
        var attempt = 0
        while (seed == null && attempt < RETRY_DELAYS_MS.size) {
            onUnavailable()
            delay(RETRY_DELAYS_MS[attempt++])
            seed = extract(context, uri)
        }
        if (seed != null) cache.put(uri.toString(), seed)
        return seed
    }

    /** Dibaca langsung dari sumbernya, tanpa cache gambar yang juga dipakai daftar lagu. */
    private suspend fun extract(context: Context, uri: Uri): Int? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = ArtworkResolver.loadBitmap(context, uri, 128) ?: return@runCatching null
                // Filter bawaan Palette membuang cokelat, jingga, dan warna kulit.
                val palette = Palette.from(bitmap).clearFilters().maximumColorCount(128).generate()
                val colors = palette.swatches.map { it.rgb or (0xFF shl 24) to it.population }
                val totalPop = colors.sumOf { it.second }.toDouble()
                if (totalPop <= 0.0) return@runCatching GRAY_SEED

                val hctList = colors.map { (argb, pop) -> Triple(argb, McuHct.fromArgb(argb).second, pop) }
                val vividPop = hctList.filter { it.second >= VIVID_CHROMA }.sumOf { it.third }
                val normalPop = hctList.filter { it.second >= NORMAL_CHROMA }.sumOf { it.third }

                val hasVividAccent = vividPop >= totalPop * VIVID_MIN_SHARE
                val hasEnoughColor = normalPop >= totalPop * NORMAL_MIN_SHARE

                if (!hasVividAccent && !hasEnoughColor) {
                    GRAY_SEED
                } else {
                    // Jika ada aksen kuat di sampul yang dominan netral, fokus pilih dari warna vivid
                    val candidates = if (hasVividAccent && !hasEnoughColor) {
                        hctList.filter { it.second >= VIVID_CHROMA }.map { it.first to it.third }
                    } else {
                        colors
                    }
                    McuScore.pickSeed(candidates) ?: GRAY_SEED
                }
            }.getOrNull()
        }
}

internal fun coverArtColorScheme(seed: Int, dark: Boolean): ColorScheme {
    val p = McuTonalSpotPalettes(seed)
    fun primary(tone: Int) = Color(p.primary.tone(tone))
    fun secondary(tone: Int) = Color(p.secondary.tone(tone))
    fun tertiary(tone: Int) = Color(p.tertiary.tone(tone))
    fun neutral(tone: Int) = Color(p.neutral.tone(tone))
    fun neutralVariant(tone: Int) = Color(p.neutralVariant.tone(tone))

    return if (dark) {
        darkColorScheme(
            primary = primary(80),
            onPrimary = primary(20),
            primaryContainer = primary(30),
            onPrimaryContainer = primary(90),
            inversePrimary = primary(40),
            secondary = secondary(80),
            onSecondary = secondary(20),
            secondaryContainer = secondary(30),
            onSecondaryContainer = secondary(90),
            tertiary = tertiary(80),
            onTertiary = tertiary(20),
            tertiaryContainer = tertiary(30),
            onTertiaryContainer = tertiary(90),
            background = neutral(6),
            onBackground = neutral(90),
            surface = neutral(6),
            onSurface = neutral(90),
            surfaceVariant = neutralVariant(30),
            onSurfaceVariant = neutralVariant(80),
            surfaceTint = primary(80),
            inverseSurface = neutral(90),
            inverseOnSurface = neutral(20),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = neutralVariant(60),
            outlineVariant = neutralVariant(30),
            scrim = Color.Black,
            surfaceBright = neutral(24),
            surfaceDim = neutral(6),
            surfaceContainerLowest = neutral(4),
            surfaceContainerLow = neutral(10),
            surfaceContainer = neutral(12),
            surfaceContainerHigh = neutral(17),
            surfaceContainerHighest = neutral(22)
        )
    } else {
        lightColorScheme(
            primary = primary(40),
            onPrimary = primary(100),
            primaryContainer = primary(90),
            onPrimaryContainer = primary(10),
            inversePrimary = primary(80),
            secondary = secondary(40),
            onSecondary = secondary(100),
            secondaryContainer = secondary(90),
            onSecondaryContainer = secondary(10),
            tertiary = tertiary(40),
            onTertiary = tertiary(100),
            tertiaryContainer = tertiary(90),
            onTertiaryContainer = tertiary(10),
            background = neutral(98),
            onBackground = neutral(10),
            surface = neutral(98),
            onSurface = neutral(10),
            surfaceVariant = neutralVariant(90),
            onSurfaceVariant = neutralVariant(30),
            surfaceTint = primary(40),
            inverseSurface = neutral(20),
            inverseOnSurface = neutral(95),
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            outline = neutralVariant(50),
            outlineVariant = neutralVariant(80),
            scrim = Color.Black,
            surfaceBright = neutral(98),
            surfaceDim = neutral(87),
            surfaceContainerLowest = neutral(100),
            surfaceContainerLow = neutral(96),
            surfaceContainer = neutral(94),
            surfaceContainerHigh = neutral(92),
            surfaceContainerHighest = neutral(90)
        )
    }
}

private fun ColorScheme.lerpTo(o: ColorScheme, t: Float): ColorScheme {
    fun l(a: Color, b: Color) = lerp(a, b, t)
    return copy(
        primary = l(primary, o.primary),
        onPrimary = l(onPrimary, o.onPrimary),
        primaryContainer = l(primaryContainer, o.primaryContainer),
        onPrimaryContainer = l(onPrimaryContainer, o.onPrimaryContainer),
        inversePrimary = l(inversePrimary, o.inversePrimary),
        secondary = l(secondary, o.secondary),
        onSecondary = l(onSecondary, o.onSecondary),
        secondaryContainer = l(secondaryContainer, o.secondaryContainer),
        onSecondaryContainer = l(onSecondaryContainer, o.onSecondaryContainer),
        tertiary = l(tertiary, o.tertiary),
        onTertiary = l(onTertiary, o.onTertiary),
        tertiaryContainer = l(tertiaryContainer, o.tertiaryContainer),
        onTertiaryContainer = l(onTertiaryContainer, o.onTertiaryContainer),
        background = l(background, o.background),
        onBackground = l(onBackground, o.onBackground),
        surface = l(surface, o.surface),
        onSurface = l(onSurface, o.onSurface),
        surfaceVariant = l(surfaceVariant, o.surfaceVariant),
        onSurfaceVariant = l(onSurfaceVariant, o.onSurfaceVariant),
        surfaceTint = l(surfaceTint, o.surfaceTint),
        inverseSurface = l(inverseSurface, o.inverseSurface),
        inverseOnSurface = l(inverseOnSurface, o.inverseOnSurface),
        error = l(error, o.error),
        onError = l(onError, o.onError),
        errorContainer = l(errorContainer, o.errorContainer),
        onErrorContainer = l(onErrorContainer, o.onErrorContainer),
        outline = l(outline, o.outline),
        outlineVariant = l(outlineVariant, o.outlineVariant),
        scrim = l(scrim, o.scrim),
        surfaceBright = l(surfaceBright, o.surfaceBright),
        surfaceDim = l(surfaceDim, o.surfaceDim),
        surfaceContainer = l(surfaceContainer, o.surfaceContainer),
        surfaceContainerHigh = l(surfaceContainerHigh, o.surfaceContainerHigh),
        surfaceContainerHighest = l(surfaceContainerHighest, o.surfaceContainerHighest),
        surfaceContainerLow = l(surfaceContainerLow, o.surfaceContainerLow),
        surfaceContainerLowest = l(surfaceContainerLowest, o.surfaceContainerLowest)
    )
}
