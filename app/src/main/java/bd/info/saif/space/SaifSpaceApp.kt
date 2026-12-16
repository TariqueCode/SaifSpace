package bd.info.saif.space

import android.app.Application
import android.content.Context
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration
import java.io.File

class SaifSpaceApp : Application() {

    companion object {
        @Volatile var engineError: String? = null
    }

    private fun logCrash(tag: String, error: Throwable) {
        try {
            val stamp = java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", java.util.Locale.US
            ).format(java.util.Date())
            File(filesDir, "crash.log").appendText(
                "\n=== $stamp · $tag ===\n" + android.util.Log.getStackTraceString(error) + "\n"
            )
        } catch (_: Exception) {
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            logCrash(thread.name, error)
            previous?.uncaughtException(thread, error)
        }
        try {
            BlackBoxCore.get().closeCodeInit()
            BlackBoxCore.get().doAttachBaseContext(base, object : ClientConfiguration() {
                override fun getHostPackageName(): String = "bd.info.saif.space"
                override fun requestInstallPackage(file: File, userId: Int): Boolean = false
            })
        } catch (e: Throwable) {
            engineError = e.toString()
            logCrash("engine-attach", e)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (engineError == null) {
            try {
                BlackBoxCore.get().doCreate()
            } catch (e: Throwable) {
                engineError = e.toString()
                logCrash("engine-create", e)
            }
        }
    }
}
