package com.re4mobile.emulator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kr.co.iefriends.pcsx2.NativeApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SaveStateInfo(
    val slot: Int,
    val exists: Boolean,
    val gamePath: String?,
    val thumbnail: Bitmap?,
)

data class MemoryCardInfo(
    val file: File,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

/**
 * Strictly separates original PS2 Memory Card saves (in-game typewriter saves)
 * from Emulator Save States (instant RAM snapshots).
 */
class SaveManager(private val dataRoot: File) {

    val memcardDir: File get() = File(dataRoot, "memcards")
    val saveStateDir: File get() = File(dataRoot, "sstates")
    val backupDir: File get() = File(dataRoot, "backups")

    fun ensureDirectories() {
        memcardDir.mkdirs()
        saveStateDir.mkdirs()
        backupDir.mkdirs()
    }

    fun listMemoryCards(): List<MemoryCardInfo> {
        if (!memcardDir.isDirectory) return emptyList()
        return memcardDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("ps2", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?.map { MemoryCardInfo(it, it.length(), it.lastModified()) }
            .orEmpty()
    }

    fun ensureDefaultMemoryCard(name: String = "Mcd001.ps2"): Boolean {
        ensureDirectories()
        val card = File(memcardDir, name)
        if (card.isFile && card.length() > 0) return true
        return runCatching {
            NativeApp.createMemoryCard(name, 1, 1)
        }.getOrDefault(false)
    }

    fun backupMemoryCard(card: File): File? {
        if (!card.isFile) return null
        ensureDirectories()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dst = File(backupDir, "${card.nameWithoutExtension}_$stamp.ps2")
        return runCatching {
            card.copyTo(dst, overwrite = false)
            dst
        }.getOrNull()
    }

    fun listSaveStateSlots(maxSlots: Int = 10): List<SaveStateInfo> {
        return (1..maxSlots).map { slot ->
            val path = runCatching { NativeApp.getGamePathSlot(slot) }.getOrNull()
            val imgBytes = runCatching { NativeApp.getImageSlot(slot) }.getOrNull()
            val bmp = imgBytes?.takeIf { it.isNotEmpty() }?.let {
                runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
            }
            SaveStateInfo(
                slot = slot,
                exists = !path.isNullOrBlank(),
                gamePath = path?.takeIf { it.isNotBlank() },
                thumbnail = bmp,
            )
        }
    }

    fun hasAutosave(): Boolean =
        runCatching { NativeApp.hasActiveVM() || NativeApp.hasAutosaveState() }.getOrDefault(false) &&
            runCatching { NativeApp.hasAutosaveState() }.getOrDefault(false)

    fun saveToSlot(slot: Int): Result<Unit> {
        if (!NativeApp.hasActiveVM()) return Result.failure(IllegalStateException("No game is running."))
        if (NativeApp.isMemcardBusy()) return Result.failure(IllegalStateException("Memory card is busy. Wait a moment."))
        val ok = runCatching { NativeApp.saveStateToSlot(slot) }.getOrDefault(false)
        return if (ok) Result.success(Unit) else Result.failure(IllegalStateException("Failed to save state to slot $slot."))
    }

    fun loadFromSlot(slot: Int): Result<Unit> {
        if (!NativeApp.hasActiveVM()) return Result.failure(IllegalStateException("No game is running."))
        val ok = runCatching { NativeApp.loadStateFromSlot(slot) }.getOrDefault(false)
        return if (ok) {
            Result.success(Unit)
        } else {
            val err = runCatching { NativeApp.getLastStateLoadError() }.getOrNull().orEmpty()
            Result.failure(IllegalStateException(err.ifBlank { "Failed to load slot $slot." }))
        }
    }

    fun saveAutosave(): Boolean {
        if (!NativeApp.hasActiveVM()) return false
        if (NativeApp.isMemcardBusy()) return false
        return runCatching { NativeApp.saveAutosaveState(3) }.getOrDefault(false)
    }

    fun loadAutosave(): Boolean {
        if (!NativeApp.hasActiveVM()) return false
        return runCatching { NativeApp.loadAutosaveState() }.getOrDefault(false)
    }
}
