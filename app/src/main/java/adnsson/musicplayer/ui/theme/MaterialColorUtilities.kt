package adnsson.musicplayer.ui.theme

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Port ringkas Material Color Utilities (Apache 2.0) ke Kotlin: model warna HCT (CAM16 + L*),
 * palet tonal, pemilihan warna benih (Score), dan peran warna skema "Tonal Spot" Material 3,
 * yaitu skema yang sama dengan Material You bawaan Android.
 */

internal object McuColor {
    private val SRGB_TO_XYZ = arrayOf(
        doubleArrayOf(0.41233895, 0.35762064, 0.18051042),
        doubleArrayOf(0.2126, 0.7152, 0.0722),
        doubleArrayOf(0.01932141, 0.11916382, 0.95034478)
    )
    private val XYZ_TO_SRGB = arrayOf(
        doubleArrayOf(3.2413774792388685, -1.5376652402851851, -0.49885366846268053),
        doubleArrayOf(-0.9691452513005321, 1.8758853451067872, 0.04156585616912061),
        doubleArrayOf(0.05562093689691305, -0.20395524564742123, 1.0571799111220335)
    )
    val WHITE_POINT_D65 = doubleArrayOf(95.047, 100.0, 108.883)

    fun linearized(component: Int): Double {
        val n = component / 255.0
        return if (n <= 0.040449936) n / 12.92 * 100.0 else ((n + 0.055) / 1.055).pow(2.4) * 100.0
    }

    fun delinearized(component: Double): Int {
        val n = component / 100.0
        val d = if (n <= 0.0031308) n * 12.92 else 1.055 * n.pow(1.0 / 2.4) - 0.055
        return (d * 255.0).roundToInt().coerceIn(0, 255)
    }

    fun xyzFromArgb(argb: Int): DoubleArray {
        val r = linearized((argb shr 16) and 0xFF)
        val g = linearized((argb shr 8) and 0xFF)
        val b = linearized(argb and 0xFF)
        val m = SRGB_TO_XYZ
        return doubleArrayOf(
            m[0][0] * r + m[0][1] * g + m[0][2] * b,
            m[1][0] * r + m[1][1] * g + m[1][2] * b,
            m[2][0] * r + m[2][1] * g + m[2][2] * b
        )
    }

    fun argbFromXyz(x: Double, y: Double, z: Double): Int {
        val m = XYZ_TO_SRGB
        val r = delinearized(m[0][0] * x + m[0][1] * y + m[0][2] * z)
        val g = delinearized(m[1][0] * x + m[1][1] * y + m[1][2] * z)
        val b = delinearized(m[2][0] * x + m[2][1] * y + m[2][2] * z)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun yFromLstar(lstar: Double): Double {
        val ke = 8.0
        return if (lstar > ke) ((lstar + 16.0) / 116.0).pow(3.0) * 100.0 else lstar / (24389.0 / 27.0) * 100.0
    }

    fun lstarFromY(y: Double): Double {
        val e = 216.0 / 24389.0
        val yn = y / 100.0
        return if (yn <= e) 24389.0 / 27.0 * yn else 116.0 * cbrt(yn) - 16.0
    }

    fun lstarFromArgb(argb: Int): Double = lstarFromY(xyzFromArgb(argb)[1])

    fun argbFromLstar(lstar: Double): Int {
        val component = delinearized(yFromLstar(lstar))
        return (0xFF shl 24) or (component shl 16) or (component shl 8) or component
    }

    fun sanitizeDegrees(degrees: Double): Double {
        val d = degrees % 360.0
        return if (d < 0) d + 360.0 else d
    }

    fun lerp(start: Double, stop: Double, amount: Double) = (1.0 - amount) * start + amount * stop
}

internal class McuViewingConditions private constructor() {
    val aw: Double
    val nbb: Double
    val ncb: Double
    val c: Double
    val nc: Double
    val n: Double
    val z: Double
    val fl: Double
    val flRoot: Double
    val rgbD: DoubleArray

