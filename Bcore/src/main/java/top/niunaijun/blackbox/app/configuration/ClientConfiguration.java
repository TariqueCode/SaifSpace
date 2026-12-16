package top.niunaijun.blackbox.app.configuration;

import java.io.File;

/**
 * Host configuration. SaifSpace strip: no root hiding, no VPN mode, no
 * FLAG_SECURE disabling and no log-upload configuration exist here.
 */
public abstract class ClientConfiguration {

    public abstract String getHostPackageName();

    public boolean isEnableDaemonService() {
        return true;
    }

    public boolean isEnableLauncherActivity() {
        return true;
    }

    public boolean requestInstallPackage(File file, int userId) {
        return false;
    }
}
