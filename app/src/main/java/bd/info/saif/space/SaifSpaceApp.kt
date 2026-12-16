package bd.info.saif.space

import android.app.Application
import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration
import java.io.File

class SaifSpaceApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        BlackBoxCore.get().closeCodeInit()
        BlackBoxCore.get().doAttachBaseContext(base, object : ClientConfiguration() {
            override fun getHostPackageName(): String = "bd.info.saif.space"
            override fun requestInstallPackage(file: File, userId: Int): Boolean = false
        })
    }

    override fun onCreate() {
        super.onCreate()
        // Local crash log only: stored on device, never auto-uploaded.
        // The user can view, share or clear it in Settings > Crash logs.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val stamp = java.text.SimpleDateFormat(
                    "yyyy-MM-dd HH:mm:ss", java.util.Locale.US
                ).format(java.util.Date())
                File(filesDir, "crash.log").appendText(
                    "\n=== $stamp · ${thread.name} ===\n" +
                        android.util.Log.getStackTraceString(error) + "\n"
                )
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
        BlackBoxCore.get().doCreate()
    }
}
