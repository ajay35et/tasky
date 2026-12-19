package com.example.data.update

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
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.data.preference.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object AppUpdateNotificationHelper {

    const val CHANNEL_ID = "tasky_app_updates"
    const val CHANNEL_NAME = "App Updates"
    const val NOTIFICATION_ID = 94001
    const val EXTRA_OPEN_UPDATE_CHECK = "extra_open_update_check"
    const val EXTRA_RELEASE_VERSION_CODE = "extra_release_version_code"
    const val EXTRA_RELEASE_VERSION_NAME = "extra_release_version_name"
    const val EXTRA_RELEASE_APK_URL = "extra_release_apk_url"
    const val EXTRA_RELEASE_CHANGELOG = "extra_release_changelog"
    const val EXTRA_RELEASE_FORCE_UPDATE = "extra_release_force_update"
    const val EXTRA_RELEASE_IS_PRERELEASE = "extra_release_is_prerelease"
    const val EXTRA_RELEASE_IS_BETA_CHANNEL = "extra_release_is_beta_channel"

    fun extractReleaseFromIntent(intent: Intent?): Pair<GitHubReleaseVersion, Boolean>? {
        if (intent == null) return null
        val versionCode = intent.getIntExtra(EXTRA_RELEASE_VERSION_CODE, 0)
        val versionName = intent.getStringExtra(EXTRA_RELEASE_VERSION_NAME).orEmpty()
        if (versionCode <= 0 || versionName.isBlank()) return null
        val release = GitHubReleaseVersion(
            latestVersionCode = versionCode,
            latestVersionName = versionName,
            apkUrl = intent.getStringExtra(EXTRA_RELEASE_APK_URL).orEmpty(),
            changelog = intent.getStringExtra(EXTRA_RELEASE_CHANGELOG).orEmpty(),
            forceUpdate = intent.getBooleanExtra(EXTRA_RELEASE_FORCE_UPDATE, false),
            isPrerelease = intent.getBooleanExtra(EXTRA_RELEASE_IS_PRERELEASE, false)
        )
        val isBeta = intent.getBooleanExtra(EXTRA_RELEASE_IS_BETA_CHANNEL, release.isPrerelease)
        return release to isBeta
    }

    fun showUpdateAvailableNotification(
        context: Context,
        release: GitHubReleaseVersion,
        isBeta: Boolean
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when a new Tasky release is published on GitHub"
            }
            nm.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_CHECK, true)
            putExtra(EXTRA_RELEASE_VERSION_CODE, release.latestVersionCode)
            putExtra(EXTRA_RELEASE_VERSION_NAME, release.latestVersionName)
            putExtra(EXTRA_RELEASE_APK_URL, release.apkUrl)
            putExtra(EXTRA_RELEASE_CHANGELOG, release.changelog)
            putExtra(EXTRA_RELEASE_FORCE_UPDATE, release.forceUpdate)
            putExtra(EXTRA_RELEASE_IS_PRERELEASE, release.isPrerelease)
            putExtra(EXTRA_RELEASE_IS_BETA_CHANNEL, isBeta)
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelLabel = if (isBeta || release.isPrerelease) " (Beta)" else ""
        val title = "Tasky v${release.latestVersionName}$channelLabel available"
        val body = release.changelog.trim().ifEmpty {
            "A new version of Tasky is ready on GitHub Releases."
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(0xFFFFD642.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.stat_sys_download,
                "Update now",
                openAppPendingIntent
            )

        nm.notify(NOTIFICATION_ID, builder.build())
    }
}

object AppUpdateScheduler {
    private const val TAG = "AppUpdateScheduler"
    private const val JOB_ID = 7701
    private const val TWELVE_HOURS_MS = 12 * 60 * 60 * 1000L

    fun schedulePeriodicCheck(context: Context) {
        if (!AppUpdateConfig.isConfigured) {
            Log.d(TAG, "Skipping periodic update job until GitHub repo is configured.")
            return
        }
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val existing = scheduler.getPendingJob(JOB_ID)
        if (existing != null) return

        val component = ComponentName(context, AppUpdateJobService::class.java)
        val job = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TWELVE_HOURS_MS)
            .setPersisted(true)
            .build()

        val result = scheduler.schedule(job)
        Log.d(TAG, "Scheduled periodic GitHub update check job result=$result")
    }

    fun cancelPeriodicCheck(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        scheduler.cancel(JOB_ID)
        Log.d(TAG, "Cancelled periodic GitHub update check job")
    }
}

class AppUpdateJobService : JobService() {

    companion object {
        private const val TAG = "AppUpdateJobService"
    }

    private var jobScope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        jobScope?.launch {
            try {
                val dataStore = SettingsDataStore(applicationContext)
                val notificationsEnabled = dataStore.autoUpdateNotificationsFlow.first()
                if (!notificationsEnabled) {
                    Log.d(TAG, "Auto-update notifications disabled; skipping check")
                    jobFinished(params, false)
                    return@launch
                }

                val isBeta = dataStore.betaTesterFlow.first()
                val lastNotifiedCode = dataStore.lastNotifiedVersionCodeFlow.first()
                val result = AppUpdateChecker.checkForUpdate(isBetaTester = isBeta)
                dataStore.setLastUpdateCheckTime(System.currentTimeMillis())

                if (result is UpdateCheckResult.UpdateAvailable) {
                    val release = result.release
                    if (release.latestVersionCode > lastNotifiedCode) {
                        AppUpdateNotificationHelper.showUpdateAvailableNotification(
                            context = applicationContext,
                            release = release,
                            isBeta = result.fromBetaChannel
                        )
                        dataStore.setLastNotifiedVersionCode(release.latestVersionCode)
                        Log.d(TAG, "Posted background update notification for v${release.latestVersionName}")
                    }
                }
                jobFinished(params, false)
            } catch (e: Exception) {
                Log.e(TAG, "Background update job failed", e)
                jobFinished(params, true)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        jobScope?.cancel()
        jobScope = null
        return true
    }
}
