package com.kurtflix.tv.screens

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Built-in updater: on start, asks GitHub for the newest Kurtflix release.
 * If it is newer than this app, offers to download and install it,
 * so the APK only has to be sideloaded once.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/lkurtovic/kurtflix/releases/latest"
    private var lastCheck = 0L
    private var dialogOpen = false
    private val http = OkHttpClient()

    private data class Release(val build: Int, val name: String, val apkUrl: String)

    fun check(activity: Activity, scope: LifecycleCoroutineScope) {
        // On start and whenever the app comes back to the front, at most every 10 minutes
        // (Android TV keeps apps paused in the background instead of closing them).
        val now = System.currentTimeMillis()
        if (Build.FINGERPRINT == "robolectric" || dialogOpen || now - lastCheck < 10 * 60_000) return
        lastCheck = now
        scope.launch {
            val release = runCatching { fetchLatest() }.getOrNull() ?: return@launch
            val current = currentBuild(activity)
            if (release.build > current && !activity.isFinishing) offer(activity, scope, release)
        }
    }

    private fun currentBuild(activity: Activity): Int {
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    }

    private suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val json = Json.parseToJsonElement(resp.body!!.string()).jsonObject
            val tag = json["tag_name"]!!.jsonPrimitive.content            // "v0.1.21"
            val build = tag.substringAfterLast('.').toIntOrNull() ?: return@withContext null
            val asset = json["assets"]!!.jsonArray.map { it.jsonObject }
                .firstOrNull { it["name"]!!.jsonPrimitive.content == "Kurtflix.apk" }
                ?: return@withContext null
            Release(build, tag.removePrefix("v"), asset["browser_download_url"]!!.jsonPrimitive.content)
        }
    }

    private fun offer(activity: Activity, scope: LifecycleCoroutineScope, release: Release) {
        dialogOpen = true
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("New Kurtflix version ${release.name}")
            .setMessage("Download and install it now?")
            .setPositiveButton("Update") { _, _ -> download(activity, scope, release) }
            .setNegativeButton("Later", null)
            .setOnDismissListener { dialogOpen = false }
            .show()
            .getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
    }

    private fun download(activity: Activity, scope: LifecycleCoroutineScope, release: Release) {
        Toast.makeText(activity, "Downloading Kurtflix ${release.name}…", Toast.LENGTH_LONG).show()
        scope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(activity.cacheDir, "updates").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val out = File(dir, "Kurtflix-${release.name}.apk")
                    http.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        out.outputStream().use { resp.body!!.byteStream().copyTo(it) }
                    }
                    out
                }
            }.getOrElse {
                Toast.makeText(activity, "Update failed: ${it.message}", Toast.LENGTH_LONG).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", file)
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
