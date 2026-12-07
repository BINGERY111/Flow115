package com.flow115.app.data.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.flow115.app.BuildConfig
import com.flow115.app.Flow115App
import java.util.concurrent.TimeUnit

/**
 * 后台静默更新巡检 Worker：每 4 小时在有网时检查一次云端 latest.json，
 * 若有新版本且未推送过，则立即弹出系统通知栏提醒，点击直达应用内下载进度弹窗。
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? Flow115App ?: return Result.success()
        val container = app.container
        val manifestResult = container.updateManager.fetchRemoteManifest()
        val manifest = manifestResult.getOrNull() ?: return Result.success()

        if (manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
            val lastNotified = container.sessionStore.getLastNotifiedVersionCode()
            if (manifest.versionCode > lastNotified) {
                UpdateNotifier.showUpdateNotification(applicationContext, manifest)
                container.sessionStore.setLastNotifiedVersionCode(manifest.versionCode)
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "flow115_periodic_update_check"

        fun enqueuePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(4, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
