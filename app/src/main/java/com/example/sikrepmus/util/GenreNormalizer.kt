package com.example.sikrepmus.util

private val GENRE_TRANSLATIONS = mapOf(
    "электронная музыка" to "Electrónica",
    "электроника" to "Electrónica",
    "дабстеп" to "Dubstep",
    "танцевальная музыка" to "Dance",
    "техно" to "Techno",
    "хаус" to "House",
    "техно/хаус" to "Techno / House",
    "диско" to "Disco",
    "поп" to "Pop",
    "русский поп" to "Pop",
    "иностранный поп" to "Pop",
    "рок" to "Rock",
    "русский рок" to "Rock",
    "иностранный рок" to "Rock",
    "метал" to "Metal",
    "металл" to "Metal",
    "фолк" to "Folk",
    "рэп" to "Hip-Hop",
    "русский рэп" to "Hip-Hop",
    "хип-хоп" to "Hip-Hop",
    "джаз" to "Jazz",
    "классика" to "Clásica",
    "классическая музыка" to "Clásica",
    "альтернатива" to "Alternativo",
    "инди" to "Indie",
    "блюз" to "Blues",
    "регги" to "Reggae",
    "саундтрек" to "Banda Sonora",
    "панк" to "Punk",
    "транс" to "Trance",
    "драм-н-бэйс" to "Drum & Bass",
    "лаунж" to "Lounge",
    "эмбиент" to "Ambient",
    "соул" to "Soul",
    "фанк" to "Funk",
    "кантри" to "Country",
    "шансон" to "Chanson",
    "авторская песня" to "Acústico",
    "r&b" to "R&B"
)

fun normalizeGenre(raw: String?): String {
    if (raw.isNullOrBlank()) return "Desconocido"
    val tokens = raw.split('~', ';', '|')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    if (tokens.isEmpty()) return "Desconocido"

    val mapped = tokens.map { token ->
        val lower = token.lowercase()
        GENRE_TRANSLATIONS[lower] ?: run {
            // Handle slash-separated tokens like "Техно/Хаус"
            if (lower.contains('/')) {
                lower.split('/').joinToString(" / ") { part ->
                    val p = part.trim()
                    GENRE_TRANSLATIONS[p] ?: p.replaceFirstChar { it.uppercase() }
                }
            } else {
                token.replaceFirstChar { it.uppercase() }
            }
        }
    }

    // Prefer a specific sub-genre if the first token is generic "Electrónica" and a second token exists
    return if (mapped.size > 1 && mapped.first() == "Electrónica") {
        mapped[1]
    } else {
        mapped.first()
    }
}
