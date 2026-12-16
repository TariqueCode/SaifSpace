package bd.info.saif.space

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CloneRec(
    val pkg: String,
    val label: String,
    val userId: Int,
    val source: String, // installed | file
    val signature: String?,
    val matchesSystem: Boolean?,
    val hidden: Boolean = false,
    val notifications: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val customLabel: String? = null
) {
    /** Name shown everywhere; user rename wins over the app label. */
    val displayLabel: String get() = customLabel?.takeIf { it.isNotBlank() } ?: label
}

/** Local registry (SharedPreferences + JSON). No backend, no account. */
object Store {
    fun clones(c: Context): MutableList<CloneRec> {
        val out = mutableListOf<CloneRec>()
        try {
            val arr = JSONArray(Prefs.registry(c))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    CloneRec(
                        pkg = o.getString("pkg"),
                        label = o.optString("label", o.getString("pkg")),
                        userId = o.getInt("user"),
                        source = o.optString("source", "installed"),
                        signature = if (o.isNull("sig")) null else o.optString("sig"),
                        matchesSystem = if (o.isNull("match")) null else o.optBoolean("match"),
                        hidden = o.optBoolean("hidden", false),
                        notifications = o.optBoolean("notif", true),
                        createdAt = o.optLong("created", 0L),
                        customLabel = if (o.isNull("custom")) null else o.optString("custom")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun save(c: Context, list: List<CloneRec>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject()
                    .put("pkg", r.pkg).put("label", r.label).put("user", r.userId)
                    .put("source", r.source)
                    .put("sig", r.signature ?: JSONObject.NULL)
                    .put("match", r.matchesSystem ?: JSONObject.NULL)
                    .put("hidden", r.hidden).put("notif", r.notifications)
                    .put("created", r.createdAt)
                    .put("custom", r.customLabel ?: JSONObject.NULL)
            )
        }
        Prefs.setRegistry(c, arr.toString())
    }

    fun spaces(c: Context): MutableList<Int> {
        val out = mutableListOf<Int>()
        try {
            val arr = JSONArray(Prefs.spaces(c))
            for (i in 0 until arr.length()) out.add(arr.getInt(i))
        } catch (_: Exception) {
        }
        if (out.isEmpty()) out.add(0)
        return out
    }

    fun saveSpaces(c: Context, list: List<Int>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        Prefs.setSpaces(c, arr.toString())
    }
}
