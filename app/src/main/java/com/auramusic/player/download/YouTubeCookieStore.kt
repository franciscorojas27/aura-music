package com.auramusic.player.download

import android.content.Context
import android.webkit.CookieManager
import java.io.File

/**
 * Manages optional user-authenticated YouTube session cookies in private app storage
 * so age-restricted or login-gated tracks can be downloaded cleanly.
 */
object YouTubeCookieStore {

    private const val COOKIE_FILE_NAME = "yt_cookies.txt"

    private val authCookieNames = setOf(
        "SID",
        "HSID",
        "SSID",
        "APISID",
        "SAPISID",
        "__Secure-1PSID",
        "__Secure-3PSID",
        "LOGIN_INFO"
    )

    fun cookieFile(context: Context): File = File(context.filesDir, COOKIE_FILE_NAME)

    fun hasActiveSession(context: Context): Boolean {
        val file = cookieFile(context)
        if (!file.exists() || file.length() < 32L) return false
        val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
        return authCookieNames.any { name -> content.contains("\t$name\t") }
    }

    fun getCookiesFileIfValid(context: Context): File? {
        return if (hasActiveSession(context)) cookieFile(context) else null
    }

    /**
     * Exports cookies from Android WebView CookieManager into standard Netscape cookies.txt format.
     * Returns true if a valid signed-in YouTube session was detected and saved.
     */
    fun saveFromWebViewCookies(context: Context): Boolean {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        runCatching { manager.flush() }

        val domains = listOf(
            "https://www.youtube.com" to ".youtube.com",
            "https://music.youtube.com" to ".youtube.com",
            "https://youtube.com" to ".youtube.com",
            "https://accounts.google.com" to ".google.com"
        )

        val collected = linkedMapOf<Pair<String, String>, String>()
        for ((url, targetDomain) in domains) {
            val rawHeader = runCatching { manager.getCookie(url) }.getOrNull().orEmpty()
            if (rawHeader.isBlank()) continue
            rawHeader.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val name = trimmed.substring(0, eq).trim()
                    val value = trimmed.substring(eq + 1).trim()
                    if (name.isNotEmpty() && value.isNotEmpty()) {
                        collected[targetDomain to name] = value
                    }
                }
            }
        }

        val hasAuth = collected.keys.any { (_, name) -> name in authCookieNames }
        if (!hasAuth) return false

        val expirySec = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L
        val netscapeText = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Aura Music YouTube Session")
            collected.forEach { (domainAndName, value) ->
                val (domain, name) = domainAndName
                append(domain)
                append("\tTRUE\t/\tTRUE\t")
                append(expirySec)
                append('\t')
                append(name)
                append('\t')
                appendLine(value)
            }
        }

        return runCatching {
            cookieFile(context).writeText(netscapeText, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    fun clearSession(context: Context) {
        runCatching { cookieFile(context).delete() }
        runCatching {
            val manager = CookieManager.getInstance()
            manager.removeAllCookies(null)
            manager.flush()
        }
    }
}
