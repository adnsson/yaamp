package adnsson.musicplayer.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

class ViewPreferences private constructor(private val prefs: SharedPreferences) {

    fun <T : Enum<T>> getEnum(key: String, default: T, values: Array<T>): T {
        val name = prefs.getString(key, null) ?: return default
        return values.firstOrNull { it.name == name } ?: default
    }

    fun putEnum(key: String, value: Enum<*>) {
        prefs.edit().putString(key, value.name).apply()
    }

    fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    companion object {
        const val FILE = "library_view_prefs"

        fun get(context: Context): ViewPreferences =
            ViewPreferences(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}

@Composable
fun <T : Enum<T>> rememberPersistedEnum(key: String, default: T, values: Array<T>): MutableState<T> {
    val context = LocalContext.current
    val prefs = remember(context) { ViewPreferences.get(context) }
    val state = remember(key) { mutableStateOf(prefs.getEnum(key, default, values)) }
    LaunchedEffect(key, state.value) { prefs.putEnum(key, state.value) }
    return state
}

@Composable
fun rememberPersistedBoolean(key: String, default: Boolean): MutableState<Boolean> {
    val context = LocalContext.current
    val prefs = remember(context) { ViewPreferences.get(context) }
    val state = remember(key) { mutableStateOf(prefs.getBoolean(key, default)) }
    LaunchedEffect(key, state.value) { prefs.putBoolean(key, state.value) }
    return state
}
