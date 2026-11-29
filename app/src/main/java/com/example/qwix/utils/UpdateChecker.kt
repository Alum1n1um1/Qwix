package com.example.qwix.utils

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Vérifie au lancement s'il existe une version plus récente de l'app, publiée en
 * GitHub Release (tag `vX.Y`) avec l'APK en pièce jointe. Aucune donnée n'est envoyée :
 * c'est une simple lecture de l'API publique de GitHub.
 */
object UpdateChecker {
    const val REPO = "Alum1n1um1/Qwix"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

    data class Update(val version: String, val downloadUrl: String)

    fun installedVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "0"

    /** La release la plus récente si elle est plus récente que [current], sinon null (ou hors ligne). */
    suspend fun check(current: String): Update? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = json.getString("tag_name")
                if (!isNewer(tag, current)) return@runCatching null
                val assets = json.optJSONArray("assets")
                val apkUrl = (0 until (assets?.length() ?: 0))
                    .map { assets!!.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") }
                    ?.optString("browser_download_url")
                Update(tag.removePrefix("v"), apkUrl ?: json.getString("html_url"))
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** Compare des versions "v1.2.3" / "1.2" numéro par numéro. */
    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val r = parts(remote)
        val c = parts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val d = r.getOrElse(i) { 0 } - c.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
