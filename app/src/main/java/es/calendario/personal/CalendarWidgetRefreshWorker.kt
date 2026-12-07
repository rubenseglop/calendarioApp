package es.calendario.personal

import android.content.Context
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Keeps home-screen widgets in sync with Android's calendar and contacts providers.
 *
 * A content-triggered one-time job re-arms itself after each provider change.
 * A separate periodic job is a fallback for providers/launchers that miss a
 * notification or defer a content-triggered job.
 */
class CalendarWidgetRefreshWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        return try {
            WidgetUpdater.refresh(applicationContext)
            if (inputData.getBoolean(KEY_WATCH_CHANGES, false)) {
                enqueueContentWatcher(applicationContext)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK = "calendar-widget-periodic-refresh"
        private const val CONTENT_WORK = "calendar-widget-content-refresh"
        private const val KEY_WATCH_CHANGES = "watch_provider_changes"

        fun ensureScheduled(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)

            val periodic = PeriodicWorkRequestBuilder<CalendarWidgetRefreshWorker>(
                15, TimeUnit.MINUTES
            ).build()
            manager.enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )

            enqueueContentWatcher(context.applicationContext)
        }

        private fun enqueueContentWatcher(context: Context) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                .addContentUriTrigger(ContactsContract.Contacts.CONTENT_URI, true)
                .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(30, TimeUnit.SECONDS)
                .build()

            val request = OneTimeWorkRequestBuilder<CalendarWidgetRefreshWorker>()
                .setConstraints(constraints)
                .setInputData(Data.Builder().putBoolean(KEY_WATCH_CHANGES, true).build())
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                CONTENT_WORK,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