    init {
        val white = McuColor.WHITE_POINT_D65
        val adaptingLuminance = (200.0 / PI) * McuColor.yFromLstar(50.0) / 100.0
        val backgroundLstar = 50.0
        val surround = 2.0

        val rW = white[0] * 0.401288 + white[1] * 0.650173 + white[2] * -0.051461
        val gW = white[0] * -0.250268 + white[1] * 1.204414 + white[2] * 0.045854
        val bW = white[0] * -0.002079 + white[1] * 0.048952 + white[2] * 0.953127

        val f = 0.8 + surround / 10.0
        c = if (f >= 0.9) McuColor.lerp(0.59, 0.69, (f - 0.9) * 10.0) else McuColor.lerp(0.525, 0.59, (f - 0.8) * 10.0)
        var d = f * (1.0 - (1.0 / 3.6) * exp((-adaptingLuminance - 42.0) / 92.0))
        d = d.coerceIn(0.0, 1.0)
        nc = f
        rgbD = doubleArrayOf(
            d * (100.0 / rW) + 1.0 - d,
            d * (100.0 / gW) + 1.0 - d,
            d * (100.0 / bW) + 1.0 - d
        )
        val k = 1.0 / (5.0 * adaptingLuminance + 1.0)
        val k4 = k * k * k * k
        val k4F = 1.0 - k4
        fl = k4 * adaptingLuminance + 0.1 * k4F * k4F * cbrt(5.0 * adaptingLuminance)
        n = McuColor.yFromLstar(backgroundLstar) / white[1]
        z = 1.48 + sqrt(n)
        nbb = 0.725 / n.pow(0.2)
        ncb = nbb

        fun adapted(wd: Double): Double {
            val factor = (fl * wd / 100.0).pow(0.42)
            return 400.0 * factor / (factor + 27.13)
        }
        val rA = adapted(rgbD[0] * rW)
        val gA = adapted(rgbD[1] * gW)
        val bA = adapted(rgbD[2] * bW)
        aw = (40.0 * rA + 20.0 * gA + bA) / 20.0 * nbb
        flRoot = fl.pow(0.25)
    }

    companion object {
        val DEFAULT = McuViewingConditions()
    }
}

internal class McuCam16(
    val hue: Double,
    val chroma: Double,
    val j: Double,
    val m: Double
) {
    /** Warna sRGB (ARGB) dari CAM16 ini pada kondisi pandang default; di-clip ke gamut sRGB. */
    fun toArgb(): Int {
        val vc = McuViewingConditions.DEFAULT
        val alpha = if (chroma == 0.0 || j == 0.0) 0.0 else chroma / sqrt(j / 100.0)
        val t = (alpha / (1.64 - 0.29.pow(vc.n)).pow(0.73)).pow(1.0 / 0.9)
        val hRad = Math.toRadians(hue)
        val eHue = 0.25 * (cos(hRad + 2.0) + 3.8)
        val ac = vc.aw * (j / 100.0).pow(1.0 / vc.c / vc.z)
        val p1 = eHue * (50000.0 / 13.0) * vc.nc * vc.ncb
        val p2 = ac / vc.nbb
        val hSin = sin(hRad)
        val hCos = cos(hRad)
        val gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11.0 * t * hCos + 108.0 * t * hSin)
        val a = gamma * hCos
        val b = gamma * hSin
        val rA = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0
        val gA = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0
        val bA = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0

        fun unadapt(adapted: Double, d: Double): Double {
            val abs = abs(adapted)
            val base = max(0.0, 27.13 * abs / (400.0 - abs))
            return sign(adapted) * (100.0 / vc.fl) * base.pow(1.0 / 0.42) / d
        }
        val rF = unadapt(rA, vc.rgbD[0])
        val gF = unadapt(gA, vc.rgbD[1])
        val bF = unadapt(bA, vc.rgbD[2])
        val x = rF * 1.86206786 - gF * 1.01125463 + bF * 0.14918677
        val y = rF * 0.38752654 + gF * 0.62144744 - bF * 0.00897398
        val z = -rF * 0.01584150 - gF * 0.03412294 + bF * 1.04996444
        return McuColor.argbFromXyz(x, y, z)
    }

