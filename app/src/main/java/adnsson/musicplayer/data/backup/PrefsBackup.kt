package adnsson.musicplayer.data.backup

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal object PrefsBackup {

    fun dump(context: Context, file: String, include: (String) -> Boolean = { true }): JSONObject {
        val out = JSONObject()
        context.getSharedPreferences(file, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            if (!include(key)) return@forEach
            val (type, encoded) = when (value) {
                is Boolean -> "b" to value
                is Int -> "i" to value
                is Long -> "l" to value
                is Float -> "f" to value.toDouble()
                is String -> "s" to value
                is Set<*> -> "ss" to JSONArray(value.toList())
                else -> return@forEach
            }
            out.put(key, JSONObject().put("t", type).put("v", encoded))
        }
        return out
    }

    /** Menimpa kunci yang ada di cadangan; kunci lain dibiarkan. */
    fun restore(context: Context, file: String, data: JSONObject, include: (String) -> Boolean = { true }) {
        val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
        for (key in data.keys()) {
            if (!include(key)) continue
            val item = data.optJSONObject(key) ?: continue
            when (item.optString("t")) {
                "b" -> editor.putBoolean(key, item.optBoolean("v"))
                "i" -> editor.putInt(key, item.optInt("v"))
                "l" -> editor.putLong(key, item.optLong("v"))
                "f" -> item.optDouble("v").takeIf { it.isFinite() }?.let { editor.putFloat(key, it.toFloat()) }
                "s" -> editor.putString(key, item.optString("v"))
                "ss" -> item.optJSONArray("v")?.let { arr ->
                    editor.putStringSet(key, (0 until arr.length()).map { arr.optString(it) }.toSet())
                }
            }
        }
        editor.apply()
    }
}
