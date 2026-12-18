package bd.info.saif.space

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * SaifSpace v2 — Saif's own engine on Android's Work Profile public APIs.
 *
 * Clones install and run natively inside a separate system profile:
 * same device, same everything, only the account and data are separate.
 * No virtualisation, no third-party engine, no running notification.
 */
class MainActivity : Activity() {

    private val dark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val bg get() = if (dark) Color.BLACK else Color.parseColor("#F6F4FF")
    private val surface get() = if (dark) Color.parseColor("#0B0630") else Color.WHITE
    private val textColor get() = if (dark) Color.WHITE else Color.parseColor("#10075D")
    private val muted get() = if (dark) Color.parseColor("#B9B3E6") else Color.parseColor("#4A4570")
    private val accent get() = if (dark) Color.parseColor("#1FE1FA") else Color.parseColor("#0467E6")

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        render()
    }

    private fun profileUser(): UserHandle? {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return null
        val me = Process.myUserHandle()
        return launcherApps.profiles.firstOrNull { it != me }
    }

    private fun render() {
        val statusBar = run {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), statusBar + dp(14), dp(18), dp(18))
        }
        root.addView(header())

        when {
            ProfileAdminReceiver.isManagedProfile(this) -> root.addView(profileSide())
            profileUser() == null -> root.addView(setupSide())
            else -> root.addView(homeSide(profileUser()!!))
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(root)
        })
    }

    private fun header(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        })
        row.addView(TextView(this).apply {
            text = "SaifSpace"
            textSize = 20f
            setTextColor(textColor)
            setPadding(dp(10), 0, 0, 0)
        })
        return row
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(surface)
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) }
    }

    private fun title(s: String): TextView = TextView(this).apply {
        text = s
        textSize = 16f
        setTextColor(textColor)
    }

    private fun body(s: String): TextView = TextView(this).apply {
        text = s
        textSize = 13.5f
        setTextColor(muted)
        setPadding(0, dp(6), 0, 0)
    }

    private fun primaryButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#14BAF7"),
                    Color.parseColor("#0467E6"),
                    Color.parseColor("#5105AF")
                )
            ).apply { cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener { onClick() }
        }

    private fun plainButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(accent)
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener { onClick() }
        }

    /** No profile yet: explain and start system provisioning. */
    private fun setupSide(): View {
        val c = card()
        c.addView(title("Your second space, built into Android"))
        c.addView(body(
            "SaifSpace creates a separate profile on this device. Apps inside it " +
                "install and open natively, exactly like the originals — same device, " +
                "same everything, only the account and data are separate. " +
                "No white screens, no running notification."
        ))
        c.addView(primaryButton("Create SaifSpace profile") { startProvisioning() })
        c.addView(body(
            "Android will ask you to confirm a few system steps. " +
                "Your personal apps and data stay untouched."
        ))
        return c
    }

    private fun startProvisioning() {
        val intent = Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                ProfileAdminReceiver.adminComponent(this@MainActivity)
            )
            putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED,
                true
            )
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 41)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "This device could not start profile creation: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /** Inside the profile: confirm it is alive, offer the way back. */
    private fun profileSide(): View {
        val c = card()
        c.addView(title("SaifSpace profile is active"))
        c.addView(body(
            "Apps you install here run natively with their own accounts. " +
                "Open SaifSpace from your personal side to see and launch them."
        ))
        if (Build.VERSION.SDK_INT >= 30) {
            c.addView(primaryButton("Open SaifSpace") {
                try {
                    val cross = getSystemService(CrossProfileApps::class.java)
                    val target = cross?.targetUserProfiles?.firstOrNull()
                    if (cross != null && target != null) {
                        cross.startMainActivity(ComponentName(packageName, MainActivity::class.java.name), target)
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
                }
            })
        }
        return c
    }

    /** Personal side with a profile: list and launch profile apps natively. */
    private fun homeSide(profile: UserHandle): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val launcherApps = getSystemService(LauncherApps::class.java)
        val um = getSystemService(UserManager::class.java)
        val quiet = try {
            um?.isQuietModeEnabled(profile) == true
        } catch (_: Exception) {
            false
        }

        val head = card()
        head.addView(title(if (quiet) "SaifSpace is paused" else "SaifSpace profile"))
        head.addView(body(
            if (quiet) "Profile apps are stopped. Resume to use them again."
            else "Tap an app to open it with its separate account."
        ))
        head.addView(primaryButton("Add app from Play Store") { openPlayStore(profile) })
        head.addView(plainButton(if (quiet) "Resume profile" else "Pause profile") {
            try {
                um?.requestQuietModeEnabled(!quiet, profile)
            } catch (_: Exception) {
            }
            render()
        })
        wrap.addView(head)

        if (launcherApps != null && !quiet) {
            val apps = try {
                launcherApps.getActivityList(null, profile)
                    .filter { it.applicationInfo.packageName != packageName }
                    .sortedBy { it.label.toString().lowercase() }
            } catch (_: Exception) {
                emptyList()
            }
            if (apps.isEmpty()) {
                val empty = card()
                empty.addView(body("No apps in the profile yet. Add one from Play Store above."))
                wrap.addView(empty)
            }
            for (info in apps) {
                val rowCard = card()
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(ImageView(this).apply {
                    try {
                        setImageDrawable(info.getIcon(0))
                    } catch (_: Exception) {
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                })
                row.addView(TextView(this).apply {
                    text = info.label
                    textSize = 15f
                    setTextColor(textColor)
                    setPadding(dp(12), 0, 0, 0)
                })
                rowCard.addView(row)
                rowCard.setOnClickListener {
                    try {
                        launcherApps.startMainActivity(info.componentName, profile, null, null)
                    } catch (e: Exception) {
                        Toast.makeText(
                            this,
                            "Could not open ${info.label}: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                wrap.addView(rowCard)
            }
        }
        return wrap
    }

    private fun openPlayStore(profile: UserHandle) {
        if (Build.VERSION.SDK_INT >= 30) {
            val cross = getSystemService(CrossProfileApps::class.java)
            if (cross != null) {
                if (!cross.canInteractAcrossProfiles()) {
                    if (cross.canRequestInteractAcrossProfiles()) {
                        try {
                            startActivity(cross.createRequestInteractAcrossProfilesIntent())
                            Toast.makeText(
                                this,
                                "Allow SaifSpace to open apps in the profile, then try again.",
                                Toast.LENGTH_LONG
                            ).show()
                            return
                        } catch (_: Exception) {
                        }
                    }
                } else {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q="))
                            .setPackage("com.android.vending")
                        cross.startActivity(intent, profile, this@MainActivity)
                        return
                    } catch (_: Exception) {
                    }
                }
            }
        }
        Toast.makeText(
            this,
            "Open Play Store from the SaifSpace profile in your app drawer.",
            Toast.LENGTH_LONG
        ).show()
    }
}
