package com.re4mobile.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile

class GameFileValidatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun rejectsMissingAndTinyFiles() {
        val missing = tmp.root.resolve("missing.iso")
        assertTrue(GameFileValidator.validateGameFile(missing) is GameValidationResult.Invalid)

        val tiny = tmp.newFile("tiny.iso").apply { writeBytes(ByteArray(128)) }
        assertTrue(GameFileValidator.validateGameFile(tiny) is GameValidationResult.Invalid)
    }

    @Test
    fun acceptsValidIso9660HeaderAndExtractsSerial() {
        val iso = tmp.newFile("Resident_Evil_4_SLES-53702.iso")
        RandomAccessFile(iso, "rw").use { raf ->
            raf.setLength(128L * 1024L)
            raf.seek(16L * 2048L)
            raf.write(byteArrayOf(1, 'C'.code.toByte(), 'D'.code.toByte(), '0'.code.toByte(), '0'.code.toByte(), '1'.code.toByte(), 1, 0))
            raf.write("PLAYSTATION                     ".toByteArray(Charsets.US_ASCII))
        }
        val res = GameFileValidator.validateGameFile(iso)
        assertTrue(res is GameValidationResult.Valid)
        val valid = res as GameValidationResult.Valid
        assertEquals("ISO 9660", valid.format)
        assertEquals("SLES-53702", valid.serialHint)
    }

    @Test
    fun acceptsValidChdMagic() {
        val chd = tmp.newFile("re4.chd")
        RandomAccessFile(chd, "rw").use { raf ->
            raf.setLength(128L * 1024L)
            raf.seek(0)
            raf.write("MComprHD".toByteArray(Charsets.US_ASCII))
        }
        val res = GameFileValidator.validateGameFile(chd)
        assertTrue(res is GameValidationResult.Valid)
        assertEquals("CHD", (res as GameValidationResult.Valid).format)
    }

    @Test
    fun validatesBiosSizeBounds() {
        val bad = tmp.newFile("bad.bin").apply { writeBytes(ByteArray(1024)) }
        assertTrue(GameFileValidator.validateBiosFile(bad) is BiosValidationResult.Invalid)

        val good = tmp.newFile("ps2.bin")
        RandomAccessFile(good, "rw").use { it.setLength(4L * 1024L * 1024L) }
        assertTrue(GameFileValidator.validateBiosFile(good) is BiosValidationResult.Valid)
    }
}

class EmulatorSettingsTest {
    @Test
    fun jsonRoundTripMatches() {
        val orig = EmulatorSettings(
            backend = GraphicsBackend.OPENGL_ES,
            upscaleMultiplier = 2.0f,
            aspectRatio = AspectRatioOption.STANDARD_4_3,
            audioVolume = 75,
            adpfEnabled = false,
            showPerfHud = false,
        )
        val restored = EmulatorSettings.fromJson(orig.toJson())
        assertEquals(orig, restored)
    }

    @Test
    fun aspectRatioEnumMatchesArmsx2NativeOrder() {
        assertEquals(0, AspectRatioOption.STRETCH.pcsx2Enum)
        assertEquals(1, AspectRatioOption.AUTO.pcsx2Enum)
        assertEquals(2, AspectRatioOption.STANDARD_4_3.pcsx2Enum)
        assertEquals(3, AspectRatioOption.WIDESCREEN_16_9.pcsx2Enum)
    }
}
