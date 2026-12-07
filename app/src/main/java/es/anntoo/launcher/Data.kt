package es.anntoo.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject

const val PAGES = 5
const val DOCK = -1

data class AppEntry(val key: String, val label: String, val component: ComponentName, val icon: ImageBitmap)

data class Settings(
    val cols: Int = 4,
    val rows: Int = 5,
    val labels: Boolean = true,
    val themed: Boolean = false,
    val dots: Boolean = true,
    val transition: Int = 0,
    val hidden: Set<String> = emptySet()
)

/** Elemento del escritorio: app (1 clave), carpeta (varias) o widget (widgetId >= 0). */
data class Item(
    val page: Int,
    val x: Int,
    val y: Int,
    val w: Int = 1,
    val h: Int = 1,
    val apps: List<String> = emptyList(),
    val name: String = "",
    val widgetId: Int = -1
) {
    val isWidget get() = widgetId >= 0
    val isFolder get() = !isWidget && apps.size > 1
    val id get() = "${page}_${x}_$y"
    fun covers(p: Int, cx: Int, cy: Int) = page == p && cx >= x && cx < x + w && cy >= y && cy < y + h
}

fun List<Item>.fits(item: Item, s: Settings): Boolean {
    val rows = if (item.page == DOCK) 1 else s.rows
    if (item.x < 0 || item.y < 0 || item.x + item.w > s.cols || item.y + item.h > rows) return false
    return none {
        it.page == item.page && it.x < item.x + item.w && item.x < it.x + it.w &&
            it.y < item.y + item.h && item.y < it.y + it.h
    }
}

fun List<Item>.freeSpot(w: Int, h: Int, s: Settings, from: Int = 0): Item? {
    for (p in (from until PAGES) + (0 until from))
        for (y in 0..s.rows - h)
            for (x in 0..s.cols - w) {
                val candidate = Item(p, x, y, w, h)
                if (fits(candidate, s)) return candidate
            }
    return null
}

/** Recoloca lo que quede fuera al cambiar el tamano de la cuadricula. */
fun List<Item>.fitTo(s: Settings): List<Item> {
    val result = mutableListOf<Item>()
    for (item in this) {
        val sized = item.copy(w = item.w.coerceAtMost(s.cols), h = item.h.coerceAtMost(s.rows))
        if (result.fits(sized, s)) result += sized
        else result.freeSpot(sized.w, sized.h, s)?.let { result += sized.copy(page = it.page, x = it.x, y = it.y) }
            ?: result.add(sized.copy(page = PAGES))  // se conserva fuera de la vista
    }
    return result
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    val hasItems get() = prefs.contains("items")

    fun settings() = Settings(
        cols = prefs.getInt("cols", 4), rows = prefs.getInt("rows", 5),
        labels = prefs.getBoolean("labels", true),
        dots = prefs.getBoolean("dots", true), themed = prefs.getBoolean("themed", false),
        hidden = prefs.getStringSet("hidden", emptySet())!!.toSet(),
        transition = prefs.getInt("transition", 0)
    )

    fun save(s: Settings) {
        prefs.edit().putInt("cols", s.cols).putInt("rows", s.rows).putBoolean("labels", s.labels)
            .putBoolean("themed", s.themed).putInt("transition", s.transition).putBoolean("dots", s.dots).putStringSet("hidden", s.hidden).apply()
    }

    fun items(): List<Item> = prefs.getString("items", null)?.let { decode(it) } ?: emptyList()

    fun save(items: List<Item>) {
        prefs.edit().putString("items", encode(items)).apply()
    }

    fun encode(items: List<Item>): String = JSONArray(items.map {
        JSONObject().put("page", it.page).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h)
            .put("apps", JSONArray(it.apps)).put("name", it.name).put("widget", it.widgetId)
    }).toString()

    fun decode(text: String): List<Item> {
        val array = JSONArray(text)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val apps = o.getJSONArray("apps")
            Item(
                o.getInt("page"), o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"),
                (0 until apps.length()).map { apps.getString(it) }, o.getString("name"), o.getInt("widget")
            )
        }
    }
}

private fun render(drawable: Drawable, context: Context, themed: Boolean): Bitmap {
    if (themed && Build.VERSION.SDK_INT >= 33 && drawable is AdaptiveIconDrawable) {
        val mono = drawable.monochrome
        if (mono != null) {
            val size = 144
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = context.getColor(android.R.color.system_accent1_100)
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            val layer = mono.mutate()
            layer.setTint(context.getColor(android.R.color.system_accent1_700))
            val inset = size / 4
            layer.setBounds(-inset, -inset, size + inset, size + inset)
            layer.draw(canvas)
            return bitmap
        }
    }
    return drawable.toBitmap(144, 144)
}

fun loadApps(context: Context, themed: Boolean): List<AppEntry> {
    val service = context.getSystemService(LauncherApps::class.java)
    val density = context.resources.displayMetrics.densityDpi
    return service.getActivityList(null, Process.myUserHandle())
        .filter { it.componentName.packageName != context.packageName }
        .map {
            val drawable = if (themed) it.getIcon(density) else it.getBadgedIcon(density)
            AppEntry(
                it.componentName.flattenToString(), it.label.toString(), it.componentName,
                render(drawable, context, themed).asImageBitmap()
            )
        }
        .sortedBy { it.label.lowercase() }
}

fun defaultItems(context: Context, apps: List<AppEntry>): List<Item> {
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    )
    return intents.mapIndexedNotNull { i, intent ->
        val pkg = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        apps.firstOrNull { it.component.packageName == pkg }?.let { Item(DOCK, i, 0, apps = listOf(it.key)) }
    }
}
