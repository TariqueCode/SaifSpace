package bd.info.saif.space

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/** Brand colors sampled from Saif's logo. See docs/brand.md. */
object Brand {
    const val CYAN = 0xFF1FE1FA.toInt()
    const val AZURE = 0xFF14BAF7.toInt()
    const val BLUE = 0xFF0467E6.toInt()
    const val VIOLET = 0xFF5105AF.toInt()
    const val PURPLE = 0xFFA504ED.toInt()
    const val MAGENTA = 0xFFE604D7.toInt()
    const val PINK = 0xFFDB24CA.toInt()
    const val DEEP_NAVY = 0xFF10075D.toInt()
    const val INDIGO = 0xFF1E0362.toInt()
    val GRADIENT = intArrayOf(CYAN, BLUE, VIOLET, PURPLE, MAGENTA)
    val SPACE_RINGS = intArrayOf(MAGENTA, PURPLE, PINK, AZURE, VIOLET)
}

class Palette(val dark: Boolean) {
    val bg: Int = if (dark) Color.BLACK else 0xFFF6F4FF.toInt()
    val surface: Int = if (dark) 0xFF0B0630.toInt() else Color.WHITE
    val surfaceAlt: Int = if (dark) Brand.INDIGO else 0xFFE9E4FF.toInt()
    val text: Int = if (dark) Color.WHITE else Brand.DEEP_NAVY
    val textMuted: Int = if (dark) 0xFFB9B3E6.toInt() else 0xFF4A4570.toInt()
    val divider: Int = if (dark) 0xFF2A1B6E.toInt() else 0xFFD9D2F5.toInt()
    val accent: Int = if (dark) Brand.CYAN else Brand.BLUE
}

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("saifspace", Context.MODE_PRIVATE)

    fun themeMode(c: Context): String = sp(c).getString("theme", "device") ?: "device"
    fun setThemeMode(c: Context, v: String) = sp(c).edit().putString("theme", v).apply()
    fun gridColumns(c: Context): Int = sp(c).getInt("grid", 4)
    fun setGridColumns(c: Context, v: Int) = sp(c).edit().putInt("grid", v).apply()
    fun pinHash(c: Context): String? = sp(c).getString("pin_hash", null)
    fun setPinHash(c: Context, v: String?) = sp(c).edit().putString("pin_hash", v).apply()
    fun biometric(c: Context): Boolean = sp(c).getBoolean("biometric", false)
    fun setBiometric(c: Context, v: Boolean) = sp(c).edit().putBoolean("biometric", v).apply()
    fun registry(c: Context): String = sp(c).getString("registry", "[]") ?: "[]"
    fun setRegistry(c: Context, v: String) = sp(c).edit().putString("registry", v).apply()
    fun groupBy(c: Context): String = sp(c).getString("group_by", "space") ?: "space"
    fun setGroupBy(c: Context, v: String) = sp(c).edit().putString("group_by", v).apply()
    fun showHidden(c: Context): Boolean = sp(c).getBoolean("show_hidden", false)
    fun setShowHidden(c: Context, v: Boolean) = sp(c).edit().putBoolean("show_hidden", v).apply()
    fun autoGms(c: Context): Boolean = sp(c).getBoolean("auto_gms", false)
    fun setAutoGms(c: Context, v: Boolean) = sp(c).edit().putBoolean("auto_gms", v).apply()
    fun notifMaster(c: Context, space: Int): Boolean =
        sp(c).getBoolean("notif_master_$space", true)
    fun setNotifMaster(c: Context, space: Int, v: Boolean) =
        sp(c).edit().putBoolean("notif_master_$space", v).apply()
    fun keepAlive(c: Context): Boolean = sp(c).getBoolean("keep_alive", false)
    fun setKeepAlive(c: Context, v: Boolean) = sp(c).edit().putBoolean("keep_alive", v).apply()
    fun spaceNote(c: Context, space: Int): String? =
        sp(c).getString("space_note_$space", null)?.takeIf { it.isNotBlank() }
    fun setSpaceNote(c: Context, space: Int, v: String?) =
        sp(c).edit().putString("space_note_$space", v?.trim()?.takeIf { it.isNotEmpty() }).apply()
    fun spaces(c: Context): String = sp(c).getString("spaces", "[0]") ?: "[0]"
    fun setSpaces(c: Context, v: String) = sp(c).edit().putString("spaces", v).apply()

    fun palette(c: Context): Palette {
        val dark = when (themeMode(c)) {
            "dark" -> true
            "light" -> false
            else -> (c.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        return Palette(dark)
    }

}

