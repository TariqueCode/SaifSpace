package bd.info.saif.space

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager

/**
 * Profile owner for the SaifSpace managed profile.
 *
 * SaifSpace v2 is Saif's own engine on Android public APIs: the system
 * creates a separate profile, apps install and run natively inside it
 * with their own accounts and data, and nothing is virtualised.
 */
class ProfileAdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return
        val admin = ComponentName(context, ProfileAdminReceiver::class.java)
        try {
            dpm.setProfileName(admin, "SaifSpace")
        } catch (_: Exception) {
        }
        try {
            dpm.setProfileEnabled(admin)
        } catch (_: Exception) {
        }
        // Open SaifSpace inside the new profile so Saif sees it is alive.
        val launch = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(launch)
        } catch (_: Exception) {
        }
    }

    companion object {
        fun adminComponent(context: Context): ComponentName =
            ComponentName(context, ProfileAdminReceiver::class.java)

        fun isProfileOwner(context: Context): Boolean {
            val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
            return try {
                dpm.isProfileOwnerApp(context.packageName)
            } catch (_: Exception) {
                false
            }
        }

        fun isManagedProfile(context: Context): Boolean {
            if (android.os.Build.VERSION.SDK_INT < 30) return isProfileOwner(context)
            val um = context.getSystemService(UserManager::class.java) ?: return false
            return try {
                um.isManagedProfile
            } catch (_: Exception) {
                isProfileOwner(context)
            }
        }
    }
}
