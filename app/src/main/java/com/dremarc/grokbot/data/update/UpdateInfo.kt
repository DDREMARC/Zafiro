package com.dremarc.grokbot.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI

/** The newest Zafiro release published on GitHub. */
data class ReleaseInfo(
    val version: String,
    val apkUrl: String,
    val apkSize: Long,
    val notes: String,
)

/** Pure helpers for the in-app updater (no Android types, unit tested). */
object UpdateInfo {

    const val OWNER = "DDREMARC"
    const val REPO = "Zafiro"
    const val LATEST_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /**
     * Compares versions like "1.10.0" and "v1.9.2". Returns >0 when [a] is newer.
     * Missing parts count as 0 and anything after a '-' (pre-release tag) is ignored.
     */
    fun compare(a: String, b: String): Int {
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore(' ')
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /**
     * Reads GitHub's "latest release" JSON. Returns null when it has no APK asset, or when
     * the APK link does not point to this repository's own release downloads.
     */
    fun parseLatest(json: String): ReleaseInfo? {
        val root = runCatching { Json.parseToJsonElement(json) as JsonObject }.getOrNull() ?: return null
        if (root.bool("draft") == true || root.bool("prerelease") == true) return null
        val tag = root.str("tag_name") ?: return null
        val assets = root["assets"] as? JsonArray ?: return null
        val apk = assets.mapNotNull { it as? JsonObject }
            .firstOrNull { it.str("name")?.endsWith(".apk", ignoreCase = true) == true }
            ?: return null
        val url = apk.str("browser_download_url") ?: return null
        if (!isTrustedDownload(url)) return null
        return ReleaseInfo(
            version = tag.removePrefix("v"),
            apkUrl = url,
            apkSize = apk.str("size")?.toLongOrNull() ?: -1L,
            notes = root.str("body").orEmpty().trim(),
        )
    }

    /** Only https://github.com/DDREMARC/Zafiro/releases/download/... is accepted. */
    fun isTrustedDownload(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme != "https" || uri.host != "github.com") return false
        return uri.path.startsWith("/$OWNER/$REPO/releases/download/", ignoreCase = true)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(key: String): Boolean? = str(key)?.toBooleanStrictOrNull()
}
