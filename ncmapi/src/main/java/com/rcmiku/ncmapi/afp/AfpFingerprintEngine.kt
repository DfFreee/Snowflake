/*
 * Pure-Kotlin port of NetEase Cloud Music's shazam_v2 / afp.wasm audio
 * fingerprinting algorithm.
 *
 * Adapted under GNU General Public License v3.0 (GPLv3) from:
 * https://github.com/XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse
 * (fft.go, logf.go, peaks.go, adaptive.go, native.go, resample.go, fingerprint.go)
 *
 * Zero NDK / WebAssembly runtime dependency.
 */
package com.rcmiku.ncmapi.afp

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class AdaptiveAction(val value: String) {
    KEEP("keep"),
    PAD("pad"),
    TRUNCATE("truncate")
}

data class FingerprintInfo(
    val duration: Int,
    val used: Double,
    val requested: Double,
    val action: AdaptiveAction
)

data class AdaptiveFingerprintResult(
    val base64Fingerprint: String,
    val info: FingerprintInfo
)

internal data class AfpPeak(
    val bin: Int,
    val frame: Int,
    val value: Float
)

object AfpFingerprintEngine {
    const val FINGERPRINT_RATE: Int = 8000
    const val FINGERPRINT_SECONDS: Int = 6

    internal const val FFT_LEN: Int = 2048
    private const val HOP_LEN: Int = 160
    private const val SPEC_BINS: Int = 1025
    private const val FREQ_LO_BIN: Int = 25
    private const val FREQ_HI_BIN: Int = 1024
    private const val BAND_BINS: Int = FREQ_HI_BIN - FREQ_LO_BIN // 999
    private const val NMS_FREQ_RAD: Int = 30
    private const val NMS_TIME_RAD: Int = 8
    private const val FILTER_FREQ: Int = 10
    private const val FILTER_TIME: Int = 5
    private const val EPS: Float = 1.119209287026024e-06f

    private const val VER_STR = "hyai_1.2.0_client_1.0.0"
    private const val AES_KEY = "4B97221F27F02907"
    private const val BLOCK_LEN = 16

    private val ADAPTIVE_BUCKETS = intArrayOf(2, 3, 4, 6, 9, 12, 15)
    private const val ADAPTIVE_TOLERANCE = 1.0
    private const val ADAPTIVE_MAX_SECONDS = 16.0
    private const val ADAPTIVE_MIN_SECONDS = 1.0

    private val fft2048 by lazy { KissFft(FFT_LEN) }
    private val hamming by lazy { buildHammingWindow(FFT_LEN) }
    private val secretKeySpec by lazy {
        SecretKeySpec(AES_KEY.toByteArray(Charsets.US_ASCII), "AES")
    }

    // Explicit rounding barriers matching the reference implementation's IEEE-754 semantics.
    internal fun f32Mul(a: Float, b: Float): Float = Float.fromBits((a * b).toRawBits())
    internal fun f32Add(a: Float, b: Float): Float = Float.fromBits((a + b).toRawBits())
    internal fun f32Sub(a: Float, b: Float): Float = Float.fromBits((a - b).toRawBits())
    internal fun f32Div(a: Float, b: Float): Float = Float.fromBits((a / b).toRawBits())
    internal fun f64Mul(a: Double, b: Double): Double = Double.fromBits((a * b).toRawBits())
    internal fun f64Add(a: Double, b: Double): Double = Double.fromBits((a + b).toRawBits())
    internal fun f64Sub(a: Double, b: Double): Double = Double.fromBits((a - b).toRawBits())

