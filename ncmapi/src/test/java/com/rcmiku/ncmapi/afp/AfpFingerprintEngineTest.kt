package com.rcmiku.ncmapi.afp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class AfpFingerprintEngineTest {

    // Golden ciphertext produced by original Node.js afp.wasm (testdata/sine.b64 in upstream repo).
    private val nodeSineGoldenB64 =
        "uLsYcabnjbmgFsxqyv/mkSfnvs84rKhuzILZ1sIWCKHKUBINuqGfMpBzluCcEaP+" +
            "IfFLrF3CrcTr63VuTDJszpBWBgk/cw9OaraFMaWs9/8Q95ITS5FZ0TiE1mnW37LQ" +
            "lhF2I/xdvfVYHutPXWBEFPR9CXUyAixr3ormVQJLc/ZH8/e4CJnDOQh3pvDg73XD" +
            "iViMxPCxxzsZJf81pM8rkQ=="

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun hashFloat32s(pcm: FloatArray): String {
        val buf = ByteBuffer.allocate(pcm.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in pcm) buf.putInt(java.lang.Float.floatToRawIntBits(v))
        return sha256Hex(buf.array())
    }

    private fun deterministicPcm44100(n: Int): FloatArray {
        val pcm = FloatArray(n)
        var x = 0x12345678
        for (i in 0 until n) {
            x = x * 1664525 + 1013904223
            pcm[i] = x.toFloat() / 2147483648.0f * 0.5f
        }
        return pcm
    }

    private fun lcgPcm(n: Int): FloatArray {
        val pcm = FloatArray(n)
        var x = 0x9e3779b9.toInt()
        for (i in 0 until n) {
            x = x * 1664525 + 1013904223
            pcm[i] = x.toFloat() / 2147483648.0f * 0.75f
        }
        return pcm
    }

    private fun squarePcm(n: Int, period: Int): FloatArray =
        FloatArray(n) { i -> if ((i / period) % 2 == 0) 0.5f else -0.5f }

    @Test
    fun hammingWindowMatchesReference() {
        val w = AfpFingerprintEngine.buildHammingWindow(2048)
        assertTrue(abs(w[0] - 0.08f) < 1e-6f)
        assertTrue(abs(w[1024] - 1.0f) < 1e-5f)
        for (i in 0 until 2048) {
            assertEquals(w[i], w[2047 - i])
        }
    }

    @Test
    fun fftImpulseAndSineMatchReference() {
        val fft = AfpFingerprintEngine.KissFft(2048)
        val inRe = FloatArray(2048)
        val inIm = FloatArray(2048)
        val outRe = FloatArray(2048)
        val outIm = FloatArray(2048)
        inRe[0] = 1f
        fft.exec(outRe, outIm, inRe, inIm)
        for (i in 0 until 2048) {
            assertTrue(abs(outRe[i] - 1f) < 1e-5f)
            assertTrue(abs(outIm[i]) < 1e-5f)
        }

        val bin = 64
        for (i in 0 until 2048) {
            inRe[i] = cos(2.0 * PI * bin * i / 2048.0).toFloat()
            inIm[i] = 0f
        }
        fft.exec(outRe, outIm, inRe, inIm)
        assertTrue(abs(outRe[bin] - 1024f) < 1f)
        assertTrue(abs(outRe[2048 - bin] - 1024f) < 1f)
    }

    @Test
    fun logf32MatchesReferencePrecisionAndEdgeCases() {
        for (x in floatArrayOf(1f, 2f, 0.5f, 10f, 0.001f, 1e-6f, 1e6f, 12345.678f)) {
            val got = AfpFingerprintEngine.logf32(x)
            val want = kotlin.math.ln(x.toDouble()).toFloat()
            val tol = 1e-5f * max(1f, abs(want))
            assertTrue("logf32($x) = $got, want ~$want", abs(got - want) <= tol)
        }
        assertEquals(0f, AfpFingerprintEngine.logf32(1f))
        assertEquals(Float.NEGATIVE_INFINITY, AfpFingerprintEngine.logf32(0f))
        assertTrue(AfpFingerprintEngine.logf32(-1f).isNaN())
    }

    @Test
    fun fingerprintMatchesOriginalNodeAfpWasmSineGolden() {
        val wantCt = Base64.getDecoder().decode(nodeSineGoldenB64)
        val wantPlain = AfpFingerprintEngine.decryptFingerprint(wantCt)

        val pcm = FloatArray(48000 * 6) { i -> (sin(i.toDouble() * 0.01) * 0.5).toFloat() }
        val fp = AfpFingerprintEngine.fingerprint(pcm, 48000, 0.0)
        val gotCt = Base64.getDecoder().decode(fp)
        val gotPlain = AfpFingerprintEngine.decryptFingerprint(gotCt)

        assertArrayEquals(wantPlain, gotPlain)
    }

    @Test
    fun resample44100MatchesUpstreamGoldenHash() {
        val pcm = deterministicPcm44100(44100 * 8)
        val resampled = AfpFingerprintEngine.resampleAt(
            pcm,
            44100,
            0.5,
            AfpFingerprintEngine.FINGERPRINT_RATE * AfpFingerprintEngine.FINGERPRINT_SECONDS
        )
        assertEquals(
            "1f35a01feae949e136078949556ed442347347a666a6360a604ba16d1421cc18",
            hashFloat32s(resampled)
        )
    }

    @Test
    fun fingerprint44100MatchesUpstreamGoldenHash() {
        val pcm = deterministicPcm44100(44100 * 8)
        val expected = "67cc732d4d152e7e13d8f7673a126f582f517a589b40fcb307b503307b1a904c"

        val fixed = AfpFingerprintEngine.fingerprint(pcm, 44100, 0.5)
        val fixedPlain = AfpFingerprintEngine.decryptFingerprint(Base64.getDecoder().decode(fixed))
        assertEquals(expected, sha256Hex(fixedPlain))

        val adaptive = AfpFingerprintEngine.fingerprintAdaptive(pcm, 44100, 0.5, 6.0)
        assertEquals(6, adaptive.info.duration)
        assertEquals(AdaptiveAction.KEEP, adaptive.info.action)
        val adaptivePlain = AfpFingerprintEngine.decryptFingerprint(
            Base64.getDecoder().decode(adaptive.base64Fingerprint)
        )
        assertEquals(expected, sha256Hex(adaptivePlain))
    }

    @Test
    fun fingerprintMatchesAllUpstreamWasmGoldenVectors() {
        val cases = listOf(
            Triple("8k-lcg", lcgPcm(8000 * 6) to 8000, 0.0 to "9180ade8ae74717e0c20a36af76112eb210478cca0dcc3eceb48ac2b6b1f1984"),
            Triple("8k-square", squarePcm(8000 * 6, 40) to 8000, 0.0 to "9d326e315f6a88c62fcbf332138a2ca5f9459a64379ec83ed366a918eb8f16f0"),
            Triple("48k-lcg", lcgPcm(48000 * 8) to 48000, 1.0 to "78ce87c23e2b0471ac8ec44152283692406d3c873726e65c630e572170f2ffa0")
        )
        for ((name, audio, spec) in cases) {
            val (pcm, rate) = audio
            val (off, wantHash) = spec
            val fp = AfpFingerprintEngine.fingerprint(pcm, rate, off)
            val plain = AfpFingerprintEngine.decryptFingerprint(Base64.getDecoder().decode(fp))
            assertEquals("Mismatch for $name", wantHash, sha256Hex(plain))
        }
    }

    @Test
    fun adaptiveLengthBucketsCoverProgressiveWindows() {
        val c3 = AfpFingerprintEngine.chooseAdaptiveLength(3.0)
        assertEquals(3, c3.formDuration)
        assertEquals(AdaptiveAction.KEEP, c3.action)

        val c6 = AfpFingerprintEngine.chooseAdaptiveLength(6.0)
        assertEquals(6, c6.formDuration)
        assertEquals(AdaptiveAction.KEEP, c6.action)

        val c75 = AfpFingerprintEngine.chooseAdaptiveLength(7.5)
        assertEquals(9, c75.formDuration)
        assertEquals(8.0, c75.usedSeconds, 1e-9)
        assertEquals(AdaptiveAction.PAD, c75.action)

        val c12 = AfpFingerprintEngine.chooseAdaptiveLength(12.0)
        assertEquals(12, c12.formDuration)
        assertEquals(AdaptiveAction.KEEP, c12.action)

        val c20 = AfpFingerprintEngine.chooseAdaptiveLength(20.0)
        assertEquals(15, c20.formDuration)
        assertEquals(16.0, c20.usedSeconds, 1e-9)
        assertEquals(AdaptiveAction.TRUNCATE, c20.action)
    }

    @Test
    fun pcm16StereoDownmixesToMono() {
        val stereo = shortArrayOf(16384, -16384, 16384, 16384)
        val mono = AfpFingerprintEngine.pcm16ToMonoFloat(stereo, channels = 2)
        assertEquals(2, mono.size)
        assertEquals(0.0f, mono[0], 1e-5f)
        assertEquals(0.5f, mono[1], 1e-5f)
    }
}
