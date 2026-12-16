package bd.info.saif.space

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ImportPlan(
    val pkg: String,
    val label: String,
    val base: File,
    val splits: List<File>,
    val fingerprint: String?,
    val systemFingerprint: String?,
    val format: String
) {
    val matchesSystem: Boolean? =
        if (fingerprint == null || systemFingerprint == null) null
        else fingerprint == systemFingerprint
}

/**
 * Parses APK / XAPK / APKM / APKS / ZIP packages for install into a space.
 * Guards: entry count, total uncompressed size, zip-slip paths, one package
 * name and one signing certificate across base + splits.
 */
object BundleImporter {
    private const val MAX_ENTRIES = 200
    private const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024

    fun fingerprint(c: Context, apkPath: String): String? = try {
        val info = c.packageManager.getPackageArchiveInfo(
            apkPath, PackageManager.GET_SIGNING_CERTIFICATES
        )
        val certs = info?.signingInfo?.apkContentsSigners
        if (certs.isNullOrEmpty()) null
        else MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray())
            .joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        null
    }

    fun systemFingerprint(c: Context, pkg: String): String? = try {
        val info = c.packageManager.getPackageInfo(
            pkg, PackageManager.GET_SIGNING_CERTIFICATES
        )
        val certs = info.signingInfo?.apkContentsSigners
        if (certs.isNullOrEmpty()) null
        else MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray())
            .joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        null
    }

    fun displayName(c: Context, uri: Uri): String {
        c.contentResolver.query(uri, null, null, null, null)?.use { cur ->
            val i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && cur.moveToFirst()) return cur.getString(i) ?: "package"
        }
        return uri.lastPathSegment ?: "package"
    }

    /** Returns plan or throws IllegalArgumentException with a user message. */
    fun prepare(c: Context, uri: Uri): ImportPlan {
        val name = displayName(c, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val work = File(c.cacheDir, "import_${System.currentTimeMillis()}")
        work.mkdirs()
        val downloaded = File(work, "package.bin")
        c.contentResolver.openInputStream(uri)?.use { input ->
            downloaded.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_TOTAL_BYTES) throw IllegalArgumentException("File is too large")
                    out.write(buf, 0, n)
                }
            }
        } ?: throw IllegalArgumentException("Could not open the selected file")

        // A bundle is a zip containing .apk entries; a single APK is a zip
        // containing AndroidManifest.xml and no nested .apk entries.
        val apkEntries = mutableListOf<String>()
        ZipInputStream(downloaded.inputStream()).use { zip ->
            var count = 0
            var entry = zip.nextEntry
            while (entry != null) {
                if (++count > MAX_ENTRIES * 20) throw IllegalArgumentException("Too many entries")
                if (!entry.isDirectory && entry.name.lowercase().endsWith(".apk")) {
                    apkEntries.add(entry.name)
                }
                entry = zip.nextEntry
            }
        }

        val apks: List<File>
        if (apkEntries.isEmpty()) {
            val single = File(work, "base.apk")
            downloaded.copyTo(single, overwrite = true)
            apks = listOf(single)
        } else {
            if (apkEntries.size > MAX_ENTRIES) throw IllegalArgumentException("Too many split APKs")
            val outDir = File(work, "splits").apply { mkdirs() }
            val canon = outDir.canonicalPath
            var total = 0L
            ZipInputStream(downloaded.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.lowercase().endsWith(".apk")) {
                        val safeName = File(entry.name).name
                        val out = File(outDir, safeName)
                        if (!out.canonicalPath.startsWith(canon)) {
                            throw IllegalArgumentException("Unsafe path in bundle: ${entry.name}")
                        }
                        out.outputStream().use { os ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = zip.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > MAX_TOTAL_BYTES) {
                                    throw IllegalArgumentException("Bundle is too large")
                                }
                                os.write(buf, 0, n)
                            }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
            apks = outDir.listFiles()?.filter { it.name.lowercase().endsWith(".apk") }
                ?: emptyList()
            if (apks.isEmpty()) throw IllegalArgumentException("No APK found in bundle")
        }

        // Identify base vs splits by name, falling back to the largest file.
        val base = apks.firstOrNull { it.name.lowercase().contains("base") }
            ?: apks.firstOrNull {
                val n = it.name.lowercase()
                !n.contains("split") && !n.contains("config.")
            }
            ?: apks.maxByOrNull { it.length() }!!
        val splits = apks.filter { it != base }

        val pm = c.packageManager
        val baseInfo = pm.getPackageArchiveInfo(base.absolutePath, 0)
            ?: throw IllegalArgumentException("Not a valid APK package")
        val pkg = baseInfo.packageName
        val baseFp = fingerprint(c, base.absolutePath)
        for (split in splits) {
            val si = pm.getPackageArchiveInfo(split.absolutePath, 0)
                ?: throw IllegalArgumentException("Invalid split APK: ${split.name}")
            if (si.packageName != pkg) {
                throw IllegalArgumentException(
                    "Split ${split.name} belongs to ${si.packageName}, not $pkg"
                )
            }
            val sfp = fingerprint(c, split.absolutePath)
            if (baseFp != null && sfp != null && sfp != baseFp) {
                throw IllegalArgumentException(
                    "Split ${split.name} is signed with a different certificate"
                )
            }
        }
        val label = try {
            val ai = baseInfo.applicationInfo
                ?: throw IllegalStateException("No application info")
            ai.sourceDir = base.absolutePath
            ai.publicSourceDir = base.absolutePath
            pm.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }
        return ImportPlan(
            pkg = pkg,
            label = label,
            base = base,
            splits = splits,
            fingerprint = baseFp,
            systemFingerprint = systemFingerprint(c, pkg),
            format = ext.ifEmpty { "apk" }
        )
    }
}
