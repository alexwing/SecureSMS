package com.icaria.securesms.otp

import java.text.Normalizer

/**
 * Extrae el código de verificación de un SMS.
 *
 * Kotlin puro, sin dependencias de Android.
 *
 * 1. Enmascara lo que no puede ser un código (hash de SMS Retriever, enlaces,
 *    dominios, correos, fechas, horas, importes y teléfonos) sustituyéndolo por
 *    espacios, para conservar las posiciones del texto original.
 * 2. Busca palabras clave en es/en/fr/de/it/pt, sin distinguir mayúsculas ni acentos.
 *    Sin palabra clave no devuelve nada.
 * 3. Entre los candidatos devuelve el más cercano a una palabra clave. Los años
 *    19xx/20xx solo se consideran si no hay otro candidato.
 */
object OtpExtractor {

    private val KEYWORDS: List<String> = listOf(
        "código", "codigo de acceso", "clave", "contraseña", "otp", "pin",
        "verificación", "verificar", "verifica", "verification", "verify",
        "code", "passcode", "one-time", "one time", "password", "token", "login",
        "bestätigungscode", "sicherheitscode", "verifizierung", "passwort", "anmeldung",
        "codice", "autenticación", "autenticar", "authentication", "autenticazione",
        "2fa", "inicio de sesión", "mot de passe", "authentification", "connexion",
        "jeton", "senha", "verificação", "autenticação",
    ).map { fold(it).text }

    private val KEYWORD_REGEX: Regex = Regex(
        KEYWORDS
            .sortedByDescending { it.length }
            .joinToString(
                separator = "|",
                prefix = "(?<![\\p{L}\\p{N}])(?:",
                postfix = ")(?![\\p{L}\\p{N}])",
            ) { Regex.escape(it) },
    )

    /** Exclusiones: cada patrón se sustituye por espacios antes de buscar candidatos. */
    private val EXCLUDED: List<Regex> = listOf(
        // Hash final de SMS Retriever: 11 caracteres base64 al final del mensaje.
        Regex("(?<![A-Za-z0-9+/])(?=[A-Za-z0-9+/]*[0-9+/])[A-Za-z0-9+/]{11}\\s*\\z"),
        // Enlaces.
        Regex("""(?i)https?://\S+|www\.\S+"""),
        // Dominios con TLD en minúsculas (evita enmascarar "482913.Gracias").
        Regex("""(?<![\p{L}\p{N}@])(?:[\p{L}\p{N}-]+\.)+(?:com|es|net|org|io|eu|co|de|fr|it|pt|uk|info|app|me|ly|gl|mx|br|cat)(?:/\S*)?(?![\p{L}\p{N}])"""),
        // Correos.
        Regex("""[\p{L}\p{N}._%+-]+@[\p{L}\p{N}.-]+\.\p{L}{2,}"""),
        // Fechas dd/mm/yyyy, yyyy-mm-dd, etc.
        Regex("""(?<![\p{L}\p{N}])\d{1,4}[/.\-]\d{1,2}[/.\-]\d{1,4}(?![\p{L}\p{N}])"""),
        // Horas.
        Regex("""(?<![\p{L}\p{N}])\d{1,2}:\d{2}(?::\d{2})?(?![\p{L}\p{N}])"""),
        // Importes en prefijo: €12, $50.00, EUR 20.
        Regex("""(?:[€$]|(?<![\p{L}\p{N}])(?i:EUR|USD))\s?\d+(?:[.,]\d+)*"""),
        // Importes en sufijo: 123,45 EUR, 1.250 euros.
        Regex("""(?<![\p{L}\p{N}])\d+(?:[.,]\d+)*\s?(?:€|(?i:EUR|USD|euros?|dólares?))(?![\p{L}\p{N}])"""),
        // Teléfonos internacionales: +34 912 345 678.
        Regex("""\+\d[\d\s-]{6,}\d"""),
        // Teléfonos con 9+ dígitos seguidos.
        Regex("""(?<![\p{L}\p{N}])\d{9,}(?![\p{L}\p{N}])"""),
        // Teléfonos agrupados 3-3-3.
        Regex("""(?<![\p{L}\p{N}])\d{3}[\s-]\d{3}[\s-]\d{3}(?![\p{L}\p{N}])"""),
    )

