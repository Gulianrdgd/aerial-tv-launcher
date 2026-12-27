package nl.julian.aerial.media

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import nl.julian.aerial.data.NotificationsRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Lets the launcher read media sessions (Now Playing) and notifications.
 * Android TV has no settings screen for this; grant it once with:
 * adb shell cmd notification allow_listener nl.julian.aerial/nl.julian.aerial.media.LauncherListenerService
 */
class LauncherListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        NotificationsRepository.attach(this)
        refresh()
    }

    override fun onListenerDisconnected() {
        worker.execute { NotificationsRepository.detach(this) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification) = refresh()

    /** In the background: Android connects us while the home screen starts, and reading the apps' icons held that up. */
    private fun refresh() = worker.execute {
        runCatching { activeNotifications }.getOrNull()?.let { NotificationsRepository.publish(this, it) }
    }

    private companion object {
        /** One thread, so what came last also shows last. */
        val worker: ExecutorService = Executors.newSingleThreadExecutor()
    }
}
