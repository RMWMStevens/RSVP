package dev.roelstevens.rsvp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

private const val JOB_ID = 1

/** The display size a person picked: Android has no public name for it. */
private const val DENSITY_SETTING = "display_density_forced"

/** How long after the last change the job runs, so that a slider's steps draw once. */
private const val DELAY_MILLIS = 1_000L

/**
 * Redraws the widgets after a new text or display size, which the drawing depends on and Android tells no
 * receiver in the manifest about. A job that waits for the two settings does it, also when RSVP's process
 * is gone. It does not survive a restart: the drawing after the restart sets it again.
 */
class TextSizeJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        CalendarWidgetProvider.redrawLater(this) { widgets ->
            // A job runs once. Scheduling it again ends this run and keeps a change that came in meanwhile:
            // jobFinished first would lose that
            if (widgets) schedule(this) else jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        /** Waits for the next change, unless it waits already. */
        fun waitForChange(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) == null) schedule(context)
        }

        private fun schedule(context: Context) {
            val settings = listOf(
                Settings.System.getUriFor(Settings.System.FONT_SCALE),
                Settings.Secure.getUriFor(DENSITY_SETTING),
            )
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, TextSizeJob::class.java))
                .setTriggerContentUpdateDelay(DELAY_MILLIS)
            settings.forEach { job.addTriggerContentUri(JobInfo.TriggerContentUri(it, 0)) }
            context.getSystemService(JobScheduler::class.java).schedule(job.build())
        }
    }
}
