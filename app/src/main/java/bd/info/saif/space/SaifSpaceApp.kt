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
        // Local diagnostics: keep this app's own logcat in a file so the
        // user can share it. Never uploaded automatically.
        try {
            val logFile = File(filesDir, "diagnostics.log")
            if (logFile.length() > 2_000_000) logFile.delete()
            Thread {
                try {
                    val proc = Runtime.getRuntime().exec(
                        arrayOf("logcat", "-v", "time", "*:W"))
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        try { logFile.appendText(line + "\n") } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            }.apply { isDaemon = true }.start()
        } catch (_: Exception) {}
        if (engineError != null) return
        val proc = try {
            if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
            else packageName
        } catch (_: Throwable) { packageName }
        val init = Runnable {
            try {
                BlackBoxCore.get().doCreate()
            } catch (e: Throwable) {
                engineError = e.toString()
                logCrash("engine-create", e)
            }
        }
        // Main (UI) process: never block the splash screen on engine startup.
        // Clone/server processes keep synchronous init, as the engine expects.
        if (proc == packageName) Thread(init, "engine-init").start() else init.run()
    }
}