    /**
     * Reproduces musl's float32 natural log used inside afp.wasm.
     */
    internal fun logf32(xInput: Float): Float {
        val ln2Hi = 0.6931381225585938f
        val ln2Lo = 9.05800061445916e-06f
        val lg1 = 0.6666666269302368f
        val lg2 = 0.40000972151756287f
        val lg3 = 0.2849878668785095f
        val lg4 = 0.24279078841209412f

        var x = xInput
        var ix = java.lang.Float.floatToRawIntBits(x)
        var k = -127
        when {
            (ix.toUInt() < 0x00800000u) || ix < 0 -> {
                if ((ix shl 1) == 0) return Float.NEGATIVE_INFINITY
                if (ix < 0) return Float.NaN
                // Subnormal: scale up by 2^25
                k = -152
                x = f32Mul(x, 33554432f)
                ix = java.lang.Float.floatToRawIntBits(x)
            }
            ix.toUInt() > 0x7f7fffffu -> return x
            ix == 0x3f800000 -> return 0f
        }
        ix += 4913933
        val dk = (k + (ix ushr 23)).toFloat()
        ix = (ix and 0x007fffff) + 0x3f3504f3
        val f = f32Sub(Float.fromBits(ix), 1f)
        val s = f32Div(f, f32Add(f, 2f))
        val z = f32Mul(s, s)
        val w = f32Mul(z, z)
        val t1 = f32mulAddChain(w, lg4, lg2)
        val t2 = f32Mul(z, f32Add(f32Mul(w, lg3), lg1))
        val r = f32Add(t2, t1)
        val hfsq = f32Mul(f, f32Mul(f, 0.5f))
        var inner = f32Mul(s, f32Add(hfsq, r))
        inner = f32Add(f32Mul(dk, ln2Lo), inner)
        inner = f32Sub(inner, hfsq)
        inner = f32Add(inner, f)
        return f32Add(f32Mul(dk, ln2Hi), inner)
    }

    private fun f32mulAddChain(w: Float, cHigh: Float, cLow: Float): Float =
        f32Mul(w, f32Add(f32Mul(w, cHigh), cLow))

    internal fun buildHammingWindow(n: Int): FloatArray {
        val w = FloatArray(n)
        val denom = (n - 1).toDouble()
        for (i in 0 until n) {
            w[i] = (0.54 - 0.46 * cos(2.0 * PI * i.toDouble() / denom)).toFloat()
        }
        return w
    }

    /**
     * Downmix interleaved multi-channel PCM16 to mono float32 in [-1, 1).
     */
    fun pcm16ToMonoFloat(pcm16: ShortArray, channels: Int = 1): FloatArray {
        if (channels <= 1) {
            return FloatArray(pcm16.size) { i -> pcm16[i] / 32768.0f }
        }
        val frames = pcm16.size / channels
        val out = FloatArray(frames)
        val invCh = 1.0f / channels.toFloat()
        for (f in 0 until frames) {
            var sum = 0f
            val base = f * channels
            for (c in 0 until channels) {
                sum += pcm16[base + c] / 32768.0f
            }
            out[f] = sum * invCh
        }
        return out
    }

    /**
     * Resamples n samples starting at offsetSec to 8000 Hz mono float32.
     * Samples past the end of pcm remain zero (used by adaptive padding).
     */
    internal fun resampleAt(pcm: FloatArray, sampleRate: Int, offsetSec: Double, n: Int): FloatArray {
        if (n <= 0) return FloatArray(0)
        val out = FloatArray(n)
        if (sampleRate <= 0) return out
        val start = f64Mul(offsetSec, sampleRate.toDouble())
        val step = sampleRate.toDouble() / FINGERPRINT_RATE.toDouble()
        for (i in 0 until n) {
            val pos = f64Add(start, f64Mul(i.toDouble(), step))
            val k = pos.toInt()
            if (k < 0 || k >= pcm.size) break
            val frac = f64Sub(pos, k.toDouble()).toFloat()
            out[i] = if (frac == 0f || k + 1 >= pcm.size) {
                pcm[k]
            } else {
                f32Add(f32Mul(pcm[k], 1f - frac), f32Mul(pcm[k + 1], frac))
            }
        }
        return out
    }

    internal data class AdaptiveChoice(
        val usedSeconds: Double,
        val formDuration: Int,
        val action: AdaptiveAction
    )

