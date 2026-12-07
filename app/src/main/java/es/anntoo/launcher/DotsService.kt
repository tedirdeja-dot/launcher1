package es.anntoo.launcher

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Dots {
    var packages by mutableStateOf<Set<String>>(emptySet())
}

class DotsService : NotificationListenerService() {
    private fun refresh() {
        Dots.packages = try {
            activeNotifications.orEmpty()
                .filter { !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
                .map { it.packageName }.toSet()
        } catch (e: SecurityException) {
            emptySet()
        }
    }

    override fun onListenerConnected() = refresh()
    override fun onListenerDisconnected() { Dots.packages = emptySet() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
}