    private val NUMERIC: Regex = Regex("(?<![\\p{L}\\p{N}])\\d{4,8}(?![\\p{L}\\p{N}])")
    private val SEPARATED: Regex = Regex("(?<![\\p{L}\\p{N}])\\d{2,4}[- ]\\d{2,4}(?![\\p{L}\\p{N}])")
    private val ALPHANUMERIC: Regex = Regex("(?<![\\p{L}\\p{N}])[A-Z0-9]{4,8}(?![\\p{L}\\p{N}])")
    private val YEAR: Regex = Regex("(?:19|20)\\d{2}")

    /** Distancia máxima (en caracteres) entre un alfanumérico y una palabra clave. */
    private const val ALPHANUMERIC_MAX_DISTANCE = 30

    private class Folded(val text: String, val origin: IntArray)

    private data class Candidate(val value: String, val range: IntRange, val isYear: Boolean, val alphanumeric: Boolean)

    /**
     * Devuelve el código de verificación del SMS o null si no hay ninguno.
     */
    fun extract(body: String): String? {
        if (body.isBlank()) return null

        val masked = EXCLUDED.fold(body) { text, regex -> mask(text, regex) }

        val keywords = findKeywordRanges(masked)
        if (keywords.isEmpty()) return null

        val candidates = findCandidates(masked)
            .filter { !it.alphanumeric || distanceToKeyword(it.range, keywords) <= ALPHANUMERIC_MAX_DISTANCE }
        val pool = candidates.filterNot { it.isYear }.ifEmpty { candidates }

        return pool
            .minWithOrNull(
                compareBy<Candidate> { distanceToKeyword(it.range, keywords) }
                    .thenBy { it.range.first },
            )
            ?.value
    }

    private fun mask(text: String, regex: Regex): String {
        val chars = text.toCharArray()
        for (match in regex.findAll(text)) {
            for (i in match.range) chars[i] = ' '
        }
        return String(chars)
    }

    /** Pliega a minúsculas sin acentos y guarda el índice original de cada carácter. */
    private fun fold(source: String): Folded {
        val text = StringBuilder(source.length)
        val origin = ArrayList<Int>(source.length)
        source.forEachIndexed { index, char ->
            Normalizer.normalize(char.toString(), Normalizer.Form.NFD).forEach { part ->
                if (Character.getType(part) != Character.NON_SPACING_MARK.toInt()) {
                    text.append(part.lowercaseChar())
                    origin.add(index)
                }
            }
        }
        return Folded(text.toString(), origin.toIntArray())
    }

    private fun findKeywordRanges(masked: String): List<IntRange> {
        val folded = fold(masked)
        return KEYWORD_REGEX.findAll(folded.text)
            .map { match -> folded.origin[match.range.first]..folded.origin[match.range.last] }
            .toList()
    }

    private fun findCandidates(masked: String): List<Candidate> {
        val result = mutableListOf<Candidate>()
        NUMERIC.findAll(masked).forEach { match ->
            result += Candidate(match.value, match.range, isYear = YEAR.matches(match.value), alphanumeric = false)
        }
        SEPARATED.findAll(masked).forEach { match ->
            val digits = match.value.filter { it.isDigit() }
            result += Candidate(digits, match.range, isYear = false, alphanumeric = false)
        }
        ALPHANUMERIC.findAll(masked).forEach { match ->
            val value = match.value
            if (value.count { it.isDigit() } >= 2 && value.any { it in 'A'..'Z' }) {
                result += Candidate(value, match.range, isYear = false, alphanumeric = true)
            }
        }
        return result
    }

    private fun distanceToKeyword(range: IntRange, keywords: List<IntRange>): Int =
        keywords.minOf { keyword ->
            when {
                range.last < keyword.first -> keyword.first - range.last
                keyword.last < range.first -> range.first - keyword.last
                else -> 0
            }
        }
}
