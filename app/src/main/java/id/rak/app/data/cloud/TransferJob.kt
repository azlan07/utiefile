package id.rak.app.data.cloud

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Wakes utiefile when the network is back for transfers that wait, even if Android has ended it since. They go on where they stopped. */
class TransferJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as RakApp).container
        if (!container.permissions.current().files) return false
        scope.launch {
            container.tidyUp().join() // this may be the first thing that happens in this process
            container.operations.operations.first { all -> all.none { it.spec.kind.isCloud && !it.phase.ended } }
            jobFinished(params, false)
        }
        return true
    }

    /** Out of time or out of network: again later. */
    override fun onStopJob(params: JobParameters) = true

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 2

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, TransferJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        }
    }
}
