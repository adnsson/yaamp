package adnsson.musicplayer.ui.components.artwork

import androidx.compose.ui.platform.LocalContext
import android.view.View
import android.view.Gravity
import android.graphics.drawable.ColorDrawable
import android.content.ContextWrapper
import android.content.Context
import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** Stretches the surrounding Dialog window behind the system bars, with light bar icons. */
@Composable
internal fun FullscreenViewerWindow() {
    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        // Ukuran window dialog disamakan dengan window Activity. MATCH_PARENT saja
        // masih menyisakan celah di tepi atas pada sebagian perangkat.
        val activityWindow = context.findActivity()?.window
        if (activityWindow != null) {
            window.attributes = WindowManager.LayoutParams().apply {
                copyFrom(activityWindow.attributes)
                type = window.attributes.type
                token = window.attributes.token
            }
            val width = activityWindow.decorView.width
            val height = activityWindow.decorView.height
            window.setLayout(width, height)
            (view.parent as? View)?.let { host ->
                host.layoutParams = host.layoutParams?.also {
                    it.width = width
                    it.height = height
                }
            }
        }
        window.setGravity(Gravity.TOP or Gravity.START)
        window.decorView.setPadding(0, 0, 0, 0)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        )
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        // Android 11+: tanpa ini window dialog tetap digeser menjauhi system bar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                fitInsetsTypes = 0
                fitInsetsSides = 0
            }
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
