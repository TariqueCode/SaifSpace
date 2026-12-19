package bd.info.saif.space

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.Toast
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.Process
import java.security.MessageDigest
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val exec = Executors.newSingleThreadExecutor()
    private lateinit var pal: Palette
    private var unlocked = false
    private var onPermissionScreen = false
    private var currentScreen = "home"
    private var lastPermState = ""
    private var currentSpace = 0
    private var expandedSpace: Int? = null
    private var homeQuery = ""
    private var homeSearching = false
    private var pickerSearching = false
    private var appsCache: List<Engine.InstalledApp>? = null
    private var pickerTabSystem = false
    private var pickerQuery = ""
    private var pickerCustomSpace: Int? = null
    private var pickerMulti = false
    private val pickerSelected = mutableSetOf<String>()
    private fun pickerTarget(): Int = pickerCustomSpace ?: currentSpace

    /** "Space 1" or the user's own note/name for that space. */
    private fun spaceName(space: Int): String =
        Prefs.spaceNote(this, space) ?: "Space ${space + 1}"

    private val iconCache = mutableMapOf<String, android.graphics.drawable.Drawable>()
    private fun appIcon(pkg: String): android.graphics.drawable.Drawable =
        iconCache.getOrPut(pkg) { packageManager.getApplicationIcon(pkg) }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pal = Prefs.palette(this)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        if (Prefs.pinHash(this) != null) showLock() else {
            unlocked = true
            showHome()
        }
        SaifSpaceApp.engineError?.let { err ->
            android.app.AlertDialog.Builder(this, dialogTheme())
                .setTitle("Engine failed to start")
                .setMessage(err + "\n\nDetails saved in Settings > Crash logs.")
                .setPositiveButton("OK", null).show()
        }
        Engine.onReady { runOnUiThread { if (unlocked) showHome() } }
        if (Prefs.keepAlive(this)) KeepAliveService.setEnabled(this, true)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (onPermissionScreen) showPermissionGate()
        else if (currentScreen == "permissions") showPermissions()
    }

    override fun onResume() {
        super.onResume()
        if (onPermissionScreen) {
            val state = permItems().joinToString { if (it.granted()) "1" else "0" }
            if (state != lastPermState) showPermissionGate()
        } else if (currentScreen == "permissions") {
            showPermissions()
        }
    }

    // ---------- generic view helpers (instant state, zero animation) ----------

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun rounded(bg: Int, radius: Int = 18, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(2), stroke)
        }

    private fun gradientBg(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, Brand.GRADIENT
    ).apply { cornerRadius = dp(18).toFloat() }

    private fun column(pad: Int = 16): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        setBackgroundColor(pal.bg)
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun spacer(h: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(h))
    }

    private fun button(label: String, primary: Boolean = false, onClick: () -> Unit): TextView =
        text(label, 15f, if (primary) android.graphics.Color.WHITE else pal.text, true).apply {
            gravity = Gravity.CENTER
            background = if (primary) gradientBg() else rounded(pal.surfaceAlt)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun header(title: String, back: (() -> Unit)? = null): LinearLayout {
        val r = row()
        if (back != null) {
            r.addView(icon(R.drawable.ic_back, "Back") { back() })
        }
        r.addView(text(title, 24f, pal.text, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        return r
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()


    // Compact menu anchored to the tapped ⋮, opening beside it inside the
    // card — never a big centred dialog. Same themed surface everywhere.
    private fun popupMenu(anchor: View, items: List<String>, icons: List<Int>? = null, onPick: (Int) -> Unit) {
        val popup = android.widget.ListPopupWindow(this)
        popup.anchorView = anchor
        popup.width = dp(if (icons != null) 248 else 216)
        popup.horizontalOffset = -(dp(if (icons != null) 248 else 216) - anchor.width)
        popup.isModal = true
        popup.setBackgroundDrawable(
            getDrawable(
                if (pal.dark) R.drawable.dialog_bg_dark else R.drawable.dialog_bg_light
            )
        )
        popup.setAdapter(object : android.widget.ArrayAdapter<String>(
            this, android.R.layout.simple_list_item_1, items
        ) {
            override fun getView(pos: Int, convert: View?, parent: ViewGroup): View {
                val v = super.getView(pos, convert, parent) as TextView
                v.setTextColor(pal.text)
                v.textSize = 13.5f
                v.setPadding(dp(14), dp(9), dp(14), dp(9))
                val iconRes = icons?.getOrNull(pos)
                if (iconRes != null) {
                    val d = getDrawable(iconRes)?.mutate()
                    d?.setTint(pal.accent)
                    d?.setBounds(0, 0, dp(20), dp(20))
                    v.setCompoundDrawables(d, null, null, null)
                    v.compoundDrawablePadding = dp(12)
                }
                return v
            }
        })
        popup.setOnItemClickListener { _, _, pos, _ ->
            popup.dismiss()
            onPick(pos)
        }
        popup.show()
    }


    private fun dialogInput(hintText: String, initial: String = ""): EditText =
        EditText(this).apply {
            hint = hintText
            setText(initial)
            setSelection(text.length)
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = rounded(pal.surfaceAlt, 14)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(20), dp(8), dp(20), dp(4))
            layoutParams = lp
        }

    private fun dialogWrap(view: View): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(view)
        }


    private fun icon(res: Int, desc: String, onClick: (View) -> Unit): ImageView =
        ImageView(this).apply {
            setImageResource(res)
            setColorFilter(pal.accent)
            contentDescription = desc
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { onClick(it) }
        }

    private fun dialogTheme(): Int =
        if (pal.dark) R.style.Theme_SaifSpace_Dialog_Dark else R.style.Theme_SaifSpace_Dialog_Light

    private fun busy(msg: String, after: () -> Unit = { showHome() }, work: () -> String?) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            addView(android.widget.ProgressBar(this@MainActivity).apply {
                indeterminateTintList = android.content.res.ColorStateList.valueOf(pal.accent)
            })
            addView(text(msg, 15f, pal.text).apply { setPadding(dp(16), 0, 0, 0) })
        }
        val dlg = AlertDialog.Builder(this, dialogTheme()).setView(row).setCancelable(false).create()
        dlg.show()
        exec.execute {
            val err = try {
                work()
            } catch (e: Exception) {
                e.message ?: "Failed"
            }
            runOnUiThread {
                dlg.dismiss()
                if (err != null) toast(err)
                after()
            }
        }
    }

    // ---------- lock ----------

    private fun hashPin(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(("saifspace:$pin").toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun showLock() {
        val root = column(24)
        root.gravity = Gravity.CENTER
        root.addView(text("SaifSpace", 30f, pal.text, true).apply { gravity = Gravity.CENTER })
        root.addView(spacer(8))
        root.addView(text("Enter PIN", 16f, pal.textMuted).apply {
            gravity = Gravity.CENTER
        })
        root.addView(spacer(16))
        val input = EditText(this).apply {
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = rounded(pal.surfaceAlt, 14)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            gravity = Gravity.CENTER
            setTextColor(pal.text)
            background = rounded(pal.surface)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        root.addView(input)
        root.addView(spacer(16))
        root.addView(button("Unlock", true) {
            if (hashPin(input.text.toString()) == Prefs.pinHash(this)) {
                unlocked = true
                showHome()
            } else toast("Wrong PIN")
        })
        if (Prefs.biometric(this) && Build.VERSION.SDK_INT >= 28) {
            root.addView(spacer(12))
            root.addView(button("Use fingerprint") {
                val prompt = BiometricPrompt.Builder(this)
                    .setTitle("SaifSpace")
                    .setNegativeButton("Cancel", mainExecutor) { _, _ -> }
                    .build()
                prompt.authenticate(
                    CancellationSignal(), mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult?
                        ) {
                            unlocked = true
                            showHome()
                        }
                    }
                )
            })
        }
        setContentView(root)
    }

    private fun askPin(title: String, onOk: () -> Unit) {
        if (Prefs.pinHash(this) == null) {
            toast("Set a PIN in Settings first")
            return
        }
        val input = EditText(this).apply {
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = rounded(pal.surfaceAlt, 14)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(title)
            .setView(dialogWrap(input))
            .setPositiveButton("OK") { _, _ ->
                if (hashPin(input.text.toString()) == Prefs.pinHash(this)) onOk()
                else toast("Wrong PIN")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    // ---------- permission gate (essential ones block entry) ----------

    private data class PermItem(
        val icon: Int, val title: String, val desc: String,
        val essential: Boolean, val granted: () -> Boolean,
        val request: () -> Unit
    )


    private fun openSafely(intent: Intent) {
        try { startActivity(intent); return } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
        try {
            startActivity(Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")))
            return
        } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: Exception) { toast("Open system Settings for SaifSpace") }
    }

    private fun permItems(): List<PermItem> = listOf(
        PermItem(R.drawable.ic_folder, "Storage access",
            "Creates the SaifSpace folder and lets clones use files",
            true,
            { android.os.Environment.isExternalStorageManager() },
            {
                try {
                    startActivity(Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    startActivity(Intent(
                        Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }),
        PermItem(R.drawable.ic_bell, "Notifications",
            "Clone alerts reach you like the original app",
            true,
            {
                if (Build.VERSION.SDK_INT < 33) true
                else checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            },
            {
                val asked = getSharedPreferences("saifspace", MODE_PRIVATE)
                    .getBoolean("notif_asked", false)
                if (Build.VERSION.SDK_INT >= 33 && !asked) {
                    getSharedPreferences("saifspace", MODE_PRIVATE)
                        .edit().putBoolean("notif_asked", true).apply()
                    requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
                } else {
                    try {
                        startActivity(Intent(
                            Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    } catch (_: Exception) {
                        try {
                            startActivity(Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:$packageName")))
                        } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
                    }
                }
            }),
        PermItem(R.drawable.ic_layers, "Display over other apps",
            "Clones open smoothly above other apps",
            true,
            { Settings.canDrawOverlays(this) },
            {
                try {
                    startActivity(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")))
                } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
            }),
        PermItem(R.drawable.ic_download, "Install unknown apps",
            "Install APK files inside a space",
            false,
            { packageManager.canRequestPackageInstalls() },
            {
                try {
                    startActivity(Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")))
                } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
            }),
        PermItem(R.drawable.ic_battery, "Battery optimisation off",
            "Keeps clone notifications reliable",
            false,
            {
                val pm = getSystemService(android.os.PowerManager::class.java)
                pm.isIgnoringBatteryOptimizations(packageName)
            },
            {
                try {
                    startActivity(Intent(
                        Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
                }
            })
    )

    private fun essentialPermissionsGranted(): Boolean =
        permItems().filter { it.essential }.all { it.granted() }

    private fun showPermissionGate() {
        onPermissionScreen = true
        lastPermState = permItems().joinToString { if (it.granted()) "1" else "0" }
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column(18)
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        })
        root.addView(spacer(10))
        root.addView(text("Permissions", 26f, pal.text, true).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(text(
            "SaifSpace needs these to run clones properly. " +
                "Required ones must be allowed to continue.",
            13f, pal.textMuted).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(spacer(18))
        val items = permItems()
        items.forEachIndexed { i, item ->
            val granted = item.granted()
            val card = row().apply {
                background = rounded(pal.surface, 16, pal.divider)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                alpha = 0f
                translationY = dp(14).toFloat()
            }
            card.addView(ImageView(this).apply {
                setImageResource(item.icon)
                setColorFilter(pal.accent)
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            })
            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            labels.addView(text(
                item.title + if (item.essential) "  ·  Required" else "",
                15f, pal.text, true))
            labels.addView(text(item.desc, 12f, pal.textMuted))
            card.addView(labels)
            if (granted) {
                card.addView(ImageView(this).apply {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(0xFF2ECC71.toInt())
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                    contentDescription = "Granted"
                })
            } else {
                card.addView(text("Allow", 13f, pal.accent, true).apply {
                    setPadding(dp(8), dp(6), dp(2), dp(6))
                })
                card.setOnClickListener { item.request() }
            }
            root.addView(card)
            root.addView(spacer(10))
            card.animate().alpha(1f).translationY(0f)
                .setStartDelay(90L * i).setDuration(320).start()
        }
        val ready = essentialPermissionsGranted()
        root.addView(spacer(8))
        root.addView(button(
            if (ready) "Continue" else "Allow required permissions to continue",
            true
        ) {
            if (essentialPermissionsGranted()) {
                onPermissionScreen = false
                ensureExternalFolders()
                showHome()
            } else {
                toast("Required permissions are still missing")
                showPermissionGate()
            }
        })
        root.addView(spacer(6))
        root.addView(text("Skip for now", 14f, pal.accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener {
                getSharedPreferences("saifspace", MODE_PRIVATE)
                    .edit().putBoolean("perm_skipped", true).apply()
                onPermissionScreen = false
                showHome()
            }
        })
        scroll.addView(root)
        setContentView(scroll)
    }

    // ---------- home ----------

    private fun showHome() {
        currentScreen = "home"
        if (!essentialPermissionsGranted() &&
            !getSharedPreferences("saifspace", MODE_PRIVATE)
                .getBoolean("perm_skipped", false)) {
            showPermissionGate(); return
        }
        onPermissionScreen = false
        pal = Prefs.palette(this)
        val spaces = Store.spaces(this)
        if (currentSpace !in spaces) currentSpace = spaces.first()
        val clones = Store.clones(this).filter {
            (Prefs.showHidden(this) || !it.hidden) &&
                (homeQuery.isBlank() ||
                    it.displayLabel.contains(homeQuery, true) ||
                    spaceName(it.userId).contains(homeQuery, true))
        }
        val frame = FrameLayout(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        val head = row()
        head.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            contentDescription = "SaifSpace logo"
        })
        head.addView(text("  SaifSpace", 24f, pal.text, true).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(icon(R.drawable.ic_search, "Search") { homeSearching = true; showHome() })
        head.addView(icon(
            when (Prefs.themeMode(this)) {
                "dark" -> R.drawable.ic_moon
                "light" -> R.drawable.ic_sun
                else -> R.drawable.ic_device
            }, "Theme") {
            val next = when (Prefs.themeMode(this@MainActivity)) {
                "device" -> "dark"
                "dark" -> "light"
                else -> "device"
            }
            Prefs.setThemeMode(this@MainActivity, next)
            toast("Theme: ${next.replaceFirstChar { it.uppercase() }}")
            showHome()
        })
        head.addView(icon(R.drawable.ic_more, "More options") { homeOverflow(it) })
        if (homeSearching) {
            val sHead = row().apply { gravity = Gravity.CENTER_VERTICAL }
            val field = EditText(this).apply {
                hint = "Search apps or spaces"
                setText(homeQuery)
                setSelection(text.length)
                setTextColor(pal.text)
                setHintTextColor(pal.textMuted)
                background = rounded(pal.surface, 24, pal.divider)
                setPadding(dp(18), dp(10), dp(18), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val q = s?.toString() ?: ""
                        if (q != homeQuery) { homeQuery = q; showHome() }
                    }
                    override fun beforeTextChanged(
                        s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(
                        s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            }
            sHead.addView(field)
            sHead.addView(text("Cancel", 14f, pal.text, true).apply {
                setPadding(dp(14), dp(10), dp(4), dp(10))
                setOnClickListener {
                    homeSearching = false; homeQuery = ""; showHome()
                }
            })
            root.addView(sHead)
            field.requestFocus()
            field.post {
                val imm = getSystemService(
                    android.view.inputmethod.InputMethodManager::class.java)
                imm?.showSoftInput(field, 0)
            }
        } else {
            root.addView(head)
        }
        if (false) {
            val bar = row().apply {
                background = rounded(pal.surface, 14, pal.divider)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            bar.addView(text("Search: $homeQuery", 13f, pal.text, true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            bar.addView(text("Clear", 13f, pal.accent, true).apply {
                setOnClickListener { homeQuery = ""; showHome() }
            })
            root.addView(spacer(8))
            root.addView(bar)
        }
        root.addView(spacer(8))
        if (!android.os.Environment.isExternalStorageManager()) {
            val banner = row().apply {
                background = rounded(pal.surface, 14, pal.divider)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            banner.addView(text(
                "Allow storage access to create the SaifSpace folder",
                13f, pal.text, true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            banner.addView(text("Allow", 13f, pal.accent, true).apply {
                setPadding(dp(10), dp(4), dp(2), dp(4))
                setOnClickListener {
                    try {
                        startActivity(Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName")))
                    } catch (_: Exception) {
                        startActivity(Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
            })
            root.addView(banner)
            root.addView(spacer(10))
        }

        fun spaceCard(space: Int, list: List<CloneRec>): FrameLayout {
            val card = FrameLayout(this).apply {
                background = rounded(pal.surface, 18, pal.divider)
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val expanded = expandedSpace == space
            content.addView(text(
                "${spaceName(space)} · ${list.size} apps",
                15f, pal.text, true
            ).apply {
                setOnClickListener {
                    expandedSpace = if (expanded) null else space
                    currentSpace = space
                    showHome()
                }
            })
            content.addView(spacer(10))
            if (expanded) {
                content.addView(cloneGrid(list, space))
            } else {
                content.addView(cloneStrip(list, space))
            }
            card.addView(content)
            card.addView(icon(R.drawable.ic_more, "Space options") {
                spaceCardMenu(space, it)
            }.apply {
                layoutParams = FrameLayout.LayoutParams(dp(44), dp(44)).apply {
                    gravity = Gravity.TOP or Gravity.END
                    topMargin = -dp(8)
                    marginEnd = -dp(10)
                }
            })
            return card
        }
        when (Prefs.groupBy(this)) {
            "flat" -> {
                if (clones.isEmpty()) {
                    root.addView(spaceCard(currentSpace, emptyList()))
                } else {
                    val card = column(10).apply { background = rounded(pal.surface, 18, pal.divider) }
                    card.addView(text("All clones", 15f, pal.text, true))
                    card.addView(spacer(12))
                    card.addView(cloneGrid(clones.sortedBy { it.displayLabel.lowercase() }))
                    root.addView(card)
                }
            }
            "app" -> {
                if (clones.isEmpty()) {
                    root.addView(spaceCard(currentSpace, emptyList()))
                } else {
                    for ((label, list) in clones.groupBy { it.displayLabel }
                        .toSortedMap(compareBy { it.lowercase() })) {
                        val card = column(10).apply { background = rounded(pal.surface, 18, pal.divider) }
                        card.addView(text(label, 15f, pal.text, true))
                        card.addView(spacer(12))
                        card.addView(cloneGrid(list.sortedBy { it.userId }))
                        root.addView(card)
                        root.addView(spacer(12))
                    }
                }
            }
            else -> {
                for (space in spaces) {
                    root.addView(spaceCard(space, clones.filter { it.userId == space }))
                    root.addView(spacer(12))
                }
            }
        }
        root.addView(spacer(90))
        scroll.addView(root)
        frame.addView(scroll)

        val fab = ImageView(this).apply {
            setImageResource(R.drawable.ic_plus)
            setColorFilter(android.graphics.Color.WHITE)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, Brand.GRADIENT
            ).apply { shape = GradientDrawable.OVAL }
            layoutParams = FrameLayout.LayoutParams(dp(58), dp(58)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(0, 0, dp(20), dp(24))
            }
            contentDescription = "New space"
            setOnClickListener { createSpace() }
        }
        frame.addView(fab)
        setContentView(frame)
    }


    private fun firstEmptySpace(): Int? {
        val clones = Store.clones(this)
        return Store.spaces(this).firstOrNull { s ->
            clones.none { it.userId == s }
        }
    }

    private fun createSpace() {
        val empty = firstEmptySpace()
        if (empty != null) {
            expandedSpace = empty
            toast("${spaceName(empty)} is empty — fill it first")
            showHome()
            return
        }
        val spaces = Store.spaces(this)
        val next = (spaces.maxOrNull() ?: -1) + 1
        busy("Creating space…") {
            Engine.waitReady(8000)
            Engine.createSpace(next)
            val s = Store.spaces(this@MainActivity)
            s.add(next)
            Store.saveSpaces(this@MainActivity, s)
            currentSpace = next
            expandedSpace = next
            null
        }
    }

    // Compact horizontal strip inside a space card; swipe sideways when
    // there are many apps. Tap the card header for the full grid.
    private fun cloneStrip(list: List<CloneRec>, space: Int): HorizontalScrollView {
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (rec in list) strip.addView(cloneCell(rec, dp(84)))
        val add = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(84),
                ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        add.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plus)
            setColorFilter(android.graphics.Color.WHITE)
            setPadding(dp(15), dp(15), dp(15), dp(15))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, Brand.GRADIENT
            ).apply { shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        })
        add.addView(text("Add", 12f, pal.text).apply { gravity = Gravity.CENTER })
        add.setOnClickListener {
            currentSpace = space
            pickerCustomSpace = space
            showPicker()
        }
        strip.addView(add)
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip)
        }
    }


    private fun launchClone(rec: CloneRec) {
        exec.execute {
            Engine.waitReady(10000)
            var ok = Engine.launch(rec.pkg, rec.userId)
            if (!ok) {
                Thread.sleep(600)
                Engine.stop(rec.pkg, rec.userId)
                Thread.sleep(400)
                ok = Engine.launch(rec.pkg, rec.userId)
            }
            if (!ok) runOnUiThread {
                AlertDialog.Builder(this, dialogTheme())
                    .setTitle("Could not open ${rec.displayLabel}")
                    .setMessage(
                        "The clone did not start. Repair reinstalls it " +
                            "inside ${spaceName(rec.userId)} and usually " +
                            "fixes this. Your account data stays.")
                    .setPositiveButton("Repair app") { _, _ -> updateClone(rec) }
                    .setNegativeButton("Close", null)
                    .show()
            }
        }
    }

    private fun cloneCell(rec: CloneRec, width: Int): LinearLayout {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(width,
                ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val iconWrap = FrameLayout(this).apply {
            background = rounded(pal.surfaceAlt, 18,
                Brand.SPACE_RINGS[rec.userId % Brand.SPACE_RINGS.size])
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        }
        iconWrap.addView(ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER)
            try { setImageDrawable(appIcon(rec.pkg)) }
            catch (_: Exception) {
                setImageResource(android.R.drawable.sym_def_app_icon)
            }
        })
        cell.addView(iconWrap)
        cell.addView(text(rec.displayLabel, 12f, pal.text).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        cell.setOnClickListener { launchClone(rec) }
        cell.setOnLongClickListener { cloneOptions(rec, cell); true }
        return cell
    }

    private fun cloneGrid(list: List<CloneRec>, addSpace: Int? = null): GridLayout {
        val cols = Prefs.gridColumns(this)
        val grid = GridLayout(this).apply { columnCount = cols }
        val cellW = (resources.displayMetrics.widthPixels - dp(64)) / cols
        for (rec in list) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                layoutParams = GridLayout.LayoutParams().apply { width = cellW }
            }
            val iconWrap = FrameLayout(this).apply {
                background = rounded(pal.surfaceAlt, 20, Brand.SPACE_RINGS[rec.userId % Brand.SPACE_RINGS.size])
                layoutParams = LinearLayout.LayoutParams(dp(62), dp(62))
            }
            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER)
                try {
                    setImageDrawable(appIcon(rec.pkg))
                } catch (_: Exception) {
                    setImageResource(android.R.drawable.sym_def_app_icon)
                }
            }
            iconWrap.addView(iv)
            cell.addView(iconWrap)
            cell.addView(text(rec.displayLabel, 12f, pal.text).apply {
                gravity = Gravity.CENTER
                maxLines = 2
            })
            cell.setOnClickListener { launchClone(rec) }
            cell.setOnLongClickListener {
                cloneOptions(rec, cell)
                true
            }
            grid.addView(cell)
        }
        if (addSpace != null) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                layoutParams = GridLayout.LayoutParams().apply { width = cellW }
            }
            cell.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_plus)
                setColorFilter(android.graphics.Color.WHITE)
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, Brand.GRADIENT
                ).apply { shape = GradientDrawable.OVAL }
                layoutParams = LinearLayout.LayoutParams(dp(62), dp(62))
            })
            cell.addView(text("Add", 12f, pal.text).apply { gravity = Gravity.CENTER })
            cell.setOnClickListener {
                currentSpace = addSpace
                pickerCustomSpace = addSpace
                showPicker()
            }
            grid.addView(cell)
        }
        return grid
    }


    private fun cloneNextSpace(rec: CloneRec) {
        busy("Cloning ${rec.displayLabel} to next space…") {
            Engine.waitReady(10000)
            val target = resolveTarget(rec.pkg, rec.userId)
            val (ok, msg) = Engine.cloneInstalled(this, rec.pkg, target)
            if (!ok) return@busy msg ?: "Clone failed"
            val all = Store.clones(this)
            all.removeAll { it.pkg == rec.pkg && it.userId == target }
            all.add(rec.copy(userId = target, hidden = false))
            Store.save(this, all)
            ensureGms(target, rec.pkg)
            null
        }
    }

    private fun cloneOptions(rec: CloneRec, anchor: View) {
        val items = listOf(
            "Rename clone",
            "Clone info",
            "Browse app data (developer)",
            "Export data to SaifSpace folder",
            "Create home-screen shortcut",
            if (rec.hidden) "Unhide from secret zone" else "Hide in secret zone",
            "Notifications: ${if (rec.notifications) "On" else "Off"}",
            "Repair app (reinstall clone)",
            "Clone next space",
            "Clear cache",
            "Clear data",
            "Force stop",
            "Delete clone"
        )
        popupMenu(anchor, items) { which ->
            when (which) {
                0 -> renameClone(rec)
                1 -> cloneInfo(rec)
                2 -> showDataBrowser(rec, Engine.cloneDataDir(rec.pkg, rec.userId))
                3 -> exportCloneData(rec)
                4 -> createShortcut(rec)
                5 -> {
                    updateRec(rec) { it.copy(hidden = !rec.hidden) }
                    showHome()
                }
                6 -> {
                    updateRec(rec) { it.copy(notifications = !rec.notifications) }
                    toast("Notification preference saved")
                    showHome()
                }
                7 -> updateClone(rec)
                8 -> cloneNextSpace(rec)
                9 -> clearCloneCache(rec) { showHome() }
                10 -> confirmClearData(rec) { showHome() }
                11 -> {
                    exec.execute { Engine.stop(rec.pkg, rec.userId) }
                    toast("${rec.displayLabel} stopped")
                }
                12 -> confirmDeleteClone(rec) { showHome() }
            }
        }
    }


    // Visible SaifSpace folder on internal storage, browsable from any
    // file manager home page: /sdcard/SaifSpace/data/user/<space>/<pkg>
    private fun externalSpaceDir(rec: CloneRec): java.io.File =
        java.io.File(
            android.os.Environment.getExternalStorageDirectory(),
            "SaifSpace/data/${spaceName(rec.userId)}/${rec.pkg}"
        )

    private fun ensureExternalFolders() {
        if (!android.os.Environment.isExternalStorageManager()) return
        try {
            val base = java.io.File(
                android.os.Environment.getExternalStorageDirectory(), "SaifSpace")
            base.mkdirs()
            val readme = java.io.File(base, "README.txt")
            if (!readme.exists()) readme.writeText(
                "SaifSpace\n\nClone data exports live in data/user/<space>/<package>.\n" +
                "Live clone data stays inside the app for security and speed;\n" +
                "use Export data to SaifSpace folder on any clone to copy it here.\n")
            for (rec in Store.clones(this)) externalSpaceDir(rec).mkdirs()
        } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun exportCloneData(rec: CloneRec) {
        if (!android.os.Environment.isExternalStorageManager()) {
            toast("Allow all-files access first (Settings), then export again")
            showSettings()
            return
        }
        busy("Exporting ${rec.displayLabel} data…") {
            val src = Engine.cloneDataDir(rec.pkg, rec.userId)
            val dst = externalSpaceDir(rec)
            dst.mkdirs()
            src.walkTopDown().forEach { f ->
                val rel = f.absolutePath.removePrefix(src.absolutePath)
                val out = java.io.File(dst, rel)
                if (f.isDirectory) out.mkdirs()
                else try { f.copyTo(out, overwrite = true) } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
            }
            runOnUiThread {
                toast("Exported to SaifSpace/data/${spaceName(rec.userId)}/${rec.pkg}")
            }
            null
        }
    }

    // Developer view inside a clone: its root is
    // SaifSpace/blackbox/data/user/<space>/<package> on the device.
    private fun showDataBrowser(rec: CloneRec, dir: java.io.File) {
        pal = Prefs.palette(this)
        val root = column(12)
        val base = Engine.cloneDataDir(rec.pkg, rec.userId)
        val rel = dir.absolutePath.removePrefix(base.absolutePath)
        root.addView(header("${rec.displayLabel} data") {
            if (dir == base) showHome() else showDataBrowser(rec, dir.parentFile ?: base)
        })
        root.addView(text(
            "/data/user/${rec.userId}/${rec.pkg}$rel",
            12f, pal.accent, true
        ).apply { setPadding(0, dp(4), 0, dp(2)) })
        root.addView(text(dir.absolutePath, 11f, pal.textMuted))
        root.addView(spacer(8))
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)
        setContentView(root)
        exec.execute {
            val entries = (dir.listFiles()?.toList() ?: emptyList())
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            runOnUiThread {
                if (entries.isEmpty()) {
                    list.addView(text("Empty folder", 14f, pal.textMuted))
                }
                for (f in entries) {
                    val r = row().apply {
                        setPadding(dp(10), dp(9), dp(10), dp(9))
                        background = rounded(pal.surface, 14, pal.divider)
                        val lp = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT)
                        lp.bottomMargin = dp(6)
                        layoutParams = lp
                    }
                    r.addView(text(if (f.isDirectory) "▦" else "▤", 18f, pal.accent, true))
                    val labels = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), 0, 0, 0)
                        layoutParams = LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    labels.addView(text(f.name, 14f, pal.text, true))
                    labels.addView(text(
                        if (f.isDirectory) "${f.listFiles()?.size ?: 0} items"
                        else "${f.length()} bytes",
                        11f, pal.textMuted))
                    r.addView(labels)
                    r.setOnClickListener {
                        if (f.isDirectory) showDataBrowser(rec, f)
                        else previewDataFile(rec, f)
                    }
                    r.setOnLongClickListener {
                        val cm = getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("path", f.absolutePath))
                        toast("Path copied")
                        true
                    }
                    list.addView(r)
                }
            }
        }
    }

    private fun previewDataFile(rec: CloneRec, f: java.io.File) {
        val body = try {
            if (f.length() > 200_000) "File is ${f.length()} bytes — too large to preview."
            else f.readText().take(8000)
        } catch (e: Exception) {
            "Binary or unreadable file (${f.length()} bytes)."
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(f.name)
            .setMessage(body)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun updateRec(rec: CloneRec, change: (CloneRec) -> CloneRec) {
        val all = Store.clones(this)
        val i = all.indexOfFirst { it.pkg == rec.pkg && it.userId == rec.userId }
        if (i >= 0) {
            all[i] = change(all[i])
            Store.save(this, all)
        }
    }

    private fun renameClone(rec: CloneRec, after: () -> Unit = { showHome() }) {
        val input = EditText(this).apply {
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = rounded(pal.surfaceAlt, 14)
            setText(rec.customLabel ?: rec.label)
            setSelection(text.length)
            hint = rec.label
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Rename clone")
            .setMessage("Shown in the grid, manage list and shortcut. Empty restores \"${rec.label}\".")
            .setView(dialogWrap(input))
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                updateRec(rec) {
                    it.copy(customLabel = if (name.isEmpty() || name == rec.label) null else name)
                }
                after()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun cloneInfo(rec: CloneRec) {
        busy("Loading clone info…", {}) {
            val dir = Engine.cloneDataDir(rec.pkg, rec.userId)
            val total = Engine.dirSize(dir)
            val cache = Engine.dirSize(java.io.File(dir, "cache"))
            val created = if (rec.createdAt > 0) {
                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                    .format(java.util.Date(rec.createdAt))
            } else "—"
            val systemVersion = try {
                packageManager.getPackageInfo(rec.pkg, 0).versionName ?: "—"
            } catch (_: Exception) {
                null
            }
            val match = when (rec.matchesSystem) {
                true -> "matches the system copy"
                false -> "DIFFERS from the system copy"
                null -> "no system copy to compare"
            }
            val msg = buildString {
                append("${rec.displayLabel}\n")
                if (rec.customLabel != null) {
                    append("Original name: ${rec.label}\n")
                }
                append("${rec.pkg}\n")
                append("Space ${rec.userId + 1}\n")
                append("Source: ${if (rec.source == "file") "installed from file" else "cloned from installed app"}\n")
                if (systemVersion != null) {
                    append("Installed app version: $systemVersion\n")
                }
                append("Storage ${fmtSize(total)} · Cache ${fmtSize(cache)}\n")
                append("Created: $created\n\n")
                append("Signature SHA-256 ($match):\n")
                append(rec.signature ?: "—")
            }
            runOnUiThread {
                AlertDialog.Builder(this, dialogTheme())
                    .setTitle("Clone info")
                    .setMessage(msg)
                    .setPositiveButton("Close", null)
                    .show()
            }
            null
        }
    }

    private fun clearCloneCache(rec: CloneRec, after: () -> Unit) {
        exec.execute {
            Engine.clearCache(rec.pkg, rec.userId)
            runOnUiThread {
                toast("Cache cleared for ${rec.displayLabel}")
                after()
            }
        }
    }

    private fun confirmClearData(rec: CloneRec, after: () -> Unit) {
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Clear clone data?")
            .setMessage("${rec.displayLabel} in Space ${rec.userId + 1} will be signed out and reset like a fresh install. The original app is not touched.")
            .setPositiveButton("Clear data") { _, _ ->
                busy("Clearing…", after) {
                    Engine.waitReady(8000)
                    Engine.clearData(rec.pkg, rec.userId)
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteClone(rec: CloneRec, after: () -> Unit) {
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Delete clone?")
            .setMessage("The clone and its account data in Space ${rec.userId + 1} will be destroyed. The original app is not touched.")
            .setPositiveButton("Delete") { _, _ ->
                busy("Deleting…", after) {
                    Engine.waitReady(8000)
                    Engine.deleteClone(rec.pkg, rec.userId)
                    val all = Store.clones(this)
                    all.removeAll { it.pkg == rec.pkg && it.userId == rec.userId }
                    Store.save(this, all)
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateClone(rec: CloneRec) {
        // Re-install the currently installed build into the same space.
        // The engine keeps the clone data directory, so the account
        // should survive; if the engine refuses, say so honestly.
        try {
            packageManager.getApplicationInfo(rec.pkg, 0)
        } catch (_: Exception) {
            toast("The original app is not installed, so there is nothing to update from. Install a newer package from file instead.")
            return
        }
        busy("Updating ${rec.displayLabel}…") {
            Engine.waitReady(10000)
            val (ok, msg) = Engine.cloneInstalled(this, rec.pkg, rec.userId)
            if (!ok) {
                return@busy msg ?: "Update failed. The clone was left as it was."
            }
            updateRec(rec) {
                it.copy(
                    source = "installed",
                    signature = BundleImporter.systemFingerprint(this, rec.pkg),
                    matchesSystem = true
                )
            }
            runOnUiThread {
                toast("${rec.displayLabel} updated from the installed app")
            }
            null
        }
    }

    private fun createShortcut(rec: CloneRec) {
        try {
            val sm = getSystemService(ShortcutManager::class.java)
            if (sm == null || !sm.isRequestPinShortcutSupported) {
                toast("Launcher does not support shortcuts")
                return
            }
            val intent = Intent(this, ShortcutActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("pkg", rec.pkg)
                putExtra("user", rec.userId)
            }
            val drawable = try {
                appIcon(rec.pkg)
            } catch (_: Exception) {
                null
            }
            val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable?.setBounds(0, 0, 192, 192)
            drawable?.draw(canvas)
            val info = ShortcutInfo.Builder(this, "clone_${rec.userId}_${rec.pkg}")
                .setShortLabel("${rec.displayLabel} · ${rec.userId + 1}")
                .setLongLabel("${rec.displayLabel} · ${"Space"} ${rec.userId + 1}")
                .setIcon(Icon.createWithBitmap(bmp))
                .setIntent(intent)
                .build()
            sm.requestPinShortcut(info, null)
        } catch (e: Exception) {
            toast(e.message ?: "Shortcut failed")
        }
    }

    private fun spaceCardMenu(space: Int, anchor: View) {
        val count = Store.clones(this).count { it.userId == space }
        val items = mutableListOf(
            "Install app in ${spaceName(space)}",
            "Rename space",
            "Reset space (clear all data)",
            "Uninstall all apps in this space"
        )
        if (Store.spaces(this).size > 1) {
            items.add("Delete this space")
        }
        popupMenu(anchor, items) { which ->
            when (which) {
                0 -> {
                    currentSpace = space
                    pickerCustomSpace = space
                    showPicker()
                }
                1 -> editSpaceNote(space)
                2 -> confirmResetSpace(space)
                3 -> confirmUninstallAllInSpace(space)
                4 -> confirmDeleteSpace(space)
            }
        }
    }

    private fun editSpaceNote(space: Int) {
        val input = EditText(this).apply {
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = rounded(pal.surfaceAlt, 14)
            setText(Prefs.spaceNote(this@MainActivity, space) ?: "")
            setSelection(text.length)
            hint = "e.g. Work, Personal, Shop"
            maxLines = 1
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Rename space")
            .setMessage("Shown on the space card and install screen. Empty restores \"Space ${space + 1}\".")
            .setView(dialogWrap(input))
            .setPositiveButton("Save") { _, _ ->
                Prefs.setSpaceNote(this, space, input.text.toString())
                showHome()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    private fun confirmResetSpace(space: Int) {
        val inSpace = Store.clones(this).filter { it.userId == space }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Reset ${spaceName(space)}?")
            .setMessage(
                "All account data of ${inSpace.size} clone(s) in " +
                    "${spaceName(space)} will be cleared for a fresh start. " +
                    "The apps stay installed in the space.")
            .setPositiveButton("Reset") { _, _ ->
                busy("Resetting ${spaceName(space)}…") {
                    Engine.waitReady(8000)
                    for (rec in inSpace) {
                        try { Engine.clearData(rec.pkg, rec.userId) }
                        catch (_: Exception) {}
                    }
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmUninstallAllInSpace(space: Int) {
        val inSpace = Store.clones(this).filter { it.userId == space }
        if (inSpace.isEmpty()) {
            toast("${spaceName(space)} has no apps to uninstall")
            return
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Uninstall all apps in ${spaceName(space)}?")
            .setMessage("${inSpace.size} clone(s) and their account data in ${spaceName(space)} will be destroyed. " +
                    "The space itself and every other space stay, and the original apps are not touched.")
            .setPositiveButton("Uninstall all") { _, _ ->
                busy("Uninstalling…") {
                    Engine.waitReady(8000)
                    for (rec in inSpace) {
                        try {
                            Engine.deleteClone(rec.pkg, rec.userId)
                        } catch (_: Exception) {
                        }
                    }
                    val all = Store.clones(this)
                    all.removeAll { it.userId == space }
                    Store.save(this, all)
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteSpace(space: Int) {
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Delete ${spaceName(space)}?")
            .setMessage("The space and all clones in it will be destroyed.")
            .setPositiveButton("Delete") { _, _ ->
                busy("Deleting space…") {
                    Engine.waitReady(8000)
                    Engine.deleteSpace(space)
                    val s = Store.spaces(this)
                    s.remove(space)
                    Store.saveSpaces(this, s)
                    val all = Store.clones(this)
                    all.removeAll { it.userId == space }
                    Store.save(this, all)
                    Prefs.setSpaceNote(this, space, null)
                    currentSpace = s.firstOrNull() ?: 0
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- picker ----------

    private fun showPicker() {
        pal = Prefs.palette(this)
        val root = column(14)
        val head = row().apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(icon(R.drawable.ic_back, "Back") { showHome() })
        head.addView(text("Install App", 20f, pal.text, true).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(text(
            if (pickerCustomSpace == null) "${spaceName(currentSpace)} · Auto"
            else spaceName(pickerTarget()),
            12f, pal.accent, true
        ).apply {
            background = rounded(pal.surfaceAlt, 20)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { choosePickerSpace() }
        })
        head.addView(icon(R.drawable.ic_search, "Search") {
            pickerSearching = true; showPicker()
        })
        head.addView(icon(R.drawable.ic_folder, "Install from file") {
            pickFile()
        })
        head.addView(icon(R.drawable.ic_more, "More options") {
            pickerOverflow(it)
        })
        root.addView(head)
        if (pickerSearching) {
            root.addView(spacer(10))
            val sRow = row().apply { gravity = Gravity.CENTER_VERTICAL }
            val field = EditText(this).apply {
                hint = "Search"
                setText(pickerQuery)
                setSelection(text.length)
                setTextColor(pal.text)
                setHintTextColor(pal.textMuted)
                background = rounded(pal.surface, 24, pal.divider)
                setPadding(dp(18), dp(10), dp(18), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val q = s?.toString() ?: ""
                        if (q != pickerQuery) { pickerQuery = q; showPicker() }
                    }
                    override fun beforeTextChanged(
                        s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(
                        s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            }
            sRow.addView(field)
            sRow.addView(text("Cancel", 14f, pal.text, true).apply {
                setPadding(dp(14), dp(10), dp(4), dp(10))
                setOnClickListener {
                    pickerSearching = false; pickerQuery = ""; showPicker()
                }
            })
            root.addView(sRow)
            field.requestFocus()
        }
        if (pickerMulti) {
            root.addView(spacer(8))
            root.addView(button(
                "Clone selected (${pickerSelected.size})", true
            ) { cloneSelected() })
        }
        root.addView(spacer(10))
        val tabs = row()
        for ((label, system) in listOf("User" to false, "System" to true)) {
            val selected = pickerTabSystem == system
            tabs.addView(text(label, 13f,
                if (selected) android.graphics.Color.WHITE else pal.text, true).apply {
                background = if (selected) gradientBg() else rounded(pal.surfaceAlt, 20)
                setPadding(dp(14), dp(6), dp(14), dp(6))
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = dp(8)
                layoutParams = lp
                setOnClickListener {
                    pickerTabSystem = system
                    /* keep pickerQuery */
                    showPicker()
                }
            })
        }
        root.addView(tabs)
        root.addView(spacer(6))

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)
        setContentView(root)

        val loading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(48), 0, dp(48))
        }
        loading.addView(android.widget.ProgressBar(this).apply {
            indeterminateTintList =
                android.content.res.ColorStateList.valueOf(pal.accent)
        })
        if (appsCache == null) list.addView(loading)
        exec.execute {
            val fresh = Engine.installedApps(this)
            val changed = appsCache?.map { it.pkg } != fresh.map { it.pkg }
            appsCache = fresh
            val apps = fresh
                .filter { it.system == pickerTabSystem }
                .filter {
                    pickerQuery.isBlank() ||
                        it.label.contains(pickerQuery, true) ||
                        it.pkg.contains(pickerQuery, true)
                }
            runOnUiThread {
                list.removeView(loading)
                val hotPkgs = listOf(
                    "com.android.chrome", "com.facebook.katana", "com.google.android.gm",
                    "com.instagram.android", "com.facebook.orca", "org.telegram.messenger",
                    "com.whatsapp", "com.whatsapp.w4b", "com.google.android.youtube"
                )
                val hot = apps.filter { it.pkg in hotPkgs }
                if (hot.isNotEmpty() && pickerQuery.isBlank()) {
                    list.addView(text("HOT", 13f, pal.accent, true))
                    list.addView(appGrid(hot))
                    list.addView(spacer(8))
                }
                for ((letter, group) in apps.groupBy {
                    it.label.firstOrNull()?.uppercase() ?: "#"
                }.toSortedMap()) {
                    list.addView(text(letter, 13f, pal.accent, true).apply {
                        setPadding(0, dp(10), 0, dp(4))
                    })
                    list.addView(appGrid(group))
                }
                if (apps.isEmpty()) {
                    list.addView(text("No apps found",
                        14f, pal.textMuted))
                }
            }
        }
    }

    private fun appGrid(apps: List<Engine.InstalledApp>): GridLayout {
        val grid = GridLayout(this).apply { columnCount = 4 }
        val cellW = (resources.displayMetrics.widthPixels - dp(32)) / 4
        for (app in apps) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                layoutParams = GridLayout.LayoutParams().apply { width = cellW }
            }
            cell.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
                setImageDrawable(packageManager.getApplicationIcon(app.info))
            })
            cell.addView(text(app.label, 12f, pal.text).apply {
                gravity = Gravity.CENTER
                maxLines = 2
            })
            if (pickerMulti && app.pkg in pickerSelected) {
                cell.background = rounded(pal.surfaceAlt, 14, pal.accent)
            }
            cell.setOnClickListener { pickerTap(app) }
            grid.addView(cell)
        }
        return grid
    }

    private fun appRow(app: Engine.InstalledApp): LinearLayout {
        val r = row().apply {
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = rounded(pal.surface, 14, pal.divider)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(6)
            layoutParams = lp
        }
        r.addView(ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setImageDrawable(packageManager.getApplicationIcon(app.info))
        })
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        labels.addView(text(app.label, 15f, pal.text, true))
        labels.addView(text(app.pkg, 12f, pal.textMuted))
        r.addView(labels)
        r.addView(text(
            if (pickerMulti && app.pkg in pickerSelected) "✓" else "+",
            22f, pal.accent, true))
        r.setOnClickListener { pickerTap(app) }
        return r
    }

    private fun pickerTap(app: Engine.InstalledApp) {
        if (pickerMulti) {
            if (app.pkg in pickerSelected) pickerSelected.remove(app.pkg)
            else pickerSelected.add(app.pkg)
            showPicker()
        } else cloneApp(app)
    }

    private fun choosePickerSpace() {
        val spaces = Store.spaces(this)
        val options = listOf(
            "Auto (current space)" to -1
        ) + spaces.map {
            spaceName(it) to it
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Install into space")
            .setSingleChoiceItems(
                options.map { it.first }.toTypedArray(),
                options.indexOfFirst { it.second == (pickerCustomSpace ?: -1) }
            ) { dlg, i ->
                pickerCustomSpace = if (options[i].second < 0) null else options[i].second
                dlg.dismiss()
                showPicker()
            }
            .show()
    }

    private fun pickerOverflow(anchor: View) {
        val items = listOf(
            if (pickerMulti) "Select: on" else "Select multiple",
            "Space",
            "Import from file"
        )
        popupMenu(anchor, items) { which ->
            when (which) {
                0 -> {
                    pickerMulti = !pickerMulti
                    if (!pickerMulti) pickerSelected.clear()
                    showPicker()
                }
                1 -> choosePickerSpace()
                2 -> pickFile()
            }
        }
    }


    private fun showHomeSearch() {
        val input = EditText(this).apply {
            setTextColor(pal.text)
            setHintTextColor(pal.textMuted)
            textSize = 16f
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = rounded(pal.surfaceAlt, 14)
            hint = "Search apps or spaces"
            setText(homeQuery)
            setSelection(text.length)
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Search")
            .setView(dialogWrap(input))
            .setPositiveButton("Search") { _, _ ->
                homeQuery = input.text.toString().trim()
                showHome()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // Same app again in the same space goes to a fresh space automatically.
    private fun resolveTarget(pkg: String, target: Int): Int {
        val exists = Store.clones(this).any { it.pkg == pkg && it.userId == target }
        if (!exists) return target
        firstEmptySpace()?.let { empty ->
            runOnUiThread {
                toast("Already in ${spaceName(target)} — using ${spaceName(empty)}")
            }
            return empty
        }
        val spaces = Store.spaces(this)
        val next = (spaces.maxOrNull() ?: -1) + 1
        Engine.createSpace(next)
        spaces.add(next)
        Store.saveSpaces(this, spaces)
        runOnUiThread {
            toast("Already in ${spaceName(target)} — created ${spaceName(next)}")
        }
        return next
    }

    private fun cloneSelected() {
        if (pickerSelected.isEmpty()) {
            toast("Nothing selected")
            return
        }
        val pkgs = pickerSelected.toList()
        val target = pickerTarget()
        busy("Cloning ${pkgs.size} app(s)…") {
            Engine.waitReady(10000)
            val apps = Engine.installedApps(this).filter { it.pkg in pkgs }
            var failed = 0
            for (app in apps) {
                val (ok, _) = Engine.cloneInstalled(this, app.pkg, target)
                if (ok) {
                    val all = Store.clones(this)
                    all.removeAll { it.pkg == app.pkg && it.userId == target }
                    all.add(CloneRec(
                        pkg = app.pkg, label = app.label, userId = target,
                        source = "installed",
                        signature = BundleImporter.systemFingerprint(this, app.pkg),
                        matchesSystem = true
                    ))
                    Store.save(this, all)
                } else failed++
            }
            pkgs.forEach { ensureGms(target, it) }
            pickerSelected.clear()
            pickerMulti = false
            if (failed > 0) "$failed clone(s) failed"
            else null
        }
    }


    // Detect a real Google-services dependency from the app's own
    // manifest metadata/components. Nothing is installed on a guess.
    private fun needsGms(pkg: String): Boolean {
        // Saif: no related/companion apps ever — only the chosen app.
        if (true) return false
        // These run best without Google companions inside the space;
        // companions were breaking their launch on device.
        if (pkg in setOf(
                "org.telegram.messenger", "com.whatsapp", "com.whatsapp.w4b",
                "com.facebook.katana", "com.facebook.orca",
                "com.instagram.android")) return false
        return try {
            val flags = android.content.pm.PackageManager.GET_META_DATA or
                android.content.pm.PackageManager.GET_SERVICES or
                android.content.pm.PackageManager.GET_RECEIVERS or
                android.content.pm.PackageManager.GET_PROVIDERS
            val info = packageManager.getPackageInfo(pkg, flags)
            val meta = info.applicationInfo?.metaData
            if (meta != null && (meta.containsKey("com.google.android.gms.version") ||
                    meta.keySet().any { it.contains("firebase") || it.contains("gms") })
            ) return true
            val names = mutableListOf<String>()
            info.services?.forEach { names.add(it.name) }
            info.receivers?.forEach { names.add(it.name) }
            info.providers?.forEach { names.add(it.name + " " + (it.authority ?: "")) }
            names.any {
                it.contains("com.google.android.gms") ||
                    it.contains("com.google.firebase") ||
                    it.contains("firebase")
            }
        } catch (_: Exception) { false }
    }

    // Google services companions are installed into the space only for
    // apps detected to need them, and shown in the space card.
    private fun ensureGms(target: Int, forPkg: String? = null) {
        if (!Prefs.autoGms(this)) return
        if (forPkg != null && !needsGms(forPkg)) return
        try {
            if (!Engine.gmsInstalled(target)) Engine.installGms(target)
        } catch (_: Exception) { return }
        val gmsPkgs = listOf(
            "com.android.vending" to "Google Play",
            "com.google.android.gms" to "Google Play services",
            "com.google.android.gsf" to "Google Services Framework"
        )
        val all = Store.clones(this)
        var changed = false
        for ((pkg, fallback) in gmsPkgs) {
            if (all.any { it.pkg == pkg && it.userId == target }) continue
            val label = try {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) { fallback }
            all.add(CloneRec(pkg = pkg, label = label, userId = target,
                source = "gms", signature = null, matchesSystem = true))
            changed = true
        }
        if (changed) Store.save(this, all)
    }

    private fun cloneApp(app: Engine.InstalledApp) {
        busy("Cloning ${app.label}…") {
            Engine.waitReady(10000)
            val target = resolveTarget(app.pkg, pickerTarget())
            val (ok, msg) = Engine.cloneInstalled(this, app.pkg, target)
            if (!ok) return@busy msg ?: "Clone failed"
            val all = Store.clones(this)
            all.removeAll { it.pkg == app.pkg && it.userId == target }
            all.add(
                CloneRec(
                    pkg = app.pkg, label = app.label, userId = target,
                    source = "installed",
                    signature = BundleImporter.systemFingerprint(this, app.pkg),
                    matchesSystem = true
                )
            )
            Store.save(this, all)
            ensureGms(target, app.pkg)
            null
        }
    }

    // ---------- install from file ----------

    private fun pickFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/vnd.android.package-archive",
                "application/zip", "application/octet-stream", "*/*"
            ))
        }
        startActivityForResult(intent, 42)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if ((requestCode == 43 || requestCode == 44) && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                if (requestCode == 43) {
                    val backup = org.json.JSONObject()
                        .put("app", "SaifSpace")
                        .put("version", 1)
                        .put("spaces", org.json.JSONArray(Prefs.spaces(this)))
                        .put("clones", org.json.JSONArray(Prefs.registry(this)))
                        .put("theme", Prefs.themeMode(this))
                        .put("grid", Prefs.gridColumns(this))
                        .put("spaceNotes", org.json.JSONObject().apply {
                            for (s in Store.spaces(this@MainActivity)) {
                                Prefs.spaceNote(this@MainActivity, s)
                                    ?.let { put(s.toString(), it) }
                            }
                        })
                    contentResolver.openOutputStream(uri)?.use {
                        it.write(backup.toString(2).toByteArray())
                    }
                    toast("Backup saved")
                } else {
                    val text = contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.readText() ?: throw Exception("empty")
                    val backup = org.json.JSONObject(text)
                    if (backup.optString("app") != "SaifSpace") {
                        throw Exception("not a SaifSpace backup")
                    }
                    Prefs.setSpaces(this, backup.getJSONArray("spaces").toString())
                    Prefs.setRegistry(this, backup.getJSONArray("clones").toString())
                    Prefs.setThemeMode(this, backup.optString("theme", "device"))
                    // Old backups may carry a "language" key; English-only now, ignored.
                    Prefs.setGridColumns(this, backup.optInt("grid", 4))
                    backup.optJSONObject("spaceNotes")?.let { notes ->
                        for (key in notes.keys()) {
                            key.toIntOrNull()?.let {
                                Prefs.setSpaceNote(this, it, notes.optString(key))
                            }
                        }
                    }
                    toast("Configuration restored")
                    showHome()
                }
            } catch (e: Exception) {
                toast("Backup failed: " + (e.message ?: ""))
            }
            return
        }
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            val dlg = AlertDialog.Builder(this, dialogTheme())
                .setMessage("Reading package…")
                .setCancelable(false).create()
            dlg.show()
            exec.execute {
                try {
                    val plan = BundleImporter.prepare(this, uri)
                    runOnUiThread {
                        dlg.dismiss()
                        confirmImport(plan)
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        dlg.dismiss()
                        toast(e.message ?: "Invalid package")
                    }
                }
            }
        }
    }

    private fun confirmImport(plan: ImportPlan) {
        val warn = when (plan.matchesSystem) {
            true -> "Signature matches the system-installed copy."
            false -> "WARNING: This package is signed with a DIFFERENT certificate than the system-installed copy. It will run as itself inside the space and is NOT presented as the official build. Only continue if you trust this file."
            null -> "No system-installed copy to compare the signature with."
        }
        val msg = buildString {
            append("${plan.label}\n${plan.pkg}\n")
            append("Format: ${plan.format.uppercase()} · Splits: ${plan.splits.size}\n")
            append("Install into ${spaceName(pickerTarget())}\n\n")
            append(warn)
            append("\n\nSHA-256:\n${plan.fingerprint ?: "—"}")
            if (plan.systemFingerprint != null) {
                append("\n\n" + "System copy SHA-256:\n")
                append(plan.systemFingerprint)
            }
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Install from file")
            .setMessage(msg)
            .setPositiveButton("Install") { _, _ ->
                busy("Installing ${plan.label}…") {
                    Engine.waitReady(10000)
                    val target = pickerTarget()
                    val (ok, err) = Engine.installFiles(plan.base, plan.splits, target)
                    if (!ok) return@busy err ?: "Install failed"
                    val all = Store.clones(this)
                    all.removeAll { it.pkg == plan.pkg && it.userId == target }
                    all.add(
                        CloneRec(
                            pkg = plan.pkg, label = plan.label, userId = target,
                            source = "file", signature = plan.fingerprint,
                            matchesSystem = plan.matchesSystem
                        )
                    )
                    Store.save(this, all)
                    null
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- home overflow / manage / notifications ----------

    private fun homeOverflow(anchor: View) {
        val items = listOf(
            "Files",
            "Settings",
            "Manage apps",
            "Notifications",
            "Group by",
            "Apps per row",
            if (Prefs.showHidden(this)) "Hide hidden apps" else "Show hidden apps",
            "Restart engine",
            "Share",
            "About"
        )
        val icons = listOf(
            R.drawable.ic_folder, R.drawable.ic_settings, R.drawable.ic_apps,
            R.drawable.ic_bell, R.drawable.ic_group, R.drawable.ic_rows,
            R.drawable.ic_eye, R.drawable.ic_restart, R.drawable.ic_share,
            R.drawable.ic_info
        )
        popupMenu(anchor, items, icons) { which ->
            when (which) {
                0 -> showFiles()
                1 -> showSettings()
                2 -> showManageApps()
                3 -> showNotifications()
                4 -> chooseGroupBy()
                5 -> chooseAppsPerRow()
                6 -> {
                    Prefs.setShowHidden(this, !Prefs.showHidden(this))
                    showHome()
                }
                7 -> stopAllClones()
                8 -> shareApp()
                9 -> showAbout()
            }
        }
    }

    private fun showFiles() {
        ensureExternalFolders()
        val base = java.io.File(
            android.os.Environment.getExternalStorageDirectory(), "SaifSpace")
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Files")
            .setMessage(
                "SaifSpace folder:\n${base.absolutePath}\n\n" +
                    "Clone exports live in data/<Space name>/<package>. " +
                    "Open it from your file manager, or export a clone " +
                    "from its long-press menu.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun shareApp() {
        try {
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT,
                        "SaifSpace — every premium feature free, no ads. " +
                            "https://github.com/TariqueCode/SaifSpace/releases")
                }, "Share SaifSpace"))
        } catch (_: Exception) { openSafely(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun stopAllClones() {
        val clones = Store.clones(this)
        if (clones.isEmpty()) {
            toast("No clones to stop")
            return
        }
        busy("Stopping all clones…") {
            Engine.waitReady(8000)
            clones.forEach { Engine.stop(it.pkg, it.userId) }
            runOnUiThread {
                toast("All ${clones.size} clone(s) stopped. They start again when opened.")
            }
            null
        }
    }

    private fun chooseGroupBy() {
        val options = listOf(
            "By space" to "space",
            "Flat list" to "flat",
            "By app" to "app"
        )
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Group by")
            .setSingleChoiceItems(
                options.map { it.first }.toTypedArray(),
                options.indexOfFirst { it.second == Prefs.groupBy(this) }
            ) { dlg, i ->
                Prefs.setGroupBy(this, options[i].second)
                dlg.dismiss()
                showHome()
            }
            .show()
    }

    private fun chooseAppsPerRow() {
        val value = text(Prefs.gridColumns(this).toString(), 30f, pal.accent, true)
            .apply { gravity = Gravity.CENTER }
        val seek = SeekBar(this).apply {
            max = 4
            progress = (Prefs.gridColumns(this@MainActivity) - 2).coerceIn(0, 4)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    value.text = (p + 2).toString()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        val box = column(20).apply {
            addView(value)
            addView(seek)
            addView(text("2 – 6", 13f, pal.textMuted).apply { gravity = Gravity.CENTER })
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Apps per row")
            .setView(box)
            .setPositiveButton("Apply") { _, _ ->
                Prefs.setGridColumns(this, seek.progress + 2)
                showHome()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun fmtSize(bytes: Long): String = when {
        bytes >= 1048576 -> String.format("%.1f MB", bytes / 1048576.0)
        bytes >= 1024 -> String.format("%.0f kB", bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun showManageApps() {
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        root.addView(header("Manage apps") { showHome() })
        root.addView(spacer(12))
        val clones = Store.clones(this)
        if (clones.isNotEmpty()) {
            val summary = text(
                "${clones.size} clone(s) · calculating storage…",
                14f, pal.textMuted
            )
            root.addView(summary)
            root.addView(spacer(12))
            exec.execute {
                var totalAll = 0L
                var cacheAll = 0L
                for (rec in clones) {
                    val dir = Engine.cloneDataDir(rec.pkg, rec.userId)
                    totalAll += Engine.dirSize(dir)
                    cacheAll += Engine.dirSize(java.io.File(dir, "cache"))
                }
                runOnUiThread {
                    summary.text = "${clones.size} clone(s) · Storage ${fmtSize(totalAll)} · Cache ${fmtSize(cacheAll)}"
                }
            }
        }
        val selected = mutableSetOf<Pair<String, Int>>()
        val boxes = mutableListOf<Pair<CheckBox, CloneRec>>()
        if (clones.isEmpty()) {
            root.addView(text(
                "No clones yet.", 14f, pal.textMuted))
        }
        for (space in Store.spaces(this)) {
            val list = clones.filter { it.userId == space }
            if (list.isEmpty()) continue
            val card = column(14).apply { background = rounded(pal.surface, 18, pal.divider) }
            val head = row()
            head.addView(text(
                spaceName(space), 15f, pal.text, true
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val allBox = CheckBox(this)
            allBox.setOnCheckedChangeListener { _, checked ->
                boxes.filter { it.second.userId == space }
                    .forEach { it.first.isChecked = checked }
            }
            head.addView(allBox)
            card.addView(head)
            for (rec in list) {
                val r = row().apply { setPadding(0, dp(8), 0, dp(8)) }
                r.addView(ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
                    try {
                        setImageDrawable(appIcon(rec.pkg))
                    } catch (_: Exception) {
                        setImageResource(android.R.drawable.sym_def_app_icon)
                    }
                })
                val labels = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                labels.addView(text(rec.displayLabel, 15f, pal.text, true))
                labels.addView(text(rec.pkg, 12f, pal.textMuted))
                val sizeText = text(
                    "Storage …", 12f, pal.textMuted)
                labels.addView(sizeText)
                exec.execute {
                    val dir = Engine.cloneDataDir(rec.pkg, rec.userId)
                    val total = Engine.dirSize(dir)
                    val cache = Engine.dirSize(java.io.File(dir, "cache"))
                    runOnUiThread {
                        sizeText.text = "Storage ${fmtSize(total)} · Cache ${fmtSize(cache)}"
                    }
                }
                r.addView(labels)
                r.setOnClickListener { manageCloneActions(rec) }
                val box = CheckBox(this)
                box.setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(rec.pkg to rec.userId)
                    else selected.remove(rec.pkg to rec.userId)
                }
                boxes.add(box to rec)
                r.addView(box)
                card.addView(r)
            }
            root.addView(card)
            root.addView(spacer(12))
        }
        if (clones.isNotEmpty()) {
            root.addView(button("Select all") {
                boxes.forEach { it.first.isChecked = true }
            })
            root.addView(spacer(10))
            root.addView(button("Delete selected", true) {
                if (selected.isEmpty()) {
                    toast("Nothing selected")
                } else {
                    AlertDialog.Builder(this, dialogTheme())
                        .setTitle("Delete ${selected.size} clone(s)?")
                        .setMessage("The selected clones and their account data will be destroyed. Original apps are not touched.")
                        .setPositiveButton("Delete") { _, _ ->
                            val targets = selected.toList()
                            busy("Deleting…") {
                                Engine.waitReady(8000)
                                targets.forEach { Engine.deleteClone(it.first, it.second) }
                                val all = Store.clones(this)
                                all.removeAll { (it.pkg to it.userId) in targets }
                                Store.save(this, all)
                                null
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            })
        }
        root.addView(spacer(24))
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun manageCloneActions(rec: CloneRec) {
        val items = arrayOf(
            "Clone info",
            "Rename clone",
            "Clear cache",
            "Clear data",
            "Force stop",
            "Delete clone"
        )
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("${rec.displayLabel} · ${"Space"} ${rec.userId + 1}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> cloneInfo(rec)
                    1 -> renameClone(rec) { showManageApps() }
                    2 -> clearCloneCache(rec) { showManageApps() }
                    3 -> confirmClearData(rec) { showManageApps() }
                    4 -> exec.execute { Engine.stop(rec.pkg, rec.userId) }
                    5 -> confirmDeleteClone(rec) { showManageApps() }
                }
            }
            .show()
    }

    private fun showNotifications() {
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        root.addView(header("Notifications") { showHome() })
        root.addView(spacer(12))
        val clones = Store.clones(this)
        if (clones.isEmpty()) {
            root.addView(text(
                "No clones yet.", 14f, pal.textMuted))
        }
        for (space in Store.spaces(this)) {
            val list = clones.filter { it.userId == space }
            if (list.isEmpty()) continue
            val card = column(14).apply { background = rounded(pal.surface, 18, pal.divider) }
            val head = row()
            head.addView(text(
                spaceName(space), 15f, pal.text, true
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(Switch(this).apply {
                isChecked = Prefs.notifMaster(this@MainActivity, space)
                setOnCheckedChangeListener { _, v ->
                    Prefs.setNotifMaster(this@MainActivity, space, v)
                }
            })
            card.addView(head)
            for (rec in list) {
                val r = row().apply { setPadding(0, dp(8), 0, dp(8)) }
                r.addView(ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                    try {
                        setImageDrawable(appIcon(rec.pkg))
                    } catch (_: Exception) {
                        setImageResource(android.R.drawable.sym_def_app_icon)
                    }
                })
                val labels = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                labels.addView(text(rec.displayLabel, 15f, pal.text, true))
                labels.addView(text(rec.pkg, 12f, pal.textMuted))
                r.addView(labels)
                r.addView(Switch(this).apply {
                    isChecked = rec.notifications
                    setOnCheckedChangeListener { _, v ->
                        val all = Store.clones(this@MainActivity)
                        val i = all.indexOfFirst {
                            it.pkg == rec.pkg && it.userId == rec.userId
                        }
                        if (i >= 0) {
                            all[i] = all[i].copy(notifications = v)
                            Store.save(this@MainActivity, all)
                        }
                    }
                })
                card.addView(r)
            }
            root.addView(card)
            root.addView(spacer(12))
        }
        scroll.addView(root)
        setContentView(scroll)
    }

    // ---------- private space PIN keypad ----------

    private fun showPinPad() {
        pal = Prefs.palette(this)
        var stage = if (Prefs.pinHash(this) != null) 0 else 1 // 0 verify, 1 new, 2 confirm
        var firstPin = ""
        var entered = ""
        val root = column(24)
        root.addView(header("Private space") { showSettings() })
        root.addView(spacer(24))
        val title = text("", 24f, pal.text, true).apply { gravity = Gravity.CENTER }
        val sub = text("", 14f, pal.textMuted).apply { gravity = Gravity.CENTER }
        val dots = text("", 26f, pal.accent, true).apply { gravity = Gravity.CENTER }
        fun refresh() {
            title.text = when (stage) {
                0 -> "Enter your current PIN"
                1 -> "Set your private PIN"
                else -> "Confirm your PIN"
            }
            sub.text = "This PIN protects hidden clones and the secret zone on this device."
            dots.text = "●".repeat(entered.length) +
                "○".repeat((4 - entered.length).coerceAtLeast(0))
        }
        root.addView(title)
        root.addView(spacer(8))
        root.addView(sub)
        root.addView(spacer(16))
        root.addView(dots)
        root.addView(spacer(20))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9",
            "Clear", "0", "⌫")
        val grid = GridLayout(this).apply { columnCount = 3 }
        val cellW = (resources.displayMetrics.widthPixels - dp(48)) / 3
        for (key in keys) {
            val cell = text(key, 22f, pal.text, true).apply {
                gravity = Gravity.CENTER
                background = rounded(pal.surface, 999)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = cellW - dp(12)
                    height = dp(72)
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                }
                setOnClickListener {
                    when {
                        key == "⌫" -> entered = entered.dropLast(1)
                        key.length > 1 -> entered = ""
                        entered.length < 8 -> entered += key
                    }
                    refresh()
                }
            }
            grid.addView(cell)
        }
        root.addView(grid)
        root.addView(spacer(16))
        val actions = row()
        actions.addView(button("Cancel") { showSettings() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        actions.addView(spacer(1).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12), 1)
        })
        actions.addView(button("Next", true) {
            when (stage) {
                0 -> if (hashPin(entered) == Prefs.pinHash(this)) {
                    stage = 1; entered = ""; refresh()
                } else {
                    toast("Wrong PIN"); entered = ""; refresh()
                }
                1 -> if (entered.length >= 4) {
                    firstPin = entered; stage = 2; entered = ""; refresh()
                } else toast("PIN must be at least 4 digits")
                else -> if (entered == firstPin) {
                    Prefs.setPinHash(this, hashPin(entered))
                    toast("Private PIN saved")
                    showSettings()
                } else {
                    toast("PINs do not match")
                    stage = 1; entered = ""; firstPin = ""; refresh()
                }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        root.addView(actions)
        if (Prefs.pinHash(this) != null) {
            root.addView(spacer(12))
            root.addView(button("Remove PIN") {
                askPin("Remove PIN") {
                    Prefs.setPinHash(this, null)
                    toast("PIN removed")
                    showSettings()
                }
            })
        }
        refresh()
        setContentView(ScrollView(this).apply {
            setBackgroundColor(pal.bg)
            addView(root)
        })
    }

    // ---------- crash logs / permissions ----------

    private fun showCrashLogs() {
        pal = Prefs.palette(this)
        val file = java.io.File(filesDir, "crash.log")
        val content = if (file.exists()) file.readText() else ""
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        val head = header("Crash logs") { showSettings() }
        head.addView(icon(R.drawable.ic_share, "Share crash log") {
                if (content.isBlank()) {
                    toast("Nothing to share")
                } else try {
                    startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, content.takeLast(20000))
                        }, "Share crash log"))
                } catch (_: Exception) {
                }
        })
        head.addView(icon(R.drawable.ic_delete, "Clear crash logs") {
            file.delete()
            showCrashLogs()
        })
        root.addView(head)
        root.addView(spacer(12))
        root.addView(button("Capture diagnostics log", true) {
            busy("Capturing") {
                val out = try {
                    val proc = Runtime.getRuntime().exec(
                        arrayOf("logcat", "-d", "-t", "800"))
                    proc.inputStream.bufferedReader().readText()
                } catch (e: Exception) { "logcat failed: ${e.message}" }
                runOnUiThread {
                    try {
                        startActivity(Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, out.takeLast(30000))
                            }, "Share diagnostics"))
                    } catch (_: Exception) { toast("Could not share") }
                }
                null
            }
        })
        root.addView(spacer(10))
        root.addView(button("Live log", false) { showLiveLog() })
        root.addView(spacer(12))
        val card = column(14).apply { background = rounded(pal.surface, 18, pal.divider) }
        if (content.isBlank()) {
            card.addView(text(
                "No crash logs yet",
                16f, pal.text, true))
            card.addView(spacer(6))
            card.addView(text(
                "If SaifSpace ever crashes, a local record will appear here. " +
                    "Nothing is uploaded automatically — sharing is always your choice.",
                14f, pal.textMuted))
        } else {
            card.addView(text(content.takeLast(20000), 12f, pal.text).apply {
                typeface = android.graphics.Typeface.MONOSPACE
            })
        }
        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
    }

    private var liveLogHandler: android.os.Handler? = null
    private var liveLogPaused = false
    private var liveLogText: TextView? = null
    private var liveLogScroll: ScrollView? = null
    private var liveLogContent = ""

    private fun stopLiveLog() {
        liveLogHandler?.removeCallbacksAndMessages(null)
        liveLogHandler = null
    }

    private fun showLiveLog() {
        pal = Prefs.palette(this)
        liveLogPaused = false
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        liveLogScroll = scroll
        val root = column()
        root.addView(header("Live log") { stopLiveLog(); showCrashLogs() })
        root.addView(spacer(8))
        root.addView(text(
            "Open a clone, then come back here. The log updates every 2 seconds. " +
                "Nothing is uploaded — sharing is always your choice.",
            13f, pal.textMuted))
        root.addView(spacer(10))
        val controls = row()
        val pauseBtn = button("Pause", false) {
            liveLogPaused = !liveLogPaused
        }
        pauseBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        controls.addView(pauseBtn)
        val shareBtn = button("Share log", true) {
            try {
                startActivity(Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, liveLogContent.takeLast(30000))
                    }, "Share live log"))
            } catch (_: Exception) { toast("Could not share") }
        }
        shareBtn.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        controls.addView(shareBtn)
        root.addView(controls)
        root.addView(spacer(10))
        val card = column(12).apply { background = rounded(pal.surface, 18, pal.divider) }
        val tv = text("Loading log...", 11f, pal.text).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        liveLogText = tv
        card.addView(tv)
        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
        stopLiveLog()
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        liveLogHandler = handler
        val tick = object : Runnable {
            override fun run() {
                if (liveLogHandler !== handler) return
                if (!liveLogPaused) {
                    Thread {
                        val out = try {
                            val proc = Runtime.getRuntime().exec(
                                arrayOf("logcat", "-d", "-t", "8000"))
                            proc.inputStream.bufferedReader().readText()
                        } catch (e: Exception) { "logcat failed: ${e.message}" }
                        val crashHead = try {
                            val dir = java.io.File(filesDir, "crash_logs")
                            val newest = dir.listFiles()?.maxByOrNull { it.lastModified() }
                            if (newest != null) "=== " + newest.name + " ===\n" +
                                newest.readLines().take(80).joinToString("\n") + "\n=== live ===\n"
                            else ""
                        } catch (e: Exception) { "" }
                        val interesting = crashHead + out.lines().filter { line ->
                            !line.contains("Suppressed:") &&
                            !line.contains("Failed to open dex") &&
                            !line.contains("Verification of") &&
                            !line.contains("ImeTracker") &&
                            (line.contains("DIAG") || line.contains("AndroidRuntime") ||
                                line.contains("FATAL") || line.contains("instagram", true) ||
                                line.contains("saif.space") || line.contains("blackbox", true))
                        }.takeLast(400).joinToString("\n")
                        runOnUiThread {
                            if (liveLogHandler === handler) {
                                liveLogContent = interesting
                                liveLogText?.text = if (interesting.isBlank())
                                    "No matching log lines yet. Open a clone and wait a few seconds."
                                else interesting
                                liveLogScroll?.post {
                                    liveLogScroll?.fullScroll(View.FOCUS_DOWN)
                                }
                            }
                        }
                    }.start()
                }
                handler.postDelayed(this, 2000)
            }
        }
        handler.post(tick)
    }

    private fun showPermissions() {
        currentScreen = "permissions"
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        root.addView(header(
            "Permission management") { showSettings() })
        root.addView(spacer(12))
        fun permRow(name: String, why: String, status: String, open: () -> Unit) {
            val r = row().apply {
                setPadding(dp(6), dp(15), dp(6), dp(15))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener { open() }
            }
            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            labels.addView(text(name, 15f, pal.text, true))
            labels.addView(text(why, 13f, pal.textMuted))
            r.addView(labels)
            val ok = status == "Allowed" || status == "Unrestricted"
            r.addView(text(status, 12f,
                if (ok) 0xFF2ECC71.toInt() else pal.textMuted, true).apply {
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = rounded(pal.surfaceAlt, 20)
            })
            root.addView(r)
            root.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(pal.divider)
            })
        }
        fun allowed(b: Boolean) =
            if (b) "Allowed" else "Not allowed"
        fun appSettings() {
            try {
                startActivity(Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) {
            }
        }
        val nm = getSystemService(NotificationManager::class.java)
        permRow("Notifications",
            "Alerts from clones running inside SaifSpace",
            allowed(nm?.areNotificationsEnabled() == true)) {
            try {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (_: Exception) { appSettings() }
        }
        permRow("Camera",
            "For clones that scan, capture or use video input",
            allowed(checkSelfPermission(android.Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED)) { appSettings() }
        val mediaPerm = if (Build.VERSION.SDK_INT >= 33)
            android.Manifest.permission.READ_MEDIA_IMAGES
        else android.Manifest.permission.READ_EXTERNAL_STORAGE
        permRow("Photos and media",
            "For clones that read photos, videos or imported files",
            allowed(checkSelfPermission(mediaPerm) ==
                PackageManager.PERMISSION_GRANTED)) { appSettings() }
        permRow("Display over other apps",
            "Floating windows and quick entry points for clones",
            allowed(Settings.canDrawOverlays(this))) {
            try {
                startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) { appSettings() }
        }
        val usageAllowed = try {
            val aom = getSystemService(AppOpsManager::class.java)
            aom?.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
        permRow("Usage access",
            "Helps launch, switching and keeping clones alive",
            allowed(usageAllowed)) {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (_: Exception) { appSettings() }
        }
        val pm = getSystemService(PowerManager::class.java)
        val unrestricted = pm?.isIgnoringBatteryOptimizations(packageName) == true
        permRow("Battery optimisation",
            "Unrestricted keeps clones and notifications reliable",
            if (unrestricted) "Unrestricted"
            else "Optimised") {
            try {
                startActivity(Intent(
                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) { appSettings() }
        }
        scroll.addView(root)
        setContentView(scroll)
    }

    // ---------- settings / secret / about ----------

    private fun settingRow(label: String, value: String, onClick: () -> Unit): LinearLayout {
        val r = row().apply {
            setPadding(dp(6), dp(15), dp(6), dp(15))
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            layoutParams = lp
            setOnClickListener { onClick() }
        }
        r.addView(text(label, 15f, pal.text).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        r.addView(text(value, 14f, pal.accent, true))
        return r
    }

    private fun choose(title: String, options: List<Pair<String, String>>, apply: (String) -> Unit) {
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(title)
            .setItems(options.map { it.first }.toTypedArray()) { _, i ->
                apply(options[i].second)
                pal = Prefs.palette(this)
                showSettings()
            }
            .show()
    }

    private fun showSettings() {
        currentScreen = "settings"
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        root.addView(header("Settings") { showHome() })
        root.addView(spacer(14))
        root.addView(text("Appearance", 12f, pal.accent, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
        })
        root.addView(settingRow("Theme", Prefs.themeMode(this)) {
            choose("Theme", listOf(
                "Device" to "device",
                "Dark" to "dark",
                "Light" to "light"
            )) { Prefs.setThemeMode(this, it) }
        })
        root.addView(text("Privacy", 12f, pal.accent, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
        })
        val bioRow = row().apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(pal.surface, 14, pal.divider)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }
        bioRow.addView(text("Biometric unlock", 15f, pal.text).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        bioRow.addView(Switch(this).apply {
            isChecked = Prefs.biometric(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setBiometric(this@MainActivity, v) }
        })
        root.addView(bioRow)
        root.addView(settingRow("Secret zone", "›") {
            askPin("Secret zone") { showSecret() }
        })
        root.addView(text("Clones", 12f, pal.accent, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
        })
        root.addView(settingRow(
            "Google services in Space ${currentSpace + 1}",
            if (Engine.gmsInstalled(currentSpace)) "Installed"
            else "Install"
        ) {
            busy("Installing Google services…") {
                Engine.waitReady(10000)
                val (ok, err) = Engine.installGms(currentSpace)
                if (ok) null else err ?: "GMS install failed"
            }
        })
        root.addView(settingRow(
            "All-files access (clone file access)", "›"
        ) {
            try {
                startActivity(Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                ))
            } catch (_: Exception) {
                toast("Open system Settings to grant access")
            }
        })
        root.addView(text("Backup", 12f, pal.accent, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
        })
        root.addView(settingRow("Backup configuration", "›") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "saifspace-backup.json")
            }
            startActivityForResult(intent, 43)
        })
        root.addView(settingRow("Restore configuration", "›") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
            }
            startActivityForResult(intent, 44)
        })
        root.addView(settingRow("Check for updates", "›") {
            try {
                startActivity(Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/TariqueCode/SaifSpace/releases")
                ))
            } catch (_: Exception) {
                toast("github.com/TariqueCode/SaifSpace/releases")
            }
        })
        root.addView(settingRow(
            "Private space",
            if (Prefs.pinHash(this) == null) "Set PIN"
            else "PIN on"
        ) { showPinPad() })
        val gmsRow = row().apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(pal.surface, 14, pal.divider)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }
        gmsRow.addView(text(
            "Auto-install Google Play services",
            15f, pal.text
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        gmsRow.addView(Switch(this).apply {
            isChecked = Prefs.autoGms(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setAutoGms(this@MainActivity, v) }
        })
        root.addView(gmsRow)
        val keepRow = row().apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(pal.surface, 14, pal.divider)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }
        val keepLabels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        keepLabels.addView(text(
            "Keep clones online", 15f, pal.text))
        keepLabels.addView(text(
            "Shows a quiet notification so accounts stay resident. Some phones may still stop background apps.",
            12f, pal.textMuted))
        keepRow.addView(keepLabels)
        keepRow.addView(Switch(this).apply {
            isChecked = Prefs.keepAlive(this@MainActivity)
            setOnCheckedChangeListener { _, v ->
                Prefs.setKeepAlive(this@MainActivity, v)
                KeepAliveService.setEnabled(this@MainActivity, v)
            }
        })
        root.addView(keepRow)
        root.addView(text("System", 12f, pal.accent, true).apply {
            setPadding(dp(4), dp(10), 0, dp(6))
        })
        root.addView(settingRow("Crash logs", "›") { showCrashLogs() })
        root.addView(settingRow(
            "Permission management", "›") { showPermissions() })
        root.addView(settingRow("System app settings", "›") {
            try {
                startActivity(Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) {
            }
        })
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun showSecret() {
        val hidden = Store.clones(this).filter { it.hidden }
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()
        root.addView(header("Secret zone") { showSettings() })
        root.addView(spacer(12))
        if (hidden.isEmpty()) {
            root.addView(text(
                "No hidden clones. Long-press a clone to hide it here.",
                14f, pal.textMuted
            ))
        } else {
            root.addView(cloneGrid(hidden))
        }
        scroll.addView(root)
        setContentView(scroll)
    }


    // About & Developer — fully in English (Saif's order, 2026-12-16).
    // Developer profile facts taken from https://saif.info.bd on 2026-12-16.
    // Theme follows the app setting: Dark / Light / Device. No animation.
    // The logo is shown transparent, with no background set behind it.
    private fun showAbout() {
        pal = Prefs.palette(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg) }
        val root = column()

        fun section(title: String) {
            root.addView(spacer(18))
            root.addView(text(title, 17f, pal.accent, true))
            root.addView(spacer(6))
        }
        fun body(s: String) {
            root.addView(text(s, 14f, pal.text).apply { setLineSpacing(0f, 1.25f) })
        }
        fun card(block: LinearLayout.() -> Unit) {
            val c = column(14).apply {
                background = rounded(pal.surface, 18, pal.divider)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(8)
                layoutParams = lp
            }
            c.block()
            root.addView(c)
        }
        fun fact(label: String, value: String) {
            val r = row().apply { setPadding(0, dp(3), 0, dp(3)) }
            r.addView(text(label, 13f, pal.textMuted, true).apply {
                layoutParams = LinearLayout.LayoutParams(dp(118), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            r.addView(text(value, 14f, pal.text).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            root.addView(r)
        }
        fun openUrl(url: String) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                toast(url)
            }
        }

        root.addView(header("About") { showSettings() })
        root.addView(spacer(10))

        // Logo — transparent PNG exactly as supplied, no background behind it.
        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(120)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            contentDescription = "SaifSpace logo"
        })
        root.addView(spacer(8))
        root.addView(text("SaifSpace", 26f, pal.text, true).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(text(
            "Version 0.1.0 · bd.info.saif.space",
            13f, pal.textMuted
        ).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(text(
            "${Build.MANUFACTURER} ${Build.MODEL} · Android " +
                "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                (Build.SUPPORTED_ABIS.firstOrNull() ?: ""),
            12f, pal.textMuted
        ).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(spacer(6))
        root.addView(text(
            "Run multiple accounts of the same app on one phone — " +
                "every premium feature free, no ads, open source.",
            14f, pal.text
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setLineSpacing(0f, 1.25f)
        })

        section("About SaifSpace")
        body(
            "SaifSpace is an Android app that lets you run several independent " +
                "copies of the same app on a single phone, without root. Each copy " +
                "lives in its own isolated space with its own account, data, " +
                "notifications and storage, so your personal and work accounts can " +
                "stay signed in at the same time and you can switch between them " +
                "in one tap.\n\n" +
                "Unlike similar apps, SaifSpace has no VIP tier and no paywall: " +
                "every premium feature is free for everyone, and there are no ads " +
                "anywhere. It needs no account, carries no analytics or tracking, " +
                "and your clone data never leaves your phone."
        )

        section("What you can do")
        body(
            "• Clone any installed app into a space, including split-APK apps\n" +
                "• Create multiple spaces, each with its own set of clones\n" +
                "• Install apps from file inside a space: APK, XAPK, APKM, APKS or ZIP\n" +
                "• Install a package whose signature differs from the system-installed " +
                "copy, side by side, without uninstalling the original — the " +
                "signature fingerprint is shown and a mismatch is clearly warned\n" +
                "• Keep clones private in a secret zone behind a PIN and biometric lock\n" +
                "• Manage notifications and storage per clone\n" +
                "• Add home-screen shortcuts for individual clone accounts\n" +
                "• Install Google services inside a space where supported\n" +
                "• Customise theme (Dark / Light / Device) and grid layout"
        )

        section("How it works")
        body(
            "SaifSpace uses an on-device virtualization engine. Cloned apps run " +
                "inside a virtual environment managed by SaifSpace, with separate " +
                "virtual user profiles per space. The original app on your phone " +
                "is never modified, and deleting a clone destroys only that " +
                "clone's data."
        )

        section("Privacy & security")
        body(
            "No ads, no analytics, no tracking and no SaifSpace account. Clone " +
                "data stays on your device. Upstream code that uploaded logs, " +
                "spoofed device identity or hid the virtual environment was " +
                "removed before release. The app is open source, so anyone can " +
                "verify exactly what it does."
        )

        section("Honest limits")
        body(
            "Banking, payment and integrity-checked apps may detect the virtual " +
                "environment and refuse to run; SaifSpace does not bypass those " +
                "checks. Google sign-in inside a clone can fail even with Google " +
                "services installed. Compatibility varies by Android version, " +
                "device maker and the target app, and some apps may need battery " +
                "optimisation turned off to keep notifications reliable."
        )

        section("Developer")
        card {
            // Developer portrait: one clean line-art image, transparent,
            // tinted per theme. No offset copies, no background.
            val portrait = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.developer_portrait)
                setColorFilter(if (pal.dark) Brand.CYAN else Brand.BLUE)
                layoutParams = LinearLayout.LayoutParams(dp(184), dp(184)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                contentDescription = "Developer portrait"
            }
            addView(portrait)
            addView(spacer(10))
            addView(text("Saif Al-Islam", 20f, pal.text, true).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })
            addView(spacer(2))
            addView(text(
                "Full-Stack Software Engineer & Digital Solutions Developer",
                14f, pal.accent, true
            ).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(spacer(8))
            addView(text(
                "I engineer digital solutions — from idea to production: websites, " +
                    "applications, software, APIs and automation built around real " +
                    "needs. I design and develop modern digital products with a " +
                    "full-stack mindset: clean interfaces, reliable backends, " +
                    "secure integrations and production-ready infrastructure.\n\n" +
                    "I'm Saif Al-Islam, a Bangladesh-based Full-Stack Software " +
                    "Engineer & Digital Solutions Developer. I work across " +
                    "interfaces, application logic, databases, APIs, automation " +
                    "and deployment — bringing the different layers together into " +
                    "one coherent solution. My approach is practical: understand " +
                    "the problem first, choose technology for the job, build in a " +
                    "maintainable way, test the important paths, then deploy with " +
                    "production in mind.",
                14f, pal.text
            ).apply { setLineSpacing(0f, 1.25f) })
        }
        fact("Core role", "Full-Stack Software Engineer")
        fact("Specialty", "Digital Solutions & Systems")
        fact("Base", "Bangladesh")
        fact("Work mode", "Remote / Worldwide")
        fact("Focus", "Web • Software • APIs • Automation")
        fact("Communication", "English and Bengali")
        fact("Availability", "Available for selected projects")
        fact("Website", "saif.info.bd")

        section("What the developer builds")
        body(
            "• Web Development — fast, responsive, accessible websites\n" +
                "• Web Applications — dashboards, portals, authentication, APIs\n" +
                "• Custom Software — business systems and workflow tools\n" +
                "• APIs & Integrations — REST/JSON, webhooks, payments\n" +
                "• Automation — Python workflows and developer tools\n" +
                "• Infrastructure — Linux / VPS / cPanel, DNS, SSL, deployment\n" +
                "• Android & API-connected apps"
        )

        section("Engineering stack")
        body(
            "HTML5, CSS3, JavaScript, TypeScript, React, Next.js, PHP, Laravel, " +
                "Node.js, Python, MySQL, PostgreSQL, REST APIs, Docker, Linux, " +
                "Git, GitHub, Apache, Nginx, PHP-FPM, FFmpeg, HLS, Android, " +
                "Security, Automation and DevOps."
        )

        root.addView(spacer(16))
        root.addView(button("Developer Website — saif.info.bd", true) {
            openUrl("https://saif.info.bd")
        })
        root.addView(spacer(10))
        root.addView(button("SaifSpace Source Code — GitHub") {
            openUrl("https://github.com/TariqueCode/SaifSpace")
        })

        section("Help & FAQ")
        body(
            "How do I add a second account? Tap +, choose the app, then sign " +
                "in inside the clone with your other account.\n\n" +
                "Can I install an app that is not on my phone? Yes — use " +
                "Install from file and pick an APK, XAPK, APKM, APKS or ZIP " +
                "package. If its signature differs from the installed copy, " +
                "SaifSpace shows the fingerprint and warns you first.\n\n" +
                "Why does a banking app refuse to run? Some apps check for a " +
                "virtual environment and block it. SaifSpace does not bypass " +
                "those checks.\n\n" +
                "Notifications are late — what can I do? Allow notifications " +
                "for SaifSpace and turn off battery optimisation for it in " +
                "system Settings.\n\n" +
                "Does deleting a clone affect the original app? No. Only the " +
                "clone and its data are removed."
        )

        section("Licence & credits")
        body(
            "SaifSpace is open source under the Apache License 2.0. The " +
                "virtualization engine is based on the BlackBox family, " +
                "including NewBlackbox (ALEX5402) and split-APK support from " +
                "MaxCloner, used under Apache-2.0 with attribution. Spoofing, " +
                "anti-detection, VPN mode and log-upload code from upstream " +
                "were removed.\n\n" +
                "© Saif Al-Islam — saif.info.bd"
        )
        root.addView(spacer(20))

        scroll.addView(root)
        setContentView(scroll)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        showHome()
    }
}
