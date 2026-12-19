package com.re4mobile.emulator

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

sealed interface GameValidationResult {
    data class Valid(
        val format: String,
        val sizeBytes: Long,
        val serialHint: String?,
    ) : GameValidationResult

    data class Invalid(val reason: String) : GameValidationResult
}

sealed interface BiosValidationResult {
    data class Valid(
        val sizeBytes: Long,
        val description: String,
    ) : BiosValidationResult

    data class Invalid(val reason: String) : BiosValidationResult
}

object GameFileValidator {

    private const val ISO_SECTOR_SIZE = 2048L
    private const val ISO_PVD_OFFSET = 16L * ISO_SECTOR_SIZE
    private val CHD_MAGIC = "MComprHD".toByteArray(StandardCharsets.US_ASCII)
    private const val PS2_BIOS_SIZE_BYTES = 4L * 1024L * 1024L

    fun validateGameFile(file: File): GameValidationResult {
        if (!file.exists() || !file.isFile) {
            return GameValidationResult.Invalid("File does not exist: ${file.name}")
        }
        val size = file.length()
        if (size < 64L * 1024L) {
            return GameValidationResult.Invalid("File is too small to be a PS2 disc image ($size bytes).")
        }
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                // Check CHD header first
                val head = ByteArray(8)
                raf.seek(0L)
                if (raf.read(head) == 8 && head.contentEquals(CHD_MAGIC)) {
                    return@use GameValidationResult.Valid(
                        format = "CHD",
                        sizeBytes = size,
                        serialHint = null,
                    )
                }

                // Check plain ISO 9660 Primary Volume Descriptor at sector 16 (0x8000)
                if (size >= ISO_PVD_OFFSET + 64L) {
                    val pvd = ByteArray(48)
                    raf.seek(ISO_PVD_OFFSET)
                    val read = raf.read(pvd)
                    if (read >= 40 &&
                        pvd[0] == 1.toByte() &&
                        pvd[1] == 'C'.code.toByte() &&
                        pvd[2] == 'D'.code.toByte() &&
                        pvd[3] == '0'.code.toByte() &&
                        pvd[4] == '0'.code.toByte() &&
                        pvd[5] == '1'.code.toByte()
                    ) {
                        val systemId = String(pvd, 8, 32, StandardCharsets.US_ASCII).trim()
                        val serialHint = extractSerialHint(file.name, systemId)
                        return@use GameValidationResult.Valid(
                            format = "ISO 9660",
                            sizeBytes = size,
                            serialHint = serialHint,
                        )
                    }
                }
                GameValidationResult.Invalid(
                    "Unsupported or corrupted image format. Expected plain PS2 ISO 9660 (.iso) or CHD (.chd)."
                )
            }
        }.getOrElse { err ->
            GameValidationResult.Invalid("Failed to read image: ${err.message ?: "I/O error"}")
        }
    }

    fun validateBiosFile(file: File): BiosValidationResult {
        if (!file.exists() || !file.isFile) {
            return BiosValidationResult.Invalid("BIOS file does not exist.")
        }
        val size = file.length()
        if (size < 512L * 1024L || size > 16L * 1024L * 1024L) {
            return BiosValidationResult.Invalid(
                "Invalid BIOS size ($size bytes). A standard PS2 BIOS dump is 4 MB (4,194,304 bytes)."
            )
        }
        val label = if (size == PS2_BIOS_SIZE_BYTES) {
            "4 MB PS2 BIOS candidate"
        } else {
            "BIOS image (${size / 1024} KB)"
        }
        return BiosValidationResult.Valid(sizeBytes = size, description = label)
    }

    fun extractSerialHint(fileName: String, systemId: String): String? {
        val regex = Regex("""(SLES|SLUS|SLPS|SLPM|SCES|SCUS|SCPS)[_-]?(\d{3})\.?(\d{2})""", RegexOption.IGNORE_CASE)
        val match = regex.find(fileName) ?: regex.find(systemId) ?: return null
        return "${match.groupValues[1].uppercase()}-${match.groupValues[2]}${match.groupValues[3]}"
    }

    fun formatBytes(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format("%.2f GB", gb)
        } else {
            String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
