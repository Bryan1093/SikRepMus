package com.example.sikrepmus.util

import java.util.Locale

private val CYRILLIC_REGEX = Regex("""[\u0400-\u04FF]""")

private val GENRE_TRANSLATIONS = mapOf(
    // Electronica / Dance
    "электронная музыка" to "Electrónica",
    "электроника" to "Electrónica",
    "дабстеп" to "Dubstep",
    "танцевальная музыка" to "Dance",
    "танцевальная" to "Dance",
    "техно" to "Techno",
    "хаус" to "House",
    "техно/хаус" to "Techno / House",
    "диско" to "Disco",
    "транс" to "Trance",
    "драм-н-бэйс" to "Drum & Bass",
    "клубная музыка" to "Club / Dance",
    "клубная" to "Club / Dance",
    "лаунж" to "Lounge",
    "эмбиент" to "Ambient",
    "синтвейв" to "Synthwave",

    // Pop / Rock / Metal / Punk
    "поп" to "Pop",
    "русский поп" to "Pop",
    "иностранный поп" to "Pop",
    "поп-музыка" to "Pop",
    "поп-рок" to "Pop Rock",
    "синти-поп" to "Synthpop",
    "рок" to "Rock",
    "русский рок" to "Rock",
    "иностранный рок" to "Rock",
    "хард-рок" to "Hard Rock",
    "классический рок" to "Classic Rock",
    "альтернативный рок" to "Rock Alternativo",
    "альтернатива" to "Alternativo",
    "инди" to "Indie",
    "инди-рок" to "Indie Rock",
    "инди-поп" to "Indie Pop",
    "метал" to "Metal",
    "металл" to "Metal",
    "панк" to "Punk",
    "панк-рок" to "Punk Rock",

    // Urban / Hip-Hop / R&B
    "рэп" to "Hip-Hop",
    "русский рэп" to "Hip-Hop",
    "иностранный рэп" to "Hip-Hop",
    "хип-хоп" to "Hip-Hop",
    "рэп и хип-хоп" to "Hip-Hop",
    "r&b" to "R&B",
    "ар-н-би" to "R&B",
    "соул" to "Soul",
    "фанк" to "Funk",

    // Asian / Anime / Soundtracks / Comedy / Other
    "аниме" to "Anime",
    "японская музыка" to "J-Pop / Japonesa",
    "азиатская музыка" to "Música Asiática",
    "джей-поп" to "J-Pop",
    "к-поп" to "K-Pop",
    "саундтрек" to "Banda Sonora",
    "саундтреки" to "Banda Sonora",
    "музыка из фильмов" to "Banda Sonora",
    "музыка из игр" to "Videojuegos",
    "фильмы" to "Banda Sonora",
    "игры" to "Videojuegos",
    "юмор" to "Comedia",
    "комедия" to "Comedia",
    "приколы" to "Comedia",
    "разговорный жанр" to "Comedia / Spoken",

    // Latin / World / Classic / Acoustic
    "латина" to "Latina",
    "латиноамериканская музыка" to "Latina",
    "реггетон" to "Reggaetón",
    "сальса" to "Salsa",
    "бачата" to "Bachata",
    "музыка мира" to "World Music",
    "джаз" to "Jazz",
    "блюз" to "Blues",
    "регги" to "Reggae",
    "фолк" to "Folk",
    "кантри" to "Country",
    "классика" to "Clásica",
    "классическая музыка" to "Clásica",
    "шансон" to "Chanson",
    "авторская песня" to "Acústico",
    "акустика" to "Acústico",
    "детская музыка" to "Infantil",
    "разное" to "Otros",
    "другое" to "Otros",
    "прочее" to "Otros"
)

private val ENGLISH_LABELS = mapOf(
    "Electrónica" to "Electronic",
    "Banda Sonora" to "Soundtrack",
    "Comedia" to "Comedy",
    "Comedia / Spoken" to "Comedy / Spoken",
    "Videojuegos" to "Video Games",
    "Rock Alternativo" to "Alternative Rock",
    "Alternativo" to "Alternative",
    "Clásica" to "Classical",
    "Acústico" to "Acoustic",
    "Música Asiática" to "Asian Music",
    "J-Pop / Japonesa" to "J-Pop",
    "Latina" to "Latin",
    "Infantil" to "Kids",
    "Otros" to "Other",
    "Desconocido" to "Unknown"
)

fun normalizeGenre(raw: String?): String {
    val isSpanish = Locale.getDefault().language.equals("es", ignoreCase = true)
    fun localize(esLabel: String): String =
        if (isSpanish) esLabel else (ENGLISH_LABELS[esLabel] ?: esLabel)

    if (raw.isNullOrBlank()) return localize("Desconocido")

    val tokens = raw.split('~', ';', '|')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    if (tokens.isEmpty()) return localize("Desconocido")

    val mapped = tokens.mapNotNull { token ->
        val mappedToken = mapSingleToken(token)
        if (mappedToken.isBlank()) null else localize(mappedToken)
    }

    if (mapped.isEmpty()) return localize("Otros")

    val genericElectronic = localize("Electrónica")
    val specific = mapped.firstOrNull { it != genericElectronic && it != localize("Otros") }
    return if (mapped.size > 1 && mapped.first() == genericElectronic && specific != null) {
        specific
    } else {
        mapped.first()
    }
}

private fun mapSingleToken(token: String): String {
    val lower = token.lowercase().trim()
    GENRE_TRANSLATIONS[lower]?.let { return it }

    if (lower.contains('/')) {
        val parts = lower.split('/')
            .map { part -> mapSingleToken(part.trim()) }
            .filter { it.isNotBlank() }
            .distinct()
        if (parts.isNotEmpty()) {
            return parts.firstOrNull { it != "Otros" } ?: "Otros"
        }
    }

    if (CYRILLIC_REGEX.containsMatchIn(lower)) {
        return when {
            lower.contains("поп") -> "Pop"
            lower.contains("рок") -> "Rock"
            lower.contains("рэп") || lower.contains("хип") -> "Hip-Hop"
            lower.contains("метал") -> "Metal"
            lower.contains("электр") -> "Electrónica"
            lower.contains("танц") || lower.contains("клуб") -> "Dance"
            lower.contains("техно") -> "Techno"
            lower.contains("хаус") -> "House"
            lower.contains("джаз") -> "Jazz"
            lower.contains("класс") -> "Clásica"
            lower.contains("аним") -> "Anime"
            lower.contains("саунд") || lower.contains("фильм") -> "Banda Sonora"
            lower.contains("юмор") || lower.contains("комед") -> "Comedia"
            lower.contains("латин") -> "Latina"
            else -> "Otros"
        }
    }

    return token.replaceFirstChar { it.uppercase() }
}
