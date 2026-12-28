package com.uerjmail.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.uerjmail.MainActivity
import com.uerjmail.R
import com.uerjmail.data.remote.HttpClientFactory
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.data.session.AndroidLoginSessionStore
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.MailFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Periodically checks SOGo for newly unread messages without a separate push server. */
class EmailNotificationJobService : JobService() {
    private var taskScope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        Log.i(TAG, "job started id=${params.jobId}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        taskScope = scope
        scope.launch {
            var shouldFinishJob = true
            try {
                checkForNewUnreadMessages()
            } catch (_: CancellationException) {
                // Android may stop this job when resources are constrained.
                shouldFinishJob = false
                Log.i(TAG, "job cancelled id=${params.jobId}")
            } catch (exception: Exception) {
                // A network or SOGo error is retried on the next scheduled run.
                Log.e(TAG, "job failed exceptionClass=${exception.javaClass.simpleName}")
            } finally {
                if (shouldFinishJob && currentCoroutineContext().isActive) {
                    jobFinished(params, false)
                    Log.i(TAG, "job completed id=${params.jobId}")
                }
                if (taskScope === scope) taskScope = null
                scope.cancel()
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Log.i(TAG, "job stopped id=${params.jobId} retry=true")
        taskScope?.cancel()
        taskScope = null
        return true
    }

    private suspend fun checkForNewUnreadMessages() {
        val notificationPermitted = canPostNotifications()
        Log.i(TAG, "notifications permitted=$notificationPermitted")
        if (!notificationPermitted) {
            EmailNotificationScheduler.cancel(this)
            return
        }

        val sessionStore = AndroidLoginSessionStore(applicationContext)
        val session = sessionStore.loadSession()
        Log.i(TAG, "account session present=${session != null}")
        if (session == null) return
        val client = HttpClientFactory.create(sessionStore.cookiesStorage)
        try {
            val inboxResult = SOGoMailService(client)
                .getFolder(session.email, MailFolder.Inbox)
            val inbox = inboxResult.getOrElse { failure ->
                Log.w(TAG, "inbox fetch failed exceptionClass=${failure.javaClass.simpleName}")
                return
            }
            val currentMessages = inbox.messages
            Log.i(
                TAG,
                "inbox fetch succeeded rowCount=${currentMessages.size} " +
                    "serverUidCount=${inbox.uids.size} threaded=${inbox.threaded}"
            )

            val knownUids = sessionStore.loadKnownInboxMessageUids()
            if (knownUids == null) {
                sessionStore.saveKnownInboxMessageUids(currentMessages.map(EmailMessage::uid))
                Log.i(
                    TAG,
                    "uid baseline initialized rowCount=${currentMessages.size} " +
                        "knownUidCount=0 newUnreadUidCount=0 notificationPostCount=0"
                )
                return
            }

            val knownUidSet = knownUids.toSet()
            val newMessages = currentMessages.filter { it.uid !in knownUidSet && !it.isRead }
            Log.i(
                TAG,
                "uid comparison rowCount=${currentMessages.size} knownUidCount=${knownUidSet.size} " +
                    "newUnreadUidCount=${newMessages.size} notificationsPermitted=$notificationPermitted"
            )
            var notificationPostCount = 0
            newMessages.forEach { message ->
                if (canPostNotifications()) {
                    postUnreadNotification(message, session.email)
                    notificationPostCount++
                }
            }
            sessionStore.saveKnownInboxMessageUids(currentMessages.map(EmailMessage::uid))
            Log.i(TAG, "notification post count=$notificationPostCount")
        } finally {
            client.close()
        }
    }

    private fun canPostNotifications(): Boolean {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26 &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
        ) return false
        return Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun postUnreadNotification(message: EmailMessage, accountEmail: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Novos e-mails",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Avisos de novas mensagens n?o lidas"
                    enableVibration(true)
                }
            )
        }

        val openApp = PendingIntent.getActivity(
            this,
            message.uid.hashCode(),
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EmailNotificationIntent.EXTRA_ACCOUNT_EMAIL, accountEmail)
                putExtra(EmailNotificationIntent.EXTRA_MESSAGE_UID, message.uid)
                putExtra(EmailNotificationIntent.EXTRA_MESSAGE_SUBJECT, message.subject)
                putExtra(
                    EmailNotificationIntent.EXTRA_MESSAGE_SENDER_NAME,
                    message.senders.firstOrNull()?.name.orEmpty()
                )
                putExtra(
                    EmailNotificationIntent.EXTRA_MESSAGE_SENDER_EMAIL,
                    message.senders.firstOrNull()?.email.orEmpty()
                )
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sender = message.senders.firstOrNull()?.let { address ->
            address.name?.takeIf(String::isNotBlank) ?: address.email
        }.orEmpty().ifBlank { "Novo e-mail" }
        val subject = message.subject.ifBlank { "(Sem assunto)" }
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        if (Build.VERSION.SDK_INT < 26) {
            builder.setPriority(Notification.PRIORITY_HIGH)
        }
        manager.notify(
            message.uid.hashCode(),
            builder
                .setSmallIcon(R.drawable.ic_notification_mail)
                .setCategory(Notification.CATEGORY_EMAIL)
                .setContentTitle(subject)
                .setContentText("De: $sender")
                .setStyle(Notification.BigTextStyle().bigText("De: $sender"))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
        )
        Log.i(TAG, "notification emitted=true")
    }

    private companion object {
        const val TAG = "UerjMailNotifyJob"
        const val CHANNEL_ID = "new_email_messages_v2"
    }
}

object EmailNotificationScheduler {
    private const val JOB_ID = 4100
    private const val MINIMUM_PERIOD_MILLIS = 15 * 60 * 1000L

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (scheduler.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(
            JOB_ID,
            ComponentName(context, EmailNotificationJobService::class.java)
        )
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setPeriodic(MINIMUM_PERIOD_MILLIS)
            .build()
        scheduler.schedule(job)
    }

    fun cancel(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        scheduler.cancel(JOB_ID)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
    }
}

object EmailNotificationIntent {
    const val EXTRA_ACCOUNT_EMAIL = "com.uerjmail.extra.NOTIFICATION_ACCOUNT_EMAIL"
    const val EXTRA_MESSAGE_UID = "com.uerjmail.extra.NOTIFICATION_MESSAGE_UID"
    const val EXTRA_MESSAGE_SUBJECT = "com.uerjmail.extra.NOTIFICATION_MESSAGE_SUBJECT"
    const val EXTRA_MESSAGE_SENDER_NAME = "com.uerjmail.extra.NOTIFICATION_MESSAGE_SENDER_NAME"
    const val EXTRA_MESSAGE_SENDER_EMAIL = "com.uerjmail.extra.NOTIFICATION_MESSAGE_SENDER_EMAIL"
}
