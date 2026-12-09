package com.icaria.securesms.otp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpExtractorTest {

    // Bancos y servicios españoles

    @Test
    fun caixabank_codigo_de_firma() {
        assertEquals("482913", OtpExtractor.extract("Tu código de firma es 482913"))
    }

    @Test
    fun bbva_clave_de_un_solo_uso() {
        assertEquals("731094", OtpExtractor.extract("BBVA: tu clave de un solo uso es 731094. No la compartas."))
    }

    @Test
    fun santander_codigo_de_verificacion() {
        assertEquals("58213", OtpExtractor.extract("Santander: su código de verificación es 58213. No lo comparta."))
    }

    @Test
    fun amazon_codigo_de_verificacion() {
        assertEquals("908172", OtpExtractor.extract("Amazon: tu código de verificación es 908172. No lo compartas con nadie."))
    }

    @Test
    fun whatsapp_codigo_con_guion() {
        assertEquals("123456", OtpExtractor.extract("Tu código de WhatsApp: 123-456"))
    }

    @Test
    fun google_prefijo_g_guion() {
        assertEquals("123456", OtpExtractor.extract("G-123456 es tu código de verificación de Google."))
    }

    @Test
    fun codigo_con_espacio_en_medio() {
        assertEquals("118823", OtpExtractor.extract("Código de verificación: 118 823"))
    }

    @Test
    fun codigo_en_mayusculas_con_acento() {
        assertEquals("482913", OtpExtractor.extract("TU CÓDIGO ES 482913"))
    }

    @Test
    fun codigo_sin_acentos() {
        assertEquals("482913", OtpExtractor.extract("codigo de verificacion 482913"))
    }

    @Test
    fun codigo_alfanumerico_junto_a_palabra_clave() {
        assertEquals("AB12CD", OtpExtractor.extract("Tu código de acceso es AB12CD."))
    }

    // Mensajes en inglés, francés, alemán, italiano y portugués

    @Test
    fun microsoft_code_en_ingles() {
        assertEquals("582034", OtpExtractor.extract("Microsoft code: 582034. If you didn't request this, ignore it."))
    }

    @Test
    fun telegram_code_corto() {
        assertEquals("12345", OtpExtractor.extract("Telegram code 12345"))
    }

    @Test
    fun apple_id_code() {
        assertEquals("123456", OtpExtractor.extract("Your Apple ID Code is: 123456. Don't share it"))
    }

    @Test
    fun ingles_verification_code_con_minutos() {
        assertEquals("771230", OtpExtractor.extract("Your verification code is 771230. It expires in 10 minutes."))
    }

    @Test
    fun ingles_otp_mayusculas() {
        assertEquals("884201", OtpExtractor.extract("Your OTP: 884201"))
    }

    @Test
    fun frances_code_de_confirmation() {
        assertEquals("482910", OtpExtractor.extract("Votre code de confirmation est 482910. Ne le partagez pas."))
    }

    @Test
    fun frances_mot_de_passe_usage_unique() {
        assertEquals("304857", OtpExtractor.extract("Votre mot de passe à usage unique est 304857"))
    }

    @Test
    fun aleman_bestaetigungscode() {
        assertEquals("639201", OtpExtractor.extract("Ihr Bestätigungscode lautet 639201. Teilen Sie ihn nicht."))
    }

    @Test
    fun aleman_code_corto() {
        assertEquals("4471", OtpExtractor.extract("Dein Code: 4471"))
    }

    @Test
    fun italiano_codice_di_verifica() {
        assertEquals("918273", OtpExtractor.extract("Il tuo codice di verifica è 918273. Non condividerlo."))
    }

    @Test
    fun portugues_codigo_de_acesso() {
        assertEquals("582913", OtpExtractor.extract("O seu código de acesso é 582913. Não partilhe este código."))
    }

    // Importes, fechas, horas, URLs y teléfonos

    @Test
    fun importe_en_eur_no_es_el_codigo() {
        assertEquals("9981", OtpExtractor.extract("Pago de 123,45 EUR. Código 9981"))
    }

    @Test
    fun importe_con_dolar_no_es_el_codigo() {
        assertEquals("221144", OtpExtractor.extract("Cargo de \$50.00. Tu OTP es 221144."))
    }

    @Test
    fun importe_en_euros_no_es_el_codigo() {
        assertEquals("5520", OtpExtractor.extract("Has recibido 1.250 euros. PIN de confirmación: 5520"))
    }

    @Test
    fun url_con_numeros_no_se_extrae() {
        assertEquals("482913", OtpExtractor.extract("Verifica en https://banco.es/op/123456?ref=789 tu código 482913"))
    }

    @Test
    fun dominio_con_numeros_sin_codigo_devuelve_null() {
        assertNull(OtpExtractor.extract("Usa tu clave en bbva.es/782913"))
    }

    @Test
    fun fecha_y_hora_no_son_el_codigo() {
        assertEquals("482913", OtpExtractor.extract("Tu código 482913 caduca el 12/05/2026 a las 12:30"))
    }

    @Test
    fun fecha_iso_no_es_el_codigo() {
        assertEquals("552019", OtpExtractor.extract("Código 552019 enviado el 2026-12-09"))
    }

    @Test
    fun anio_suelto_cede_ante_otro_candidato() {
        assertEquals("738291", OtpExtractor.extract("Código válido hasta 2027. Tu código es 738291"))
    }

    @Test
    fun telefono_internacional_no_es_el_codigo() {
        assertEquals("48213", OtpExtractor.extract("Llama al +34 912 345 678 con tu código 48213"))
    }

    @Test
    fun telefono_de_9_digitos_no_se_funde_con_el_codigo() {
        assertEquals("482913", OtpExtractor.extract("Código 482913 para 612345678"))
    }

    // Hash de SMS Retriever

    @Test
    fun hash_retriever_con_mas_no_es_el_codigo() {
        assertEquals("482913", OtpExtractor.extract("<#> Tu código de verificación es 482913\nFA+9qCX9VSu"))
    }

    // Selección del candidato más cercano

    @Test
    fun elige_el_candidato_mas_cercano_a_la_palabra_clave() {
        assertEquals("333444", OtpExtractor.extract("Hola 111222, tu clave es 333444"))
    }

    @Test
    fun ignora_numeros_de_pedido_lejanos() {
        assertEquals("987654", OtpExtractor.extract("Tu pedido 111222 está listo. Código de verificación: 987654"))
    }

    // Mensajes sin código

    @Test
    fun pedido_enviado_sin_palabra_clave_devuelve_null() {
        assertNull(OtpExtractor.extract("Tu pedido 123456 ha sido enviado"))
    }

    @Test
    fun promocion_con_numeros_sin_palabra_clave_devuelve_null() {
        assertNull(OtpExtractor.extract("Oferta exclusiva: 50% de descuento con el cupón 2024 solo hoy"))
    }

    @Test
    fun palabra_clave_dentro_de_otra_palabra_no_cuenta() {
        assertNull(OtpExtractor.extract("Envío urgente en 48 horas, shipping 482913"))
    }

    @Test
    fun mensaje_vacio_devuelve_null() {
        assertNull(OtpExtractor.extract(""))
        assertNull(OtpExtractor.extract("   "))
    }
}