    internal fun chooseAdaptiveLength(sec: Double): AdaptiveChoice {
        require(!sec.isNaN() && !sec.isInfinite()) { "Invalid duration: $sec" }
        require(sec >= ADAPTIVE_MIN_SECONDS) {
            "Audio too short: need at least $ADAPTIVE_MIN_SECONDS s (got $sec s)"
        }
        var best = 0
        var bestDiff = Double.POSITIVE_INFINITY
        for (b in ADAPTIVE_BUCKETS) {
            val d = abs(b.toDouble() - sec)
            if (d <= ADAPTIVE_TOLERANCE && d <= bestDiff) {
                best = b
                bestDiff = d
            }
        }
        if (best != 0) {
            return AdaptiveChoice(sec, best, AdaptiveAction.KEEP)
        }
        if (sec > ADAPTIVE_MAX_SECONDS) {
            return AdaptiveChoice(
                ADAPTIVE_MAX_SECONDS,
                ADAPTIVE_BUCKETS.last(),
                AdaptiveAction.TRUNCATE
            )
        }
        var lowerF = 0
        var upperF = 0
        var lowerTarget = 0.0
        var upperTarget = 0.0
        for (b in ADAPTIVE_BUCKETS) {
            if (b.toDouble() + ADAPTIVE_TOLERANCE < sec) {
                lowerF = b
                lowerTarget = b.toDouble() + ADAPTIVE_TOLERANCE
            }
            if (b.toDouble() - ADAPTIVE_TOLERANCE > sec && upperF == 0) {
                upperF = b
                upperTarget = b.toDouble() - ADAPTIVE_TOLERANCE
            }
        }
        if (lowerF == 0 || upperF == 0) {
            return AdaptiveChoice(
                ADAPTIVE_MAX_SECONDS,
                ADAPTIVE_BUCKETS.last(),
                AdaptiveAction.TRUNCATE
            )
        }
        return if (upperTarget - sec <= sec - lowerTarget) {
            AdaptiveChoice(upperTarget, upperF, AdaptiveAction.PAD)
        } else {
            AdaptiveChoice(lowerTarget, lowerF, AdaptiveAction.TRUNCATE)
        }
    }

    /**
     * Computes a fixed 6-second base64 AFP fingerprint ("rawdata") matching afp.wasm.
     */
    fun fingerprint(pcm: FloatArray, sampleRate: Int, offsetSec: Double = 0.0): String {
        require(sampleRate > 0) { "Invalid sample rate: $sampleRate" }
        require(!offsetSec.isNaN() && !offsetSec.isInfinite()) { "Invalid offset: $offsetSec" }
        val n = FINGERPRINT_RATE * FINGERPRINT_SECONDS
        val step = sampleRate.toDouble() / FINGERPRINT_RATE.toDouble()
        val start = offsetSec * sampleRate.toDouble()
        val last = f64Add(start, f64Mul((n - 1).toDouble(), step))
        require(start >= 0.0 && last < pcm.size.toDouble()) {
            "Audio too short: need $FINGERPRINT_SECONDS s from offset $offsetSec s"
        }
        val resampled = resampleAt(pcm, sampleRate, offsetSec, n)
        val raw = fingerprintRawSamples(resampled)
        require(raw.size > 64) { "Fingerprint too short (${raw.size} bytes)" }
        return Base64.getEncoder().encodeToString(raw)
    }

    /**
     * Computes an adaptive-length base64 AFP fingerprint (2..16 s) matching the
     * NetEase endpoint's duration bucket rules. Pass seconds <= 0 to use all available
     * audio starting at offsetSec (capped at 16 s).
     */
    fun fingerprintAdaptive(
        pcm: FloatArray,
        sampleRate: Int,
        offsetSec: Double = 0.0,
        seconds: Double = 0.0
    ): AdaptiveFingerprintResult {
        require(sampleRate > 0) { "Invalid sample rate: $sampleRate" }
        require(!offsetSec.isNaN() && !offsetSec.isInfinite() && offsetSec >= 0.0) {
            "Invalid offset: $offsetSec"
        }
        val start = offsetSec * sampleRate.toDouble()
        require(start < pcm.size.toDouble()) { "Offset is past the end of the audio" }
        val available = (pcm.size.toDouble() - start) / sampleRate.toDouble()
        val req = if (seconds <= 0.0 || seconds > available) available else seconds
        val choice = chooseAdaptiveLength(req)
        val n = Math.round(choice.usedSeconds * FINGERPRINT_RATE.toDouble()).toInt()
        require(n >= FFT_LEN) { "Audio too short: $n samples" }
        val resampled = resampleAt(pcm, sampleRate, offsetSec, n)
        val raw = fingerprintRawSamples(resampled)
        val info = FingerprintInfo(
            duration = choice.formDuration,
            used = n.toDouble() / FINGERPRINT_RATE.toDouble(),
            requested = req,
            action = choice.action
        )
        return AdaptiveFingerprintResult(
            base64Fingerprint = Base64.getEncoder().encodeToString(raw),
            info = info
        )
    }

