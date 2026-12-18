package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object AppUpdateChecker {

    private const val TAG = "AppUpdateChecker"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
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
                    fromBetaChannel = betaRelease.isPrerelease || true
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
            val request = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Fetch failed ($url) HTTP ${response.code}")
                    return null
                }
                val body = response.body?.string()?.trim()
                if (body.isNullOrEmpty()) {
                    Log.w(TAG, "Empty response body from $url")
                    return null
                }
                val parsed = versionAdapter.fromJson(body)
                if (parsed == null || parsed.latestVersionCode <= 0) {
                    Log.w(TAG, "Invalid version JSON payload from $url")
                    return null
                }
                parsed
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching $url: ${e.message}")
            null
        }
    }

    fun openReleaseDownload(context: Context, rawApkUrl: String) {
        val candidate = rawApkUrl.trim()
        val safeUrl = when {
            candidate.startsWith("https://", ignoreCase = true) -> candidate
            AppUpdateConfig.isConfigured -> AppUpdateConfig.releasesFallbackUrl
            else -> ""
        }
        if (safeUrl.isEmpty()) {
            Toast.makeText(
                context,
                "Release URL is not configured yet.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Could not open release URL: $safeUrl", e)
            Toast.makeText(
                context,
                "No browser found to open update link.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
