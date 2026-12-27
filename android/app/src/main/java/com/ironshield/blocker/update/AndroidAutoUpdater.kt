package com.ironshield.blocker.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AndroidUpdateCheckResult(
    val success: Boolean,
    val updateAvailable: Boolean,
    val currentVersion: String,
    val latestVersion: String,
    val downloadUrl: String,
    val notes: String,
    val message: String
)

object AndroidAutoUpdater {
    const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/Ajajjsjss/iron-shield-blocker/main/version.json"

    // Short-lived in-memory allowance ONLY for installing an Iron Shield APK update
    // (never allows uninstalling, force-stopping, or disabling Device Admin!)
    @Volatile
    private var allowSelfUpdateUntilElapsedMs: Long = 0L

    fun markSelfUpdateInProgress() {
        allowSelfUpdateUntilElapsedMs = SystemClock.elapsedRealtime() + 120_000L
    }

    fun isSelfUpdateWindowActive(): Boolean {
        return SystemClock.elapsedRealtime() < allowSelfUpdateUntilElapsedMs
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            pi.versionName ?: "1.4.0"
        } catch (_: Exception) {
            "1.4.0"
        }
    }

    fun isNewerVersion(currentVer: String, remoteVer: String): Boolean {
        val cur = parseVersionParts(currentVer) ?: return false
        val rem = parseVersionParts(remoteVer) ?: return false
        for (i in 0 until 3) {
            if (rem[i] > cur[i]) return true
            if (rem[i] < cur[i]) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): IntArray? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(".")
        return try {
            intArrayOf(
                parts.getOrNull(0)?.toInt() ?: 0,
                parts.getOrNull(1)?.toInt() ?: 0,
                parts.getOrNull(2)?.toInt() ?: 0
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkForUpdate(context: Context): AndroidUpdateCheckResult =
        withContext(Dispatchers.IO) {
            val current = getCurrentVersionName(context)
            var conn: HttpURLConnection? = null
            try {
                val url = URL("$VERSION_JSON_URL?t=${System.currentTimeMillis() / 1000L}")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "IronShield-Android/$current")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext AndroidUpdateCheckResult(
                        success = false,
                        updateAvailable = false,
                        currentVersion = current,
                        latestVersion = current,
                        downloadUrl = "",
                        notes = "",
                        message = "Update-Prüfung fehlgeschlagen (HTTP $code)."
                    )
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val latest = json.optString("androidVersion", "").trim()
                val downloadUrl = json.optString("androidDownloadUrl", "").trim()
                val notes = json.optString("androidNotes", "").trim()

                if (latest.isEmpty() || downloadUrl.isEmpty()) {
                    return@withContext AndroidUpdateCheckResult(
                        success = false,
                        updateAvailable = false,
                        currentVersion = current,
                        latestVersion = current,
                        downloadUrl = "",
                        notes = "",
                        message = "Kein Android-Update in version.json gefunden."
                    )
                }

                val available = isNewerVersion(current, latest)
                val msg = if (available) {
                    "Neues Update verfügbar: v$latest (aktuell: v$current)"
                } else {
                    "Du hast bereits die neueste Version (v$current)."
                }

                AndroidUpdateCheckResult(
                    success = true,
                    updateAvailable = available,
                    currentVersion = current,
                    latestVersion = latest,
                    downloadUrl = downloadUrl,
                    notes = notes,
                    message = msg
                )
            } catch (e: Exception) {
                AndroidUpdateCheckResult(
                    success = false,
                    updateAvailable = false,
                    currentVersion = current,
                    latestVersion = current,
                    downloadUrl = "",
                    notes = "",
                    message = "Update-Prüfung fehlgeschlagen: ${e.message}"
                )
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.exists()) updatesDir.mkdirs()
        val targetFile = File(updatesDir, "Iron-Shield-update.apk")
        if (targetFile.exists()) targetFile.delete()

        var conn: HttpURLConnection? = null
        try {
            val url = URL(downloadUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "IronShield-Android/${getCurrentVersionName(context)}")
            }
            val total = conn.contentLengthLong
            var readTotal = 0L
            var lastPct = -1

            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0) {
                            val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (!isValidApkFile(targetFile)) {
                targetFile.delete()
                throw IllegalStateException("Die heruntergeladene Datei ist keine gültige APK.")
            }

            onProgress(100)
            targetFile
        } finally {
            conn?.disconnect()
        }
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 5_000_000L) return false
        return file.inputStream().use { ins ->
            val b0 = ins.read()
            val b1 = ins.read()
            b0 == 'P'.code && b1 == 'K'.code // APK is a ZIP archive starting with "PK"
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Allow ONLY the "Install unknown apps" permission screen while self-updating
            markSelfUpdateInProgress()
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        // Temporarily allow ONLY the update confirmation prompt in ShieldAccessibilityService
        markSelfUpdateInProgress()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
