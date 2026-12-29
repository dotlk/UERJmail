package com.uerjmail

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.uerjmail.data.session.AndroidLoginSessionStore
import com.uerjmail.data.offline.RoomOfflineMailCache
import com.uerjmail.domain.model.NotificationMessageTarget
import com.uerjmail.notifications.EmailNotificationIntent
import com.uerjmail.notifications.EmailNotificationScheduler

class MainActivity : ComponentActivity() {
    private lateinit var sessionStore: AndroidLoginSessionStore
    private lateinit var offlineMailCache: RoomOfflineMailCache
    private val notificationMessageTarget = mutableStateOf<NotificationMessageTarget?>(null)
    private val notificationPreferences by lazy {
        getSharedPreferences("uerjmail_notification_preferences", MODE_PRIVATE)
    }
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) EmailNotificationScheduler.schedule(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionStore = AndroidLoginSessionStore(applicationContext)
        offlineMailCache = RoomOfflineMailCache(applicationContext)
        notificationMessageTarget.value = targetFrom(intent)

        setContent {
            App(
                sessionStore = sessionStore,
                offlineMailCache = offlineMailCache,
                onRequestNotifications = ::requestEmailNotifications,
                notificationMessageTarget = notificationMessageTarget.value,
                onNotificationMessageHandled = ::clearNotificationMessageTarget
            )
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationMessageTarget.value = targetFrom(intent)
    }

    private fun targetFrom(intent: android.content.Intent): NotificationMessageTarget? {
        if (!intent.hasExtra(EmailNotificationIntent.EXTRA_MESSAGE_UID)) return null
        val uid = intent.getLongExtra(EmailNotificationIntent.EXTRA_MESSAGE_UID, -1L)
        if (uid < 0L) return null
        return NotificationMessageTarget(
            accountEmail = intent.getStringExtra(EmailNotificationIntent.EXTRA_ACCOUNT_EMAIL).orEmpty(),
            uid = uid,
            subject = intent.getStringExtra(EmailNotificationIntent.EXTRA_MESSAGE_SUBJECT).orEmpty(),
            senderName = intent.getStringExtra(EmailNotificationIntent.EXTRA_MESSAGE_SENDER_NAME).orEmpty(),
            senderEmail = intent.getStringExtra(EmailNotificationIntent.EXTRA_MESSAGE_SENDER_EMAIL).orEmpty()
        )
    }

    private fun clearNotificationMessageTarget() {
        notificationMessageTarget.value = null
        intent?.let { currentIntent ->
            currentIntent.removeExtra(EmailNotificationIntent.EXTRA_ACCOUNT_EMAIL)
            currentIntent.removeExtra(EmailNotificationIntent.EXTRA_MESSAGE_UID)
            currentIntent.removeExtra(EmailNotificationIntent.EXTRA_MESSAGE_SUBJECT)
            currentIntent.removeExtra(EmailNotificationIntent.EXTRA_MESSAGE_SENDER_NAME)
            currentIntent.removeExtra(EmailNotificationIntent.EXTRA_MESSAGE_SENDER_EMAIL)
            setIntent(currentIntent)
        }
    }

    private fun requestEmailNotifications() {
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            EmailNotificationScheduler.schedule(this)
            return
        }

        if (notificationPreferences.getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, false)) {
            EmailNotificationScheduler.cancel(this)
            return
        }
        notificationPreferences.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, true).apply()
        AlertDialog.Builder(this)
            .setTitle("Notificações de e-mail")
            .setMessage(
                "O app consulta novos e-mails periodicamente (a cada 15 minutos, no mínimo). " +
                    "O Android pode atrasar a consulta para economizar bateria. Quer ativar as notificações?"
            )
            .setPositiveButton("Continuar") { _, _ ->
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            .setNegativeButton("Agora não", null)
            .show()
    }

    private companion object {
        const val KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
    }
}
