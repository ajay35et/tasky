package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed class ApkDownloadResult {
    data class Success(val apkFile: File) : ApkDownloadResult()
    data class Error(val message: String) : ApkDownloadResult()
    data object Cancelled : ApkDownloadResult()
}

object AppUpdateChecker {

    private const val TAG = "AppUpdateChecker"
    private const val UPDATE_APK_FILE_NAME = "tasky-update.apk"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val versionAdapter by lazy {
        moshi.adapter(GitHubReleaseVersion::class.java)
    }

    suspend fun checkForUpdate(isBetaTester: Boolean): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!AppUpdateConfig.isConfigured) {
            Log.d(TAG, "GitHub repository placeholders not configured yet.")
            return@withContext UpdateCheckResult.NotConfigured
        }

        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME

        try {
            var chosenRelease: GitHubReleaseVersion? = null
            var fromBetaChannel = false

            if (isBetaTester) {
                val betaRelease = fetchVersionJson(AppUpdateConfig.betaVersionUrl)
                if (betaRelease != null && betaRelease.latestVersionCode > currentCode) {
                    chosenRelease = betaRelease
                    fromBetaChannel = true
                } else {
                    // Fallback to version.json if version_beta.json is missing, fails, or is older/equal
                    val stableRelease = fetchVersionJson(AppUpdateConfig.stableVersionUrl)
                    if (stableRelease != null) {
                        chosenRelease = stableRelease
                        fromBetaChannel = stableRelease.isPrerelease
                    } else if (betaRelease != null) {
                        chosenRelease = betaRelease
                        fromBetaChannel = true
                    }
                }
            } else {
                chosenRelease = fetchVersionJson(AppUpdateConfig.stableVersionUrl)
                fromBetaChannel = chosenRelease?.isPrerelease == true
            }

            if (chosenRelease == null) {
                return@withContext UpdateCheckResult.Error(
                    "Unable to reach GitHub release metadata. Check your internet connection."
                )
            }

            if (chosenRelease.latestVersionCode > currentCode) {
                Log.d(
                    TAG,
                    "Update available: v${chosenRelease.latestVersionName} (${chosenRelease.latestVersionCode}) > $currentCode (beta=$fromBetaChannel)"
                )
                UpdateCheckResult.UpdateAvailable(
                    release = chosenRelease,
                    fromBetaChannel = fromBetaChannel
                )
            } else {
                Log.d(TAG, "App is up to date ($currentName / $currentCode)")
                UpdateCheckResult.UpToDate(
                    currentVersionCode = currentCode,
                    currentVersionName = currentName,
                    checkedBetaChannel = isBetaTester
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed", e)
            UpdateCheckResult.Error(e.localizedMessage ?: "Failed to check for updates")
        }
    }

    private fun fetchVersionJson(url: String): GitHubReleaseVersion? {
        return try {
            val separator = if (url.contains("?")) "&" else "?"
            val cacheBustedUrl = "$url${separator}t=${System.currentTimeMillis()}"
            val request = Request.Builder()
                .url(cacheBustedUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Fetch failed ($cacheBustedUrl) HTTP ${response.code}")
                    return null
                }
                val body = response.body?.string()?.trim()
                if (body.isNullOrEmpty()) {
                    Log.w(TAG, "Empty response body from $cacheBustedUrl")
                    return null
                }
                val parsed = versionAdapter.fromJson(body)
                if (parsed == null || parsed.latestVersionCode <= 0) {
                    Log.w(TAG, "Invalid version JSON payload from $cacheBustedUrl")
                    return null
                }
                parsed
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching $url: ${e.message}")
            null
        }
    }

    suspend fun fetchRemoteApkSizeBytes(rawApkUrl: String): Long = withContext(Dispatchers.IO) {
        val apkUrl = rawApkUrl.trim()
        if (!apkUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext -1L
        }
        return@withContext try {
            val request = Request.Builder()
                .url(apkUrl)
                .head()
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()
            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) -1L else response.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not fetch APK size: ${e.message}")
            -1L
        }
    }

    fun getUpdateApkFile(context: Context): File {
        val externalDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val dir = if (externalDownloads != null) {
            externalDownloads
        } else {
            File(context.cacheDir, "updates")
        }
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, UPDATE_APK_FILE_NAME)
    }

    suspend fun downloadApk(
        context: Context,
        rawApkUrl: String,
        onCallCreated: (Call) -> Unit = {},
        onProgress: (progressPercent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        val apkUrl = rawApkUrl.trim()
        if (!apkUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext ApkDownloadResult.Error(
                "Invalid APK download URL. Expected an HTTPS link."
            )
        }

        val targetFile = getUpdateApkFile(context)
        val tempFile = File(targetFile.parentFile, "$UPDATE_APK_FILE_NAME.part")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        var call: Call? = null
        try {
            val request = Request.Builder()
                .url(apkUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                .build()

            call = downloadClient.newCall(request)
            onCallCreated(call)

            call.execute().use { response ->
                if (!response.isSuccessful) {
                    tempFile.delete()
                    return@withContext ApkDownloadResult.Error(
                        "Download failed (HTTP ${response.code}). Please try again."
                    )
                }

                val body = response.body ?: run {
                    tempFile.delete()
                    return@withContext ApkDownloadResult.Error("Server returned an empty APK file.")
                }

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportedTime = 0L
                var lastReportedPercent = -2

                withContext(Dispatchers.Main) {
                    onProgress(if (totalBytes > 0L) 0 else -1, 0L, totalBytes)
                }

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }

                            val shouldReport = (now - lastReportedTime >= 90L) ||
                                (percent != lastReportedPercent && percent == 100)
                            if (shouldReport) {
                                lastReportedTime = now
                                lastReportedPercent = percent
                                val snapBytes = downloadedBytes
                                withContext(Dispatchers.Main) {
                                    onProgress(percent, snapBytes, totalBytes)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (!tempFile.exists() || tempFile.length() <= 0L) {
                    tempFile.delete()
                    return@withContext ApkDownloadResult.Error("Downloaded file is empty or incomplete.")
                }

                if (targetFile.exists()) {
                    targetFile.delete()
                }
                val moved = tempFile.renameTo(targetFile)
                val finalFile = if (moved) {
                    targetFile
                } else {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    targetFile
                }

                val finalSize = finalFile.length()
                withContext(Dispatchers.Main) {
                    onProgress(100, finalSize, if (totalBytes > 0L) totalBytes else finalSize)
                }

                Log.d(TAG, "APK downloaded successfully to ${finalFile.absolutePath} ($finalSize bytes)")
                ApkDownloadResult.Success(finalFile)
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            Log.d(TAG, "APK download cancelled")
            ApkDownloadResult.Cancelled
        } catch (e: Exception) {
            tempFile.delete()
            if (call?.isCanceled() == true) {
                Log.d(TAG, "APK download cancelled via OkHttp Call")
                ApkDownloadResult.Cancelled
            } else {
                Log.e(TAG, "APK download error", e)
                ApkDownloadResult.Error(e.localizedMessage ?: "Failed to download update.")
            }
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallUnknownAppsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun launchApkInstall(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            Toast.makeText(context, "Update file not found. Please download again.", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch APK installer", e)
            Toast.makeText(
                context,
                "Could not open package installer: ${e.localizedMessage ?: "unknown error"}",
                Toast.LENGTH_LONG
            ).show()
            false
        }
    }
}
