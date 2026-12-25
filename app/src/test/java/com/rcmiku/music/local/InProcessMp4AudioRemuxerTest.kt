package com.rcmiku.music.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

class InProcessMp4AudioRemuxerTest {

    private fun box(type: String, writer: (DataOutputStream) -> Unit): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeInt(0)
        dos.write(type.toByteArray(Charsets.US_ASCII))
        writer(dos)
        dos.flush()
        val out = baos.toByteArray()
        val len = out.size
        out[0] = ((len ushr 24) and 0xFF).toByte()
        out[1] = ((len ushr 16) and 0xFF).toByte()
        out[2] = ((len ushr 8) and 0xFF).toByte()
        out[3] = (len and 0xFF).toByte()
        return out
    }

    /**
     * Synthesizes a minimal valid non-fragmented ISO BMFF MP4 containing:
     * - 1 dummy video track ("vide")
     * - 1 AAC ("mp4a") audio track ("soun") with N deterministic payloads
     */
    private fun buildSyntheticMp4(
        samplePayloads: List<ByteArray>,
        timescale: Int = 1000,
        sampleDelta: Int = 1000,
        fragmented: Boolean = false
    ): ByteArray {
        val ftyp = box("ftyp") { dos ->
            dos.write("isom".toByteArray(Charsets.US_ASCII))
            dos.writeInt(0)
            dos.write("isom".toByteArray(Charsets.US_ASCII))
            dos.write("mp42".toByteArray(Charsets.US_ASCII))
        }

        val mdatPayload = ByteArrayOutputStream().apply {
            samplePayloads.forEach { write(it) }
        }.toByteArray()
        val mdat = box("mdat") { dos -> dos.write(mdatPayload) }

        val firstAudioOffset = ftyp.size + 8 // immediately after ftyp + mdat header

        val videTrak = box("trak") { dos ->
            dos.write(box("mdia") { m ->
                m.write(box("hdlr") { h ->
                    h.writeInt(0)
                    h.writeInt(0)
                    h.write("vide".toByteArray(Charsets.US_ASCII))
                    repeat(3) { h.writeInt(0) }
                    h.write("VideoHandler\u0000".toByteArray(Charsets.US_ASCII))
                })
            })
        }

        val mp4aEntry = box("mp4a") { dos ->
            repeat(6) { dos.writeByte(0) } // reserved
            dos.writeShort(1) // data_reference_index
            repeat(2) { dos.writeInt(0) } // reserved
            dos.writeShort(2) // channelcount
            dos.writeShort(16) // samplesize
            dos.writeInt(0) // pre_defined + reserved
            dos.writeInt(48000 shl 16) // samplerate 16.16 fixed
        }
        val stsd = box("stsd") { dos ->
            dos.writeInt(0)
            dos.writeInt(1)
            dos.write(mp4aEntry)
        }
        val stts = box("stts") { dos ->
            dos.writeInt(0)
            dos.writeInt(1)
            dos.writeInt(samplePayloads.size)
            dos.writeInt(sampleDelta)
        }
        val stsc = box("stsc") { dos ->
            dos.writeInt(0)
            dos.writeInt(1)
            dos.writeInt(1) // first_chunk
            dos.writeInt(samplePayloads.size) // all samples in 1 chunk
            dos.writeInt(1) // desc index
        }
        val stsz = box("stsz") { dos ->
            dos.writeInt(0)
            dos.writeInt(0) // variable size
            dos.writeInt(samplePayloads.size)
            samplePayloads.forEach { dos.writeInt(it.size) }
        }
        val stco = box("stco") { dos ->
            dos.writeInt(0)
            dos.writeInt(1)
            dos.writeInt(firstAudioOffset)
        }

        val sounTrak = box("trak") { dos ->
            dos.write(box("mdia") { m ->
                m.write(box("mdhd") { md ->
                    md.writeInt(0) // version 0
                    md.writeInt(0)
                    md.writeInt(0)
                    md.writeInt(timescale)
                    md.writeInt(samplePayloads.size * sampleDelta)
                    md.writeShort(0x55C4) // "und"
                    md.writeShort(0)
                })
                m.write(box("hdlr") { h ->
                    h.writeInt(0)
                    h.writeInt(0)
                    h.write("soun".toByteArray(Charsets.US_ASCII))
                    repeat(3) { h.writeInt(0) }
                    h.write("SoundHandler\u0000".toByteArray(Charsets.US_ASCII))
                })
                m.write(box("minf") { minf ->
                    minf.write(box("stbl") { stbl ->
                        stbl.write(stsd)
                        stbl.write(stts)
                        stbl.write(stsc)
                        stbl.write(stsz)
                        stbl.write(stco)
                    })
                })
            })
        }

        val moov = box("moov") { dos ->
            dos.write(videTrak)
            dos.write(sounTrak)
            if (fragmented) {
                dos.write(box("mvex") { it.writeInt(0) })
            }
        }

        return ByteArrayOutputStream().apply {
            write(ftyp)
            write(mdat)
            write(moov)
        }.toByteArray()
    }

    private fun extractMdatBytes(m4aBytes: ByteArray): ByteArray {
        var pos = 0
        while (pos + 8 <= m4aBytes.size) {
            val buf = ByteBuffer.wrap(m4aBytes, pos, 8)
            val size = buf.int
            val typeBytes = ByteArray(4)
            buf.get(typeBytes)
            val type = String(typeBytes, Charsets.US_ASCII)
            if (type == "mdat") {
                return m4aBytes.copyOfRange(pos + 8, pos + size)
            }
            pos += size
        }
        error("mdat box not found")
    }

    @Test
    fun mergeContiguousSpans_mergesAdjacentAndSplitsGaps() {
        val offsets = longArrayOf(100, 110, 125, 300, 320)
        val sizes = intArrayOf(10, 15, 20, 20, 30)
        val indices = intArrayOf(0, 1, 2, 3, 4)

        val spans = InProcessMp4AudioRemuxer.mergeContiguousSpans(offsets, sizes, indices)
        assertEquals(2, spans.size)
        assertEquals(FileCopySpan(100L, 45L), spans[0])
        assertEquals(FileCopySpan(300L, 50L), spans[1])
    }

    @Test
    fun remuxChannelToFile_fullTrackSingleTrimAndMultiSegmentMerge() {
        val payloads = listOf(
            byteArrayOf(0x01, 0x02, 0x03),
            byteArrayOf(0x11, 0x12, 0x13, 0x14),
            byteArrayOf(0x21, 0x22),
            byteArrayOf(0x31, 0x32, 0x33, 0x34, 0x35),
            byteArrayOf(0x41, 0x42, 0x43)
        )
        val srcFile = File.createTempFile("snowflake_test_src_", ".mp4")
        val fullOut = File.createTempFile("snowflake_test_full_", ".m4a")
        val trimOut = File.createTempFile("snowflake_test_trim_", ".m4a")
        val multiOut = File.createTempFile("snowflake_test_multi_", ".m4a")
        try {
            srcFile.writeBytes(buildSyntheticMp4(payloads))

            // Full track remux
            FileInputStream(srcFile).use { fis ->
                assertTrue(InProcessMp4AudioRemuxer.remuxChannelToFile(fis.channel, fullOut))
            }
            val fullMdat = extractMdatBytes(fullOut.readBytes())
            val expectedFull = ByteArrayOutputStream().apply { payloads.forEach { write(it) } }.toByteArray()
            assertTrue(expectedFull.contentEquals(fullMdat))
            assertTrue(fullOut.readBytes().toString(Charsets.ISO_8859_1).contains("M4A "))
            assertTrue(fullOut.readBytes().toString(Charsets.ISO_8859_1).contains("mp4a"))

            // Single-segment trim: samples 1..2 (pts 1s..2s)
            FileInputStream(srcFile).use { fis ->
                assertTrue(
                    InProcessMp4AudioRemuxer.remuxChannelToFile(
                        srcChannel = fis.channel,
                        outputFile = trimOut,
                        segments = listOf(VideoExtractSegment(id = 1L, startUs = 1_000_000L, endUs = 2_000_000L))
                    )
                )
            }
            val trimMdat = extractMdatBytes(trimOut.readBytes())
            val expectedTrim = payloads[1] + payloads[2]
            assertTrue(expectedTrim.contentEquals(trimMdat))

            // Multi-segment merge: sample 0 + sample 4
            FileInputStream(srcFile).use { fis ->
                assertTrue(
                    InProcessMp4AudioRemuxer.remuxChannelToFile(
                        srcChannel = fis.channel,
                        outputFile = multiOut,
                        segments = listOf(
                            VideoExtractSegment(id = 1L, startUs = 0L, endUs = 500_000L),
                            VideoExtractSegment(id = 2L, startUs = 4_000_000L, endUs = 5_000_000L)
                        )
                    )
                )
            }
            val multiMdat = extractMdatBytes(multiOut.readBytes())
            val expectedMulti = payloads[0] + payloads[4]
            assertTrue(expectedMulti.contentEquals(multiMdat))
        } finally {
            srcFile.delete()
            fullOut.delete()
            trimOut.delete()
            multiOut.delete()
        }
    }

    @Test
    fun remuxChannelToFile_rejectsNonMp4AndFragmentedMp4() {
        val nonMp4 = File.createTempFile("snowflake_bad_", ".mkv")
        val fragMp4 = File.createTempFile("snowflake_frag_", ".mp4")
        val out = File.createTempFile("snowflake_out_", ".m4a")
        try {
            nonMp4.writeBytes(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            FileInputStream(nonMp4).use { fis ->
                assertFalse(InProcessMp4AudioRemuxer.remuxChannelToFile(fis.channel, out))
            }

            fragMp4.writeBytes(buildSyntheticMp4(listOf(byteArrayOf(1, 2, 3)), fragmented = true))
            FileInputStream(fragMp4).use { fis ->
                assertFalse(InProcessMp4AudioRemuxer.remuxChannelToFile(fis.channel, out))
            }
        } finally {
            nonMp4.delete()
            fragMp4.delete()
            out.delete()
        }
    }
}