    internal fun fingerprintRawSamples(pcm8k: FloatArray): ByteArray {
        val (spec, frames) = spectrogram(pcm8k)
        val peaks = extractPeaks(spec, frames)
        val plain = buildPlaintext(peaks, pcm8k.size.toFloat() / FINGERPRINT_RATE.toFloat())
        return encryptFingerprint(plain)
    }

    internal fun spectrogram(pcm8k: FloatArray): Pair<FloatArray, Int> {
        require(pcm8k.size >= FFT_LEN) { "Audio too short for FFT frame" }
        val frames = 1 + (pcm8k.size - FFT_LEN) / HOP_LEN
        val spec = FloatArray(frames * SPEC_BINS)
        val win = hamming
        val fft = fft2048
        val inRe = FloatArray(FFT_LEN)
        val inIm = FloatArray(FFT_LEN)
        val outRe = FloatArray(FFT_LEN)
        val outIm = FloatArray(FFT_LEN)

        for (f in 0 until frames) {
            val base = f * HOP_LEN
            for (i in 0 until FFT_LEN) {
                inRe[i] = f32Mul(pcm8k[base + i], win[i])
                inIm[i] = 0f
            }
            fft.exec(outRe, outIm, inRe, inIm)
            val specBase = f * SPEC_BINS
            for (b in 0 until SPEC_BINS) {
                val re = outRe[b]
                val im = outIm[b]
                spec[specBase + b] = f32Add(f32Mul(re, re), f32Mul(im, im))
            }
        }
        return spec to frames
    }

    internal fun extractPeaks(spec: FloatArray, frames: Int): List<AfpPeak> {
        val mat = FloatArray(BAND_BINS * frames)
        var idx = 0
        for (b in 0 until BAND_BINS) {
            val off = b + FREQ_LO_BIN
            for (f in 0 until frames) {
                mat[idx++] = sqrt(spec[f * SPEC_BINS + off].toDouble()).toFloat()
            }
        }

        var sumAll = 0.0
        for (i in mat.indices) {
            val v = if (mat[i] < EPS) EPS else mat[i]
            val l = logf32(v)
            mat[i] = l
            sumAll += l.toDouble()
        }
        val mean = (sumAll / mat.size.toDouble()).toFloat()
        for (i in mat.indices) {
            mat[i] = f32Sub(mat[i], mean)
        }

        // 3x3 local maxima (skips next frame after a peak to match afp.wasm quirk)
        val rawPeaks = ArrayList<AfpPeak>(256)
        for (b in 0 until BAND_BINS) {
            val b0 = maxOf(0, b - 1)
            val b1 = minOf(BAND_BINS, b + 2)
            val row = b * frames
            var f = 0
            while (f < frames) {
                val c = mat[row + f]
                val f0 = maxOf(0, f - 1)
                val f1 = minOf(frames, f + 2)
                var hasGreater = false
                var bb = b0
                while (bb < b1 && !hasGreater) {
                    val r = bb * frames
                    var ff = f0
                    while (ff < f1) {
                        if (mat[r + ff] > c) {
                            hasGreater = true
                            break
                        }
                        ff++
                    }
                    bb++
                }
                if (!hasGreater) {
                    rawPeaks.add(AfpPeak(b, f, c))
                    f += 2
                } else {
                    f++
                }
            }
        }

        // Interference filter over +-10 bins / +-5 frames
        val filtered = ArrayList<AfpPeak>(rawPeaks.size)
        for (p in rawPeaks) {
            val c = p.value
            if (c <= 0f) continue
            val b0 = maxOf(0, p.bin - FILTER_FREQ)
            val b1 = minOf(BAND_BINS, p.bin + FILTER_FREQ + 1)
            val f0 = maxOf(0, p.frame - FILTER_TIME)
            val f1 = minOf(frames, p.frame + FILTER_TIME + 1)
            var sum = 0f
            var count = 0
            for (bb in b0 until b1) {
                val r = bb * frames
                for (ff in f0 until f1) {
                    sum = f32Add(sum, mat[r + ff])
                    count++
                }
            }
            val m = f32Div(sum, count.toFloat())
            if (m > 2f || f32Sub(c, m) > 1f) {
                filtered.add(p)
            }
        }

        // Rival-maximum suppression over +-30 bins / +-8 frames
        val survived = ArrayList<AfpPeak>(filtered.size)
        for (p in filtered) {
            val c = p.value
            val b0 = maxOf(0, p.bin - NMS_FREQ_RAD)
            val b1 = minOf(BAND_BINS, p.bin + NMS_FREQ_RAD + 1)
            val f0 = maxOf(0, p.frame - NMS_TIME_RAD)
            val f1 = minOf(frames, p.frame + NMS_TIME_RAD + 1)
            var shadowed = false
            var bb = b0
            while (bb < b1 && !shadowed) {
                val r = bb * frames
                var ff = f0
                while (ff < f1) {
                    if (mat[r + ff] > c) {
                        shadowed = true
                        break
                    }
                    ff++
                }
                bb++
            }
            if (!shadowed) {
                survived.add(AfpPeak(p.bin + FREQ_LO_BIN, p.frame, c))
            }
        }

        survived.sortWith(compareBy<AfpPeak> { it.frame }.thenBy { it.bin })
        return survived
    }

