package com.example.data.local.storage

import android.content.Context
import android.graphics.Bitmap
import android.os.StatFs
import com.example.domain.model.PlanetWorldSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageOverview(
    val worldsCount: Int,
    val usedByWorldsBytes: Long,
    val exportsBytes: Long,
    val availableDeviceBytes: Long,
    val totalDeviceBytes: Long
)

data class LoadedWorldBundle(
    val snapshot: PlanetWorldSnapshot,
    val heights: FloatArray,
    val recoveredFromAutosave: Boolean
)

/**
 * Manages atomic local storage of worlds (JSON scene config + binary float heightmap + thumbnail),
 * autosave / crash recovery snapshots, and ZIP .miniplanet backup import/export.
 */
class WorldFileStorage(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(PlanetWorldSnapshot::class.java)

    val worldsRootDir: File
        get() = File(context.filesDir, "worlds").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    fun worldDir(worldId: String): File = File(worldsRootDir, worldId).apply { mkdirs() }

    fun saveWorld(
        snapshot: PlanetWorldSnapshot,
        heights: FloatArray,
        thumbnail: Bitmap? = null,
        isAutosave: Boolean = false
    ): Long {
        val dir = worldDir(snapshot.id)
        val jsonName = if (isAutosave) "autosave.json" else "snapshot.json"
        val binName = if (isAutosave) "autosave_heightmap.bin" else "heightmap.bin"

        val jsonStr = snapshotAdapter.toJson(snapshot)
        writeAtomicText(File(dir, jsonName), jsonStr)
        writeAtomicHeights(File(dir, binName), snapshot.resolution, heights)

        if (!isAutosave) {
            // Clear autosave once explicitly saved
            File(dir, "autosave.json").delete()
            File(dir, "autosave_heightmap.bin").delete()
        }

        if (thumbnail != null) {
            val thumbFile = File(dir, "thumb.png")
            val tmp = File(dir, "thumb.png.tmp")
            FileOutputStream(tmp).use { out ->
                thumbnail.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            if (thumbFile.exists()) thumbFile.delete()
            tmp.renameTo(thumbFile)
        }

        return computeDirSize(dir)
    }

    fun loadWorld(worldId: String, preferAutosave: Boolean = true): LoadedWorldBundle? {
        val dir = File(worldsRootDir, worldId)
        if (!dir.exists()) return null

        val autoJson = File(dir, "autosave.json")
        val autoBin = File(dir, "autosave_heightmap.bin")
        val useAutosave = preferAutosave && autoJson.exists() && autoBin.exists()

        val jsonFile = if (useAutosave) autoJson else File(dir, "snapshot.json")
        val binFile = if (useAutosave) autoBin else File(dir, "heightmap.bin")
        if (!jsonFile.exists() || !binFile.exists()) return null

        return try {
            val jsonText = jsonFile.readText(Charsets.UTF_8)
            val snapshot = snapshotAdapter.fromJson(jsonText) ?: return null
            val heights = readHeights(binFile, snapshot.resolution) ?: return null
            LoadedWorldBundle(snapshot, heights, useAutosave)
        } catch (_: Exception) {
            null
        }
    }

    fun discardAutosave(worldId: String) {
        val dir = File(worldsRootDir, worldId)
        File(dir, "autosave.json").delete()
        File(dir, "autosave_heightmap.bin").delete()
    }

    fun hasAutosave(worldId: String): Boolean {
        val dir = File(worldsRootDir, worldId)
        return File(dir, "autosave.json").exists() && File(dir, "autosave_heightmap.bin").exists()
    }

    fun deleteWorldFiles(worldId: String) {
        File(worldsRootDir, worldId).deleteRecursively()
    }

    fun thumbnailPathIfExists(worldId: String): String? {
        val f = File(worldDir(worldId), "thumb.png")
        return if (f.exists()) f.absolutePath else null
    }

    fun exportWorldZipBackup(snapshot: PlanetWorldSnapshot, heights: FloatArray, outStream: OutputStream) {
        ZipOutputStream(BufferedOutputStream(outStream)).use { zip ->
            zip.putNextEntry(ZipEntry("snapshot.json"))
            zip.write(snapshotAdapter.toJson(snapshot).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("heightmap.bin"))
            val dos = DataOutputStream(zip)
            dos.writeInt(HEIGHTMAP_MAGIC)
            dos.writeInt(1)
            dos.writeInt(snapshot.resolution)
            dos.writeInt(heights.size)
            for (h in heights) dos.writeFloat(h)
            dos.flush()
            zip.closeEntry()
        }
    }

    fun importWorldZipBackup(inputStream: InputStream): LoadedWorldBundle? {
        var jsonText: String? = null
        var rawBin: ByteArray? = null
        ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "snapshot.json" -> jsonText = zip.readBytes().toString(Charsets.UTF_8)
                    "heightmap.bin" -> rawBin = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val parsed = jsonText?.let { snapshotAdapter.fromJson(it) } ?: return null
        val bin = rawBin ?: return null
        val heights = readHeightsFromStream(bin.inputStream(), parsed.resolution) ?: return null

        // Assign fresh local ID if desired or preserve; assigning fresh ID prevents clobbering existing worlds
        val importedSnapshot = parsed.copy(
            id = UUID.randomUUID().toString(),
            name = "${parsed.name} (Imported)",
            updatedAt = System.currentTimeMillis()
        )
        return LoadedWorldBundle(importedSnapshot, heights, recoveredFromAutosave = false)
    }

    fun getStorageOverview(worldsCount: Int): StorageOverview {
        val stat = StatFs(context.filesDir.absolutePath)
        return StorageOverview(
            worldsCount = worldsCount,
            usedByWorldsBytes = computeDirSize(worldsRootDir),
            exportsBytes = computeDirSize(exportsDir),
            availableDeviceBytes = stat.availableBytes,
            totalDeviceBytes = stat.totalBytes
        )
    }

    fun clearExportsCache(): Long {
        val freed = computeDirSize(exportsDir)
        exportsDir.listFiles()?.forEach { it.deleteRecursively() }
        return freed
    }

    private fun writeAtomicText(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    private fun writeAtomicHeights(target: File, resolution: Int, heights: FloatArray) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { dos ->
            dos.writeInt(HEIGHTMAP_MAGIC)
            dos.writeInt(1) // format version
            dos.writeInt(resolution)
            dos.writeInt(heights.size)
            for (h in heights) dos.writeFloat(h)
        }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    private fun readHeights(file: File, expectedRes: Int): FloatArray? {
        return readHeightsFromStream(FileInputStream(file), expectedRes)
    }

    private fun readHeightsFromStream(stream: InputStream, expectedRes: Int): FloatArray? {
        return try {
            DataInputStream(BufferedInputStream(stream)).use { dis ->
                val magic = dis.readInt()
                if (magic != HEIGHTMAP_MAGIC) return null
                val version = dis.readInt()
                if (version != 1) return null
                val res = dis.readInt()
                if (res != expectedRes) return null
                val count = dis.readInt()
                val expectedCount = 6 * (res + 1) * (res + 1)
                if (count != expectedCount) return null
                FloatArray(count) { dis.readFloat() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    companion object {
        private const val HEIGHTMAP_MAGIC = 0x4D50484D // "MPHM"
    }
}
