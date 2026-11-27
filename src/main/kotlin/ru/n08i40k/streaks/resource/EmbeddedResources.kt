package ru.n08i40k.streaks.resource

import android.util.Base64
import org.telegram.messenger.ApplicationLoader
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.util.Logger
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal object EmbeddedResources {
    private const val BLOCK_BEGIN = "# === EMBEDDED RESOURCES BEGIN ==="
    private const val BLOCK_END = "# === EMBEDDED RESOURCES END ==="

    private const val ROOT_ENTRY = "resources/"

    fun unpack(pluginFilePath: String): File {
        val cacheDir = File(
            ApplicationLoader.applicationContext.cacheDir,
            "${Plugin.ID}/plugins_resources_cache",
        ).apply { mkdirs() }

        val root = File(cacheDir, "resources")
        val stamp = File(cacheDir, "resources.sha256")

        val zip = readBlock(File(pluginFilePath))
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(zip)
            .toHexString()

        if (isUnpacked(root, stamp, sha256))
            return root

        Logger.info("Embedded resources are not unpacked yet. Extracting...")

        RandomAccessFile(File(cacheDir, "resources.lock"), "rw").use { lockFile ->
            val lock = lockFile.channel.lock()

            try {
                if (!isUnpacked(root, stamp, sha256))
                    extract(zip, cacheDir, root, stamp, sha256)
            } finally {
                lock.release()
            }
        }

        Logger.info("Embedded resources extracted successfully")

        return root
    }

    private fun readBlock(pluginFile: File): ByteArray {
        val payload = ByteArrayOutputStream()
        var collecting = false
        var completed = false

        pluginFile.bufferedReader().useLines { lines ->
            for (line in lines) {
                val stripped = line.trim()

                if (!collecting) {
                    collecting = stripped == BLOCK_BEGIN
                    continue
                }

                if (stripped == BLOCK_END) {
                    completed = true
                    break
                }

                if (stripped.startsWith("#"))
                    payload.write(Base64.decode(stripped.substring(1).trim(), Base64.DEFAULT))
            }
        }

        check(completed && payload.size() > 0) {
            "embedded resources.zip is missing or damaged, reinstall the plugin"
        }

        return payload.toByteArray()
    }

    private fun isUnpacked(root: File, stamp: File, sha256: String): Boolean =
        root.isDirectory && runCatching { stamp.readText().trim() == sha256 }.getOrDefault(false)

    private fun extract(zip: ByteArray, cacheDir: File, root: File, stamp: File, sha256: String) {
        val staging = File(cacheDir, "resources-staging")
        staging.deleteRecursively()
        staging.mkdirs()

        try {
            val stagingPrefix = staging.canonicalPath + File.separator

            ZipInputStream(zip.inputStream()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')

                    check(name.startsWith(ROOT_ENTRY)) { "Unexpected ZIP entry: ${entry.name}" }

                    val target = File(staging, name).canonicalFile
                    check(target.path.startsWith(stagingPrefix)) { "Unsafe ZIP entry: ${entry.name}" }

                    if (entry.isDirectory) {
                        target.mkdirs()
                        continue
                    }

                    target.parentFile?.mkdirs()
                    target.outputStream().use { input.copyTo(it) }
                }
            }

            val extractedRoot = File(staging, ROOT_ENTRY)
            check(extractedRoot.isDirectory) { "Resources ZIP does not contain $ROOT_ENTRY root" }

            stamp.delete()
            root.deleteRecursively()

            check(extractedRoot.renameTo(root)) { "Failed to move extracted resources into $root" }

            stamp.writeText(sha256)
        } finally {
            staging.deleteRecursively()
        }
    }
}
