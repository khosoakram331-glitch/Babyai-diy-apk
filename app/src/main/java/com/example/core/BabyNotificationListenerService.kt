package com.example.core

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val postedAt: Long
)

object NotificationStore {
    private const val MAX_ITEMS = 20
    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    fun addOrUpdate(item: CapturedNotification) {
        val current = _notifications.value.filterNot { it.key == item.key }.toMutableList()
        current.add(0, item)
        _notifications.value = current.take(MAX_ITEMS)
    }

    fun removeByKey(key: String) {
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    fun clear() {
        _notifications.value = emptyList()
    }

    fun isAccessGranted(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val target = ComponentName(context, BabyNotificationListenerService::class.java)
        return enabledListeners.split(":").any { entry ->
            ComponentName.unflattenFromString(entry) == target
        }
    }
}

class BabyNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.isOngoing) return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(sbn.packageName)

        NotificationStore.addOrUpdate(
            CapturedNotification(
                key = sbn.key,
                appName = appLabel,
                title = title.ifBlank { appLabel },
                text = text,
                postedAt = sbn.postTime
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) {
            NotificationStore.removeByKey(sbn.key)
        }
    }
}
