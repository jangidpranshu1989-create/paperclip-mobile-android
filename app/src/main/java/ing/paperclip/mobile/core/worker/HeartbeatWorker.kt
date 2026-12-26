package ing.paperclip.mobile.core.worker

import android.content.Context
import androidx.work.*
import ing.paperclip.mobile.PaperclipApp
import ing.paperclip.mobile.core.model.InvocationSource
import java.util.concurrent.TimeUnit

class RoutineHeartbeatWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? PaperclipApp ?: return Result.retry()
        val container = app.container
        val now = System.currentTimeMillis()
        val dueRoutines = container.db.dao().listActiveRoutines()
            .filter { (it.nextRunAt ?: 0L) <= now }

        for (routine in dueRoutines) {
            runCatching {
                val (_, issue) = container.engine.triggerRoutineTask(routine.companyId, routine.id)
                container.heartbeatEngine.wakeAgent(
                    companyId = routine.companyId,
                    agentId = routine.agentId,
                    issueId = issue.id,
                    source = InvocationSource.ROUTINE,
                )
            }
        }

        val scheduledAgents = container.db.dao().listScheduledAgents()
        for (agent in scheduledAgents) {
            val last = agent.lastHeartbeatAt ?: 0L
            val intervalMs = agent.heartbeatIntervalMinutes * 60_000L
            if (intervalMs > 0 && now - last >= intervalMs) {
                runCatching {
                    container.heartbeatEngine.wakeAgent(
                        companyId = agent.companyId,
                        agentId = agent.id,
                        source = InvocationSource.TIMER,
                    )
                }
            }
        }
        return Result.success()
    }
}

object BackgroundScheduler {
    private const val PERIODIC_WORK_NAME = "paperclip_mobile_heartbeat_tick"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<RoutineHeartbeatWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun triggerNow(context: Context) {
        val req = OneTimeWorkRequestBuilder<RoutineHeartbeatWorker>().build()
        WorkManager.getInstance(context).enqueue(req)
    }
}
