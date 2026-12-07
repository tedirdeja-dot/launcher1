package es.anntoo.launcher

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast

fun Context.safeStart(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(this, "No se puede abrir", Toast.LENGTH_SHORT).show()
    }
}

fun Context.launchApp(app: AppEntry) {
    try {
        getSystemService(LauncherApps::class.java)
            .startMainActivity(app.component, Process.myUserHandle(), null, null)
    } catch (e: Exception) {
        Toast.makeText(this, "No se puede abrir", Toast.LENGTH_SHORT).show()
    }
}

fun Context.appInfo(app: AppEntry) = safeStart(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.component.packageName))
)

fun Context.uninstall(app: AppEntry) = safeStart(
    Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.component.packageName))
)

fun Context.webSearch() = safeStart(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, ""))
fun Context.voice() = safeStart(Intent(Intent.ACTION_VOICE_COMMAND))
fun Context.openCalendar() =
    safeStart(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
fun Context.wallpaper() =
    safeStart(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo de pantalla"))
fun Context.defaultHomeSettings() = safeStart(Intent(Settings.ACTION_HOME_SETTINGS))

fun Context.shortcutsFor(app: AppEntry): List<ShortcutInfo> = try {
    val query = LauncherApps.ShortcutQuery()
        .setPackage(app.component.packageName)
        .setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
        )
    getSystemService(LauncherApps::class.java).getShortcuts(query, Process.myUserHandle())
        .orEmpty().filter { it.isEnabled }.take(4)
} catch (e: Exception) {
    emptyList()  // solo disponible si es el lanzador predeterminado
}

fun Context.openShortcut(shortcut: ShortcutInfo) {
    try {
        getSystemService(LauncherApps::class.java).startShortcut(shortcut, null, null)
    } catch (e: Exception) {
        Toast.makeText(this, "No se puede abrir", Toast.LENGTH_SHORT).show()
    }
}

fun Context.notificationAccess() = safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