    internal fun buildPlaintext(peaks: List<AfpPeak>, duration: Float): ByteArray {
        val verBytes = VER_STR.toByteArray(Charsets.US_ASCII)
        val out = ByteArrayOutputStream(128 + peaks.size * 12)
        fun writeU32(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeF32(v: Float) = writeU32(java.lang.Float.floatToRawIntBits(v))

        writeU32(verBytes.size)
        out.write(verBytes)
        writeU32(0) // client+12 flag
        writeF32(0f) // client+20
        writeF32(duration)
        out.write("FPVER".toByteArray(Charsets.US_ASCII))
        writeU32(verBytes.size)
        out.write(verBytes)
        out.write("Peak".toByteArray(Charsets.US_ASCII))
        writeU32(peaks.size)
        for (p in peaks) {
            writeU32(p.bin)
            writeU32(p.frame)
            writeF32(p.value)
        }
        return out.toByteArray()
    }

    internal fun encryptFingerprint(plain: ByteArray): ByteArray {
        val deflater = Deflater(6)
        val compressed = try {
            deflater.setInput(plain)
            deflater.finish()
            val bos = ByteArrayOutputStream(plain.size)
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) bos.write(buf, 0, n)
            }
            bos.toByteArray()
        } finally {
            deflater.end()
        }

