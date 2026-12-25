package id.rak.app.data.files

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import id.rak.app.RakApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Removes what waited 30 days in the Trash, also when the app is not opened. */
class TrashCleanupJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            (application as RakApp).container.trash.cleanUp()
            jobFinished(params, false)
        }
        return true
    }

    /** What has started finishes on its own; the rest waits for tomorrow. */
    override fun onStopJob(params: JobParameters) = false

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 1
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, TrashCleanupJob::class.java))
                    .setPeriodic(DAY_MILLIS).setRequiresBatteryNotLow(true).build(),
            )
        }
    }
}
