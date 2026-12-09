package com.icaria.securesms.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSafetyTest {

    // normalize

    @Test
    fun normalize_anade_https_a_dominio_sin_esquema() {
        assertEquals("https://example.com/x", LinkSafety.normalize("example.com/x"))
    }

    @Test
    fun normalize_acepta_www_sin_esquema() {
        assertEquals("https://www.foo.es", LinkSafety.normalize("www.foo.es"))
    }

    @Test
    fun normalize_rechaza_esquemas_no_web() {
        assertNull(LinkSafety.normalize("javascript:alert(1)"))
        assertNull(LinkSafety.normalize("file:///x"))
        assertNull(LinkSafety.normalize("intent://"))
        assertNull(LinkSafety.normalize("tel:123"))
    }

    @Test
    fun normalize_recorta_puntuacion_final() {
        assertEquals("https://a.com/x", LinkSafety.normalize("https://a.com/x)."))
    }

    // analyze

    @Test
    fun analyze_http_avisa_de_cifrado() {
        val report = LinkSafety.analyze("http://example.com/")!!
        assertFalse(report.https)
        assertTrue(report.warnings.any { it is LinkSafety.Warning.Http })
    }

    @Test
    fun analyze_punycode_avisa() {
        val report = LinkSafety.analyze("https://xn--pple-43d.com")!!
        assertEquals("xn--pple-43d.com", report.asciiHost)
        assertTrue(report.warnings.any { it is LinkSafety.Warning.Punycode })
    }

    @Test
    fun analyze_unicode_cirilico_avisa_y_difiere_del_ascii() {
        val report = LinkSafety.analyze("https://аpple.com")!!
        assertEquals("xn--pple-43d.com", report.asciiHost)
        assertNotEquals(report.asciiHost, report.unicodeHost)
        assertTrue(report.warnings.isNotEmpty())
    }

    @Test
    fun analyze_ip_avisa() {
        val report = LinkSafety.analyze("http://192.168.1.1/login")!!
        assertEquals("192.168.1.1", report.asciiHost)
        assertTrue(report.warnings.any { it is LinkSafety.Warning.IpAddress })
    }

    @Test
    fun analyze_acortador_avisa() {
        val report = LinkSafety.analyze("https://bit.ly/abc123")!!
        assertTrue(report.warnings.any { it is LinkSafety.Warning.Shortener })
    }

    @Test
    fun analyze_arroba_oculta_el_dominio_real() {
        val report = LinkSafety.analyze("https://www.bbva.es@evil.com/")!!
        assertEquals("evil.com", report.asciiHost)
        assertTrue(report.warnings.any { it == LinkSafety.Warning.UserInfo("evil.com") })
    }

    @Test
    fun analyze_puerto_no_habitual_avisa() {
        val report = LinkSafety.analyze("https://example.com:8443/")!!
        assertTrue(report.warnings.any { it == LinkSafety.Warning.Port(8443) })
    }

    @Test
    fun analyze_tld_sospechoso_avisa() {
        val report = LinkSafety.analyze("https://premio-gratis.top/")!!
        assertTrue(report.warnings.any { it == LinkSafety.Warning.SuspiciousTld("top") })
    }

    @Test
    fun analyze_enlace_limpio_sin_avisos() {
        val report = LinkSafety.analyze("https://www.bbva.es/")!!
        assertTrue(report.https)
        assertEquals(emptyList<LinkSafety.Warning>(), report.warnings)
    }

    // registrableDomain

    @Test
    fun registrableDomain_devuelve_el_dominio_real_bajo_subdominios_enganosos() {
        assertEquals("evil.com", LinkSafety.registrableDomain("login.bbva.es.evil.com"))
    }

    @Test
    fun registrableDomain_respeta_sufijos_de_segundo_nivel() {
        assertEquals("amazon.co.uk", LinkSafety.registrableDomain("www.amazon.co.uk"))
    }
}