    fun distanceTo(o: McuCam16): Double {
        fun jstar(j: Double) = (1.0 + 100.0 * 0.007) * j / (1.0 + 0.007 * j)
        fun mstar(m: Double) = ln(1.0 + 0.0228 * m) / 0.0228
        val dJ = jstar(j) - jstar(o.j)
        val aS = mstar(m) * cos(Math.toRadians(hue))
        val bS = mstar(m) * sin(Math.toRadians(hue))
        val aO = mstar(o.m) * cos(Math.toRadians(o.hue))
        val bO = mstar(o.m) * sin(Math.toRadians(o.hue))
        val dA = aS - aO
        val dB = bS - bO
        return 1.41 * sqrt(dJ * dJ + dA * dA + dB * dB).pow(0.63)
    }

    companion object {
        fun fromArgb(argb: Int): McuCam16 {
            val vc = McuViewingConditions.DEFAULT
            val xyz = McuColor.xyzFromArgb(argb)
            val x = xyz[0]
            val y = xyz[1]
            val z = xyz[2]

            val rC = 0.401288 * x + 0.650173 * y - 0.051461 * z
            val gC = -0.250268 * x + 1.204414 * y + 0.045854 * z
            val bC = -0.002079 * x + 0.048952 * y + 0.953127 * z

            fun adapted(c: Double, d: Double): Double {
                val af = (vc.fl * abs(d * c) / 100.0).pow(0.42)
                return sign(d * c) * 400.0 * af / (af + 27.13)
            }
            val rA = adapted(rC, vc.rgbD[0])
            val gA = adapted(gC, vc.rgbD[1])
            val bA = adapted(bC, vc.rgbD[2])

            val a = (11.0 * rA + -12.0 * gA + bA) / 11.0
            val b = (rA + gA - 2.0 * bA) / 9.0
            val u = (20.0 * rA + 20.0 * gA + 21.0 * bA) / 20.0
            val p2 = (40.0 * rA + 20.0 * gA + bA) / 20.0

            val hue = McuColor.sanitizeDegrees(Math.toDegrees(atan2(b, a)))
            val ac = p2 * vc.nbb
            val j = 100.0 * (ac / vc.aw).pow(vc.c * vc.z)
            val huePrime = if (hue < 20.14) hue + 360.0 else hue
            val eHue = 0.25 * (cos(Math.toRadians(huePrime) + 2.0) + 3.8)
            val p1 = 50000.0 / 13.0 * eHue * vc.nc * vc.ncb
            val t = p1 * hypot(a, b) / (u + 0.305)
            val alpha = t.pow(0.9) * (1.64 - 0.29.pow(vc.n)).pow(0.73)
            val chroma = alpha * sqrt(j / 100.0)
            return McuCam16(hue, chroma, j, chroma * vc.flRoot)
        }

        fun fromJch(j: Double, chroma: Double, hue: Double): McuCam16 =
            McuCam16(hue, chroma, j, chroma * McuViewingConditions.DEFAULT.flRoot)
    }
}

internal object McuHct {
    fun fromArgb(argb: Int): Triple<Double, Double, Double> {
        val cam = McuCam16.fromArgb(argb)
        return Triple(cam.hue, cam.chroma, McuColor.lstarFromArgb(argb))
    }

    /** Warna ARGB dengan hue/chroma/tone yang diminta; chroma diturunkan bila tidak muat di gamut sRGB. */
    fun toArgb(hue: Double, chroma: Double, tone: Double): Int {
        if (chroma < 1.0 || tone.roundToInt() <= 0 || tone.roundToInt() >= 100) {
            return McuColor.argbFromLstar(tone)
        }
        val h = McuColor.sanitizeDegrees(hue)
        var high = chroma
        var mid = chroma
        var low = 0.0
        var isFirstLoop = true
        var answer: McuCam16? = null

        while (abs(low - high) >= 0.4) {
            val possible = findCamByJ(h, mid, tone)
            if (isFirstLoop) {
                if (possible != null) return possible.toArgb()
                isFirstLoop = false
                mid = low + (high - low) / 2.0
                continue
            }
            if (possible == null) {
                high = mid
            } else {
                answer = possible
                low = mid
            }
            mid = low + (high - low) / 2.0
        }
        return answer?.toArgb() ?: McuColor.argbFromLstar(tone)
    }

