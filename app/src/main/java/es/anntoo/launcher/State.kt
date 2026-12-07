package es.anntoo.launcher

import android.app.Application
import android.appwidget.AppWidgetProviderInfo
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlin.math.ceil

class LauncherState(application: Application) : AndroidViewModel(application) {
    private val store = Store(application)
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var settings by mutableStateOf(store.settings())
        private set
    var items by mutableStateOf(store.items())
        private set
    var currentPage = 0

    private fun toast(text: String) = Toast.makeText(getApplication(), text, Toast.LENGTH_SHORT).show()

    fun onApps(list: List<AppEntry>) {
        apps = list
        if (list.isEmpty()) return
        if (!store.hasItems) {
            update(defaultItems(getApplication(), list))
            return
        }
        val installed = list.map { it.key }.toSet()
        val cleaned = items.mapNotNull { item ->
            if (item.isWidget) item
            else item.copy(apps = item.apps.filter { it in installed }).takeIf { it.apps.isNotEmpty() }
        }
        if (cleaned != items) update(cleaned)
    }

    fun update(new: List<Item>) {
        items = new
        store.save(new)
    }

    fun change(new: Settings) {
        settings = new
        store.save(new)
        update(items.fitTo(new))
    }

    fun replace(old: Item, new: Item?) = update(items.mapNotNull { if (it == old) new else it })

    fun addApp(key: String) {
        val spot = items.freeSpot(1, 1, settings, currentPage) ?: return toast("No hay hueco libre")
        update(items + spot.copy(apps = listOf(key)))
    }

    fun addWidget(id: Int, info: AppWidgetProviderInfo, density: Float) {
        val w = ceil(info.minWidth / density / 80f).toInt().coerceIn(1, settings.cols)
        val h = ceil(info.minHeight / density / 100f).toInt().coerceIn(1, settings.rows)
        val spot = items.freeSpot(w, h, settings, currentPage) ?: items.freeSpot(1, 1, settings, currentPage)
        if (spot == null) return toast("No hay hueco libre")
        update(items + spot.copy(widgetId = id))
    }

    /** Mueve el elemento a una celda; sobre otra app crea o amplia una carpeta. */
    fun drop(from: Item, page: Int, x: Int, y: Int) {
        val target = items.firstOrNull { it.covers(page, x, y) }
        if (target == from || target?.isWidget == true) return
        if (target == null) {
            val moved = from.copy(page = page, x = x, y = y)
            if ((items - from).fits(moved, settings)) replace(from, moved)
        } else {
            val merged = target.copy(
                apps = (target.apps + from.apps).distinct(),
                name = target.name.ifEmpty { "Carpeta" }
            )
            update(items.mapNotNull {
                when (it) {
                    from -> null
                    target -> merged
                    else -> it
                }
            })
        }
    }

    /** Mueve o redimensiona un widget solo si el resultado cabe. */
    fun reshape(old: Item, new: Item): Item {
        if (new.page !in 0 until PAGES || new.w < 1 || new.h < 1 || !(items - old).fits(new, settings)) {
            toast("No cabe ahí")
            return old
        }
        replace(old, new)
        return new
    }

    fun export(): String = store.encode(items.filter { !it.isWidget })

    fun import(text: String) {
        try {
            val imported = store.decode(text)
            update((items.filter { it.isWidget } + imported.filter { !it.isWidget }).fitTo(settings))
            toast("Disposición restaurada")
        } catch (e: Exception) {
            toast("Archivo no válido")
        }
    }
}
