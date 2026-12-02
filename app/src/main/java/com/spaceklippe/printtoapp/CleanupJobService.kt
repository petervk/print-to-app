package com.spaceklippe.printtoapp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Periodic cleanup (FR-16): deletes PDFs that have passed the retention period, even if no
 * further print arrives and the app is never opened. Runs only while the cache has files.
 *
 * Not persisted across reboots, by design: that would need RECEIVE_BOOT_COMPLETED. After a
 * restart, files wait for the next print or app open, which both call [sync].
 */
class CleanupJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        // onStartJob runs on the main thread; do the file work off it.
        Thread {
            PrintFiles.deleteExpired(this)
            jobFinished(params, false)
            // Cancels the job if the cache is now empty.
            sync(this)
        }.start()
        return true
    }

    // Cleanup is idempotent and the next period runs it again; no need to retry.
    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 1

        /**
         * Brings the scheduled job in line with the cache: scheduled while any PDF is stored,
         * cancelled when the cache is empty. Leaves an existing job alone if its interval already
         * matches the retention setting, so repeated prints don't keep pushing the next run back.
         */
        fun sync(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!PrintFiles.hasFiles(context)) {
                scheduler.cancel(JOB_ID)
                return
            }
            val interval = Settings.retention(context).checkIntervalMs
            val pending = scheduler.getPendingJob(JOB_ID)
            if (pending != null && pending.isPeriodic && pending.intervalMillis == interval) return

            val job = JobInfo.Builder(JOB_ID, ComponentName(context, CleanupJobService::class.java))
                .setPeriodic(interval)
                .build()
            scheduler.schedule(job)
        }
    }
}
