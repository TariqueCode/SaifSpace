package top.niunaijun.blackbox.core.system;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

/**
 * Keeps the engine server process resident while clones run.
 *
 * SaifSpace change: this is a plain background service with NO
 * notification. The upstream version ran as a foreground service with a
 * permanent "Clones are running" notification, which the user found
 * annoying and asked to remove. Android may stop a background service
 * sooner than a foreground one; unrestricted battery access for
 * SaifSpace helps clones stay resident instead.
 */
public class DaemonService extends Service {
    public static final String TAG = "DaemonService";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "DaemonService onCreate");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "DaemonService onStartCommand");
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "DaemonService onDestroy");
        super.onDestroy();
    }

    /** Kept for manifest compatibility; no longer used. */
    public static class DaemonInnerService extends Service {
        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            stopSelf();
            return START_NOT_STICKY;
        }

        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }
    }
}
