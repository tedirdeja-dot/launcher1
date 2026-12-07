package es.anntoo.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.Toast
import kotlin.math.abs

/** Detecta la pulsacion larga sin quitar los toques normales al widget. */
class LauncherWidgetView(context: Context) : AppWidgetHostView(context) {
    var onLong: () -> Unit = {}
    private var fired = false
    private var downX = 0f
    private var downY = 0f
    private val trigger = Runnable {
        fired = true
        onLong()
    }

    private fun track(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fired = false
                downX = e.x
                downY = e.y
                postDelayed(trigger, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(context).scaledTouchSlop
                if (abs(e.x - downX) > slop || abs(e.y - downY) > slop) removeCallbacks(trigger)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(trigger)
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        track(e)
        return fired
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        track(e)
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(trigger)
        super.onDetachedFromWindow()
    }
}

class LauncherWidgetHost(context: Context) : AppWidgetHost(context, 1024) {
    override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView =
        LauncherWidgetView(context)
}

/** Reserva, autoriza y configura un widget antes de entregarlo a la interfaz. */
class WidgetController(private val activity: Activity, private val onReady: (Int, AppWidgetProviderInfo) -> Unit) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    val host = LauncherWidgetHost(activity.applicationContext)
    private val prefs = activity.getSharedPreferences("pending", Context.MODE_PRIVATE)
    private var pending: Int
        get() = prefs.getInt("id", -1)
        set(value) { prefs.edit().putInt("id", value).apply() }

    fun add(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pending = id
        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            configure(id)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            activity.startActivityForResult(intent, REQUEST_BIND)
        }
    }

    private fun configure(id: Int) {
        val info = manager.getAppWidgetInfo(id) ?: return cancel()
        if (info.configure == null) return finish(id)
        try {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQUEST_CONFIGURE, null as Bundle?)
        } catch (e: Exception) {
            Toast.makeText(activity, "No se puede configurar el widget", Toast.LENGTH_SHORT).show()
            cancel()
        }
    }

    private fun finish(id: Int) {
        manager.getAppWidgetInfo(id)?.let { onReady(id, it) }
        pending = -1
    }

    private fun cancel() {
        if (pending >= 0) host.deleteAppWidgetId(pending)
        pending = -1
    }

    fun result(request: Int, code: Int) {
        if (request != REQUEST_BIND && request != REQUEST_CONFIGURE) return
        val id = pending
        if (id < 0) return
        if (code != Activity.RESULT_OK) cancel()
        else if (request == REQUEST_BIND) configure(id)
        else finish(id)
    }

    companion object {
        private const val REQUEST_BIND = 10
        private const val REQUEST_CONFIGURE = 11
    }
}