    private fun findCamByJ(hue: Double, chroma: Double, lstar: Double): McuCam16? {
        var low = 0.0
        var high = 100.0
        var bestDL = 1000.0
        var bestDE = 1000.0
        var bestCam: McuCam16? = null
        while (abs(low - high) > 0.01) {
            val mid = low + (high - low) / 2.0
            val clipped = McuCam16.fromJch(mid, chroma, hue).toArgb()
            val clippedLstar = McuColor.lstarFromArgb(clipped)
            val dL = abs(lstar - clippedLstar)
            if (dL < 0.2) {
                val camClipped = McuCam16.fromArgb(clipped)
                val dE = camClipped.distanceTo(McuCam16.fromJch(camClipped.j, camClipped.chroma, hue))
                if (dE <= 1.0) {
                    bestDL = dL
                    bestDE = dE
                    bestCam = camClipped
                }
            }
            if (bestDL == 0.0 && bestDE == 0.0) break
            if (clippedLstar < lstar) low = mid else high = mid
        }
        return bestCam
    }
}

internal class McuTonalPalette(private val hue: Double, private val chroma: Double) {
    private val cache = HashMap<Int, Int>()
    fun tone(tone: Int): Int = cache.getOrPut(tone) { McuHct.toArgb(hue, chroma, tone.toDouble()) }
}

internal class McuTonalSpotPalettes(seedArgb: Int) {
    val primary: McuTonalPalette
    val secondary: McuTonalPalette
    val tertiary: McuTonalPalette
    val neutral: McuTonalPalette
    val neutralVariant: McuTonalPalette

    init {
        val (hue, seedChroma, _) = McuHct.fromArgb(seedArgb)
        // Benih abu-abu menghasilkan skema netral tanpa rona.
        val gray = seedChroma < 5.0
        fun palette(h: Double, chroma: Double) = McuTonalPalette(h, if (gray) 0.0 else chroma)
        primary = palette(hue, 36.0)
        secondary = palette(hue, 16.0)
        tertiary = palette(McuColor.sanitizeDegrees(hue + 60.0), 24.0)
        neutral = palette(hue, 6.0)
        neutralVariant = palette(hue, 8.0)
    }
}

internal object McuScore {
    private const val CUTOFF_CHROMA = 12.0
    private const val CUTOFF_EXCITED_PROPORTION = 0.002 // 0.2% cukup untuk aksen tipis
    private const val WEIGHT_PROPORTION = 0.7
    private const val WEIGHT_CHROMA_ABOVE = 0.3
    private const val WEIGHT_CHROMA_BELOW = 0.1
    private const val TARGET_CHROMA = 48.0

    /**
     * Memilih warna benih terbaik dari daftar (warna ARGB, populasi).
     * Mengutamakan warna yang dominan sekaligus cukup berwarna; null bila semuanya abu-abu.
     */
    fun pickSeed(colorsToPopulation: List<Pair<Int, Int>>): Int? {
        if (colorsToPopulation.isEmpty()) return null
        val hctColors = colorsToPopulation.map { (argb, population) ->
            Triple(argb, McuHct.fromArgb(argb), population)
        }

        val huePopulation = IntArray(360)
        var populationSum = 0.0
        for ((_, hct, population) in hctColors) {
            populationSum += population
            if (hct.second < CUTOFF_CHROMA) continue // Abu-abu tidak ikut voting hue
            val hue = floor(hct.first).toInt().mod(360)
            huePopulation[hue] += population
        }
        if (populationSum <= 0.0) return null

        val hueExcited = DoubleArray(360)
        for (hue in 0 until 360) {
            val proportion = huePopulation[hue] / populationSum
            for (i in (hue - 14)..(hue + 15)) {
                hueExcited[i.mod(360)] += proportion
            }
        }

        var bestArgb: Int? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for ((argb, hct, _) in hctColors) {
            val hue = hct.first.roundToInt().mod(360)
            val chroma = hct.second
            val proportion = hueExcited[hue]
            if (chroma < CUTOFF_CHROMA || proportion <= CUTOFF_EXCITED_PROPORTION) continue
            val chromaWeight = if (chroma < TARGET_CHROMA) WEIGHT_CHROMA_BELOW else WEIGHT_CHROMA_ABOVE
            val score = proportion * 100.0 * WEIGHT_PROPORTION + (chroma - TARGET_CHROMA) * chromaWeight
            if (score > bestScore) {
                bestScore = score
                bestArgb = argb
            }
        }
        return bestArgb
    }
}
