package es.anntoo.launcher

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val state: LauncherState by viewModels()
    private lateinit var widgets: WidgetController
    private var homePresses by mutableIntStateOf(0)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(p: String, u: UserHandle) = reload()
        override fun onPackageRemoved(p: String, u: UserHandle) = reload()
        override fun onPackageChanged(p: String, u: UserHandle) = reload()
        override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
        override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = reload()
    }

    private fun reload() {
        val appContext = applicationContext
        val themed = state.settings.themed
        thread {
            val list = loadApps(appContext, themed)
            runOnUiThread { state.onApps(list) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgets = WidgetController(this) { id, info -> state.addWidget(id, info, resources.displayMetrics.density) }
        getSystemService(LauncherApps::class.java).registerCallback(callback, Handler(Looper.getMainLooper()))
        setContent {
            val dark = isSystemInDarkTheme()
            val context = LocalContext.current
            val colors = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (dark) darkColorScheme() else lightColorScheme()
            }
            LaunchedEffect(state.settings.themed) { reload() }
            MaterialTheme(colorScheme = colors) {
                LauncherScreen(state, widgets, homePresses)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.host.startListening()
    }

    override fun onStop() {
        widgets.host.stopListening()
        super.onStop()
    }

    @Deprecated("AppWidgetHost exige startActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        widgets.result(requestCode, resultCode)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) homePresses++
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(callback)
        super.onDestroy()
    }
}
