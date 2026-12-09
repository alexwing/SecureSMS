package com.icaria.securesms.links

import java.net.IDN
import java.net.URI

/** Análisis estático de un enlace antes de abrirlo. Kotlin puro: no hace ninguna petición. */
object LinkSafety {

    data class Report(
        val url: String,
        /** Dominio tal como lo resuelve el DNS (punycode). */
        val asciiHost: String,
        /** Dominio como se vería escrito (Unicode). */
        val unicodeHost: String,
        val https: Boolean,
        val warnings: List<Warning>,
    )

    /** Aviso sobre un enlace, sin texto: la capa de UI lo traduce al idioma del usuario. */
    sealed interface Warning {
        data object Http : Warning
        data class Punycode(val unicodeHost: String) : Warning
        data object MixedScripts : Warning
        data object IpAddress : Warning
        data object Shortener : Warning
        data class UserInfo(val host: String) : Warning
        data class Port(val port: Int) : Warning
        data class ManySubdomains(val host: String) : Warning
        data class SuspiciousTld(val tld: String) : Warning
    }

    private val SHORTENERS = setOf(
        "bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly", "cutt.ly",
        "rebrand.ly", "shorturl.at", "tiny.cc", "rb.gy", "s.id", "t.ly", "v.gd", "lnkd.in",
        "acortar.link", "bitly.ws", "short.io", "linktr.ee", "qrco.de", "urlz.fr",
    )

    /** Añade https:// si el enlace venía sin esquema ("example.com/x"). Devuelve null si no es web. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ';', ':', ')', ']', '!', '?')
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            "://" in lower -> null
            lower.startsWith("www.") || Regex("^[\\p{L}\\p{N}.-]+\\.[\\p{L}]{2,}([/:?#].*)?$").matches(trimmed) ->
                "https://$trimmed"
            else -> null
        }
    }

    fun analyze(raw: String): Report? {
        val url = normalize(raw) ?: return null
        val uri = runCatching { URI(toAsciiUrl(url)) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        val unicode = runCatching { IDN.toUnicode(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host)
        val warnings = buildList {
            if (uri.scheme.equals("http", ignoreCase = true)) {
                add(Warning.Http)
            }
            if (host.split('.').any { it.startsWith("xn--") }) {
                add(Warning.Punycode(unicode))
            } else if (mixedScripts(unicode)) {
                add(Warning.MixedScripts)
            }
            if (isIpAddress(host)) add(Warning.IpAddress)
            if (host in SHORTENERS || SHORTENERS.any { host.endsWith(".$it") }) {
                add(Warning.Shortener)
            }
            if (uri.rawUserInfo != null) {
                add(Warning.UserInfo(host))
            }
            if (uri.port != -1 && uri.port != 80 && uri.port != 443) add(Warning.Port(uri.port))
            if (host.count { it == '.' } >= 4) add(Warning.ManySubdomains(host))
            val tld = host.substringAfterLast('.')
            if (tld in SUSPICIOUS_TLDS) add(Warning.SuspiciousTld(tld))
        }
        return Report(url, host, unicode, uri.scheme.equals("https", true), warnings)
    }

    /** Dominio registrable aproximado ("login.bbva.es.evil.com" → "evil.com"), para resaltarlo. */
    fun registrableDomain(host: String): String {
        val labels = host.split('.')
        if (labels.size <= 2) return host
        val secondLevel = setOf("co", "com", "org", "net", "gob", "gov", "edu", "ac")
        val take = if (labels[labels.size - 2] in secondLevel && labels.last().length == 2) 3 else 2
        return labels.takeLast(take).joinToString(".")
    }

    private val SUSPICIOUS_TLDS = setOf(
        "top", "xyz", "icu", "click", "buzz", "cyou", "rest", "sbs", "cfd", "monster", "qpon", "zip", "mov",
    )

    private fun toAsciiUrl(url: String): String {
        val schemeEnd = url.indexOf("://") + 3
        val rest = url.substring(schemeEnd)
        val hostEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, hostEnd)
        val userInfo = authority.substringBeforeLast('@', "")
        val hostPort = authority.substringAfterLast('@')
        val host = hostPort.substringBefore(':')
        val port = hostPort.substringAfter(':', "")
        val asciiHost = runCatching { IDN.toASCII(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host)
        val rebuilt = buildString {
            append(url, 0, schemeEnd)
            if (userInfo.isNotEmpty()) append(userInfo).append('@')
            append(asciiHost)
            if (port.isNotEmpty()) append(':').append(port)
            append(encodeUnsafe(rest.substring(hostEnd)))
        }
        return rebuilt
    }

    private fun encodeUnsafe(s: String): String = buildString {
        for (ch in s) {
            if (ch.code > 127 || ch == ' ' || ch == '"' || ch == '<' || ch == '>' || ch == '{' || ch == '}' || ch == '|' || ch == '\\' || ch == '^' || ch == '`') {
                ch.toString().toByteArray(Charsets.UTF_8).forEach { append('%').append("%02X".format(it)) }
            } else {
                append(ch)
            }
        }
    }

    private fun isIpAddress(host: String): Boolean =
        Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host) || host.startsWith("[") || host.count { it == ':' } >= 2

    private fun mixedScripts(host: String): Boolean {
        val scripts = host.filter { it.isLetter() }
            .map { Character.UnicodeScript.of(it.code) }
            .toSet()
        return scripts.size > 1
    }
}