        val pad = BLOCK_LEN - (compressed.size % BLOCK_LEN)
        val padded = ByteArray(compressed.size + pad)
        System.arraycopy(compressed, 0, padded, 0, compressed.size)
        for (i in compressed.size until padded.size) {
            padded[i] = pad.toByte()
        }

        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec)
        return cipher.doFinal(padded)
    }

    internal fun decryptFingerprint(ciphertext: ByteArray): ByteArray {
        require(ciphertext.isNotEmpty() && ciphertext.size % BLOCK_LEN == 0) {
            "Bad ciphertext length"
        }
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKeySpec)
        val pt = cipher.doFinal(ciphertext)
        val pad = pt[pt.lastIndex].toInt() and 0xFF
        require(pad in 1..BLOCK_LEN && pad <= pt.size) { "Bad PKCS#7 padding" }
        val compressed = pt.copyOfRange(0, pt.size - pad)

        val inflater = java.util.zip.Inflater()
        return try {
            inflater.setInput(compressed)
            val bos = ByteArrayOutputStream(compressed.size * 2)
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n > 0) {
                    bos.write(buf, 0, n)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            bos.toByteArray()
        } finally {
            inflater.end()
        }
    }

    internal class KissFft(val n: Int) {
        private val factors: IntArray = factor(n)
        private val twRe = FloatArray(n)
        private val twIm = FloatArray(n)

        init {
            val s = 2.0 * PI / n.toDouble()
            for (i in 0 until n) {
                val p = -s * i.toDouble()
                twRe[i] = cos(p).toFloat()
                twIm[i] = sin(p).toFloat()
            }
        }

        private fun factor(size: Int): IntArray {
            var remaining = size
            val out = ArrayList<Int>()
            var p = 4
            val floorSqrt = floor(sqrt(remaining.toDouble())).toInt()
            while (true) {
                while (remaining % p != 0) {
                    p = when (p) {
                        4 -> 2
                        2 -> 3
                        else -> p + 2
                    }
                    if (p > floorSqrt) p = remaining
                }
                remaining /= p
                out.add(p)
                out.add(remaining)
                if (remaining <= 1) return out.toIntArray()
            }
        }

        fun exec(outRe: FloatArray, outIm: FloatArray, inRe: FloatArray, inIm: FloatArray) {
            work(outRe, outIm, 0, inRe, inIm, 0, 1, 1, 0)
        }

        private fun work(
            foutRe: FloatArray,
            foutIm: FloatArray,
            foutOff: Int,
            fRe: FloatArray,
            fIm: FloatArray,
            fOff: Int,
            fstride: Int,
            inStride: Int,
            factorIdx: Int
        ) {
            val p = factors[factorIdx]
            val m = factors[factorIdx + 1]
            if (m == 1) {
                var fi = fOff
                for (j in 0 until p) {
                    foutRe[foutOff + j] = fRe[fi]
                    foutIm[foutOff + j] = fIm[fi]
                    fi += fstride * inStride
                }
            } else {
                var fi = fOff
                for (j in 0 until p) {
                    work(
                        foutRe, foutIm, foutOff + j * m,
                        fRe, fIm, fi,
                        fstride * p, inStride, factorIdx + 2
                    )
                    fi += fstride * inStride
                }
            }
            when (p) {
                2 -> bfly2(foutRe, foutIm, foutOff, fstride, m)
                4 -> bfly4(foutRe, foutIm, foutOff, fstride, m)
                else -> error("KissFft: unsupported radix $p")
            }
        }

        private fun bfly2(
            foutRe: FloatArray,
            foutIm: FloatArray,
            off: Int,
            fstride: Int,
            m: Int
        ) {
            var tw = 0
            for (i in 0 until m) {
                val i0 = off + i
                val i1 = i0 + m
                val ar = foutRe[i1]
                val ai = foutIm[i1]
                val br = twRe[tw]
                val bi = twIm[tw]
                val tr = f32Sub(f32Mul(ar, br), f32Mul(ai, bi))
                val ti = f32Add(f32Mul(ar, bi), f32Mul(ai, br))
                tw += fstride
                val r0 = foutRe[i0]
                val m0 = foutIm[i0]
                foutRe[i1] = r0 - tr
                foutIm[i1] = m0 - ti
                foutRe[i0] = r0 + tr
                foutIm[i0] = m0 + ti
            }
        }

        private fun bfly4(
            foutRe: FloatArray,
            foutIm: FloatArray,
            off: Int,
            fstride: Int,
            m: Int
        ) {
            var tw1 = 0
            var tw2 = 0
            var tw3 = 0
            val m2 = 2 * m
            val m3 = 3 * m
            for (i in 0 until m) {
                val idx0 = off + i
                val idx1 = idx0 + m
                val idx2 = idx0 + m2
                val idx3 = idx0 + m3

                val s0r = f32Sub(f32Mul(foutRe[idx1], twRe[tw1]), f32Mul(foutIm[idx1], twIm[tw1]))
                val s0i = f32Add(f32Mul(foutRe[idx1], twIm[tw1]), f32Mul(foutIm[idx1], twRe[tw1]))

                val s1r = f32Sub(f32Mul(foutRe[idx2], twRe[tw2]), f32Mul(foutIm[idx2], twIm[tw2]))
                val s1i = f32Add(f32Mul(foutRe[idx2], twIm[tw2]), f32Mul(foutIm[idx2], twRe[tw2]))

                val s2r = f32Sub(f32Mul(foutRe[idx3], twRe[tw3]), f32Mul(foutIm[idx3], twIm[tw3]))
                val s2i = f32Add(f32Mul(foutRe[idx3], twIm[tw3]), f32Mul(foutIm[idx3], twRe[tw3]))

                val r0 = foutRe[idx0]
                val i0 = foutIm[idx0]
                val s5r = r0 - s1r
                val s5i = i0 - s1i
                val sum01r = r0 + s1r
                val sum01i = i0 + s1i

                val s3r = s0r + s2r
                val s3i = s0i + s2i
                val s4r = s0r - s2r
                val s4i = s0i - s2i

                foutRe[idx2] = sum01r - s3r
                foutIm[idx2] = sum01i - s3i
                tw1 += fstride
                tw2 += fstride * 2
                tw3 += fstride * 3
                foutRe[idx0] = sum01r + s3r
                foutIm[idx0] = sum01i + s3i
                foutRe[idx1] = s5r + s4i
                foutIm[idx1] = s5i - s4r
                foutRe[idx3] = s5r - s4i
                foutIm[idx3] = s5i + s4r
            }
        }
    }
}
