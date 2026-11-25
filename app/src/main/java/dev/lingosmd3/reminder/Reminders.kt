package dev.lingosmd3.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lingosmd3.LingosApp
import dev.lingosmd3.MainActivity
import dev.lingosmd3.R
import dev.lingosmd3.data.DashboardPage
import dev.lingosmd3.data.LingosException
import dev.lingosmd3.data.NotAuthenticatedException
import dev.lingosmd3.polish
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** Czysta logika przypomnień – bez Androida, więc w pełni testowalna jednostkowo. */
object ReminderLogic {
    sealed interface Decision {
        /** Dziś była już lekcja – nie przeszkadzamy. */
        data object Skip : Decision
        data class Notify(val toReview: Int) : Decision
    }

    private val DAY_TITLE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun decide(page: DashboardPage, today: LocalDate): Decision {
        val lessonsToday = page.dashboard.activity.week.weeks.flatten()
            .firstOrNull { it.title == today.format(DAY_TITLE) }?.lessons ?: 0
        return if (lessonsToday > 0) Decision.Skip else Decision.Notify(page.dashboard.counts.toRemind)
    }

    /** Czas do najbliższego wystąpienia HH:mm (jeśli dziś już minęło – jutro). */
    fun initialDelay(now: LocalDateTime, hour: Int, minute: Int): Duration {
        var next = now.toLocalDate().atTime(hour, minute)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }
}

object ReminderScheduler {
    const val WORK_NAME = "lesson_reminder"

    fun schedule(context: Context, hour: Int, minute: Int, now: LocalDateTime = LocalDateTime.now()) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(ReminderLogic.initialDelay(now, hour, minute).toMillis(), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

object ReminderNotifier {
    const val CHANNEL_ID = "lesson_reminders"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val ctx = context.polish()
        val channel = NotificationChannel(CHANNEL_ID, ctx.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = ctx.getString(R.string.reminder_channel_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** @return false, gdy powiadomienia są wyłączone/zablokowane (brak zgody). */
    @SuppressLint("MissingPermission") // zgodę sprawdzamy przez areNotificationsEnabled()
    fun show(context: Context, toReview: Int): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        ensureChannel(context)
        val ctx = context.polish()
        val text = if (toReview > 0)
            ctx.getString(R.string.reminder_text_review, ctx.resources.getQuantityString(R.plurals.plural_words, toReview, toReview))
        else ctx.getString(R.string.reminder_text_generic)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.reminder_title))
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as LingosApp).container
        if (!container.hasSavedLogin || !container.reminderEnabled) return Result.success()
        return try {
            when (val d = ReminderLogic.decide(container.api.dashboard(), LocalDate.now())) {
                ReminderLogic.Decision.Skip -> Unit
                is ReminderLogic.Decision.Notify -> ReminderNotifier.show(applicationContext, d.toReview)
            }
            Result.success()
        } catch (_: NotAuthenticatedException) {
            Result.success() // hasło zmienione – bez sesji nie ma czego przypominać
        } catch (_: LingosException) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
