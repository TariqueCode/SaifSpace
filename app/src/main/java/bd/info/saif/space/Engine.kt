package bd.info.saif.space

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.env.BEnvironment
import java.io.File

/** Thin wrapper over the vendored engine; UI never calls Bcore directly. */
object Engine {
    private val core get() = BlackBoxCore.get()

    fun onReady(cb: () -> Unit) = core.addServiceAvailableCallback { cb() }
    fun waitReady(ms: Long): Boolean = core.waitForServicesAvailable(ms)

    fun cloneInstalled(c: Context, pkg: String, userId: Int): Pair<Boolean, String?> {
        // File route so split APKs of the installed app are copied too.
        val info = try {
            c.packageManager.getApplicationInfo(pkg, 0)
        } catch (e: Exception) {
            return false to e.message
        }
        val splits = info.splitSourceDirs?.map { File(it) } ?: emptyList()
        val r = if (splits.isEmpty())
            core.installPackageAsUser(File(info.sourceDir), userId)
        else core.installPackageAsUser(File(info.sourceDir), splits, userId)
        return r.success to r.msg
    }

    fun installFiles(base: File, splits: List<File>, userId: Int): Pair<Boolean, String?> {
        val r = core.installPackageAsUser(base, splits, userId)
        return r.success to r.msg
    }

    fun launch(pkg: String, userId: Int): Boolean = core.launchApk(pkg, userId)
    fun isInstalled(pkg: String, userId: Int): Boolean = core.isInstalled(pkg, userId)
    fun deleteClone(pkg: String, userId: Int) = core.uninstallPackageAsUser(pkg, userId)
    fun clearData(pkg: String, userId: Int) = core.clearPackage(pkg, userId)
    fun stop(pkg: String, userId: Int) = core.stopPackage(pkg, userId)

    fun createSpace(userId: Int) {
        core.createUser(userId)
    }

    fun deleteSpace(userId: Int) = core.deleteUser(userId)

    fun gmsSupported(): Boolean = core.isSupportGms()
    fun gmsInstalled(userId: Int): Boolean = core.isInstallGms(userId)
    fun installGms(userId: Int): Pair<Boolean, String?> {
        val r = core.installGms(userId)
        return r.success to r.msg
    }

    fun cloneDataDir(pkg: String, userId: Int): File = BEnvironment.getDataDir(pkg, userId)

    fun dirSize(f: File): Long {
        if (!f.exists()) return 0
        if (f.isFile) return f.length()
        var total = 0L
        f.listFiles()?.forEach { total += dirSize(it) }
        return total
    }

    fun clearCache(pkg: String, userId: Int) {
        val cache = File(cloneDataDir(pkg, userId), "cache")
        cache.deleteRecursively()
    }

    data class InstalledApp(
        val pkg: String,
        val label: String,
        val system: Boolean,
        val info: ApplicationInfo
    )

    fun installedApps(c: Context): List<InstalledApp> {
        val pm = c.packageManager
        val flags = PackageManager.GET_META_DATA
        return pm.getInstalledApplications(flags)
            .filter { it.packageName != c.packageName }
            .map {
                InstalledApp(
                    pkg = it.packageName,
                    label = pm.getApplicationLabel(it).toString(),
                    system = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    info = it
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
