package com.dremarc.grokbot.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Checks GitHub for a newer Zafiro, downloads its APK and hands it to Android's installer.
 * Android always shows its own confirmation screen; the app never installs silently.
 */
class AppUpdater(
    context: Context,
    private val client: OkHttpClient,
    private val currentVersion: String,
) {
    private val app = context.applicationContext

    sealed interface Check {
        data object UpToDate : Check
        data class Available(val release: ReleaseInfo) : Check
        data class Failed(val message: String) : Check
    }

    suspend fun check(): Check = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(UpdateInfo.LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> Check.Failed("Todavía no hay versiones publicadas en GitHub.")
                    !response.isSuccessful -> Check.Failed("GitHub respondió con un error (${response.code}).")
                    else -> {
                        val release = UpdateInfo.parseLatest(response.body?.string().orEmpty())
                            ?: return@use Check.Failed("La última versión de GitHub no trae un APK de Zafiro.")
                        if (UpdateInfo.compare(release.version, currentVersion) > 0) {
                            Check.Available(release)
                        } else {
                            Check.UpToDate
                        }
                    }
                }
            }
        } catch (e: IOException) {
            Check.Failed("Sin conexión. Inténtalo de nuevo.")
        }
    }

    /** Downloads the APK into the app's cache, reporting progress from 0 to 1. */
    suspend fun download(release: ReleaseInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        require(UpdateInfo.isTrustedDownload(release.apkUrl)) { "Enlace de descarga no confiable" }
        val dir = File(app.cacheDir, UPDATES_DIR).apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }
        val target = File(dir, "Z4firo-${release.version}.apk")
        val partial = File(dir, target.name + ".part")
        client.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("La descarga falló (${response.code})")
            val body = response.body ?: throw IOException("Descarga vacía")
            val total = body.contentLength().takeIf { it > 0 } ?: release.apkSize
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        if (!partial.renameTo(target)) throw IOException("No se pudo guardar el APK")
        target
    }

    /** True when the user allowed Zafiro to install apps ("instalar apps desconocidas"). */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || app.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows Zafiro to install apps. */
    fun openInstallPermissionSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }

    /** Opens Android's installer for [apk]; the user confirms there. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }

    private companion object {
        const val UPDATES_DIR = "updates"
    }
}
