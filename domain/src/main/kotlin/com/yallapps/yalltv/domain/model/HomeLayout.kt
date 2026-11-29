package com.yallapps.yalltv.domain.model

/** Rows Home can show, each profile choosing which ones and in what order. */
enum class HomeRow { FEATURED, CONTINUE, RECENT_CHANNELS, NEW_MOVIES, TOP_MOVIES, TOP_SERIES, GENRES, BROWSE }

/** Order and visibility of the Home rows of one profile. */
data class HomeLayout(val order: List<HomeRow> = HomeRow.entries, val hidden: Set<HomeRow> = emptySet()) {

    /** Rows to show, in order. */
    val visible: List<HomeRow> get() = order.filter { it !in hidden }

    fun isVisible(row: HomeRow): Boolean = row !in hidden

    fun toggled(row: HomeRow): HomeLayout = copy(hidden = if (row in hidden) hidden - row else hidden + row)

    /** Moves [row] up (negative [delta]) or down, clamped to the list. */
    fun moved(row: HomeRow, delta: Int): HomeLayout {
        val from = order.indexOf(row)
        if (from < 0) return this
        val to = (from + delta).coerceIn(0, order.lastIndex)
        if (to == from) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** "FEATURED,-CONTINUE,…": hidden rows carry a leading '-'. */
    fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /** Unknown names are ignored; rows missing from [value] (added in a later version) are appended, visible. */
        fun decode(value: String?): HomeLayout {
            if (value.isNullOrBlank()) return HomeLayout()
            val order = mutableListOf<HomeRow>()
            val hidden = mutableSetOf<HomeRow>()
            for (token in value.split(',')) {
                val name = token.trim().removePrefix("-")
                val row = HomeRow.entries.firstOrNull { it.name == name } ?: continue
                if (row in order) continue
                order += row
                if (token.trim().startsWith("-")) hidden += row
            }
            HomeRow.entries.filterNot { it in order }.forEach { order += it }
            return HomeLayout(order, hidden)
        }
    }
}

/** Genres recognised in category names (any language the keywords cover). */
enum class Genre { ACTION, COMEDY, DRAMA, HORROR, THRILLER, CRIME, SCIFI, ANIMATION, DOCUMENTARY, FAMILY, ROMANCE, ADVENTURE, WAR, WESTERN }

/**
 * Detects a genre from a provider category name such as "FR | ACTION", "Comédie", "VOD - Sci-Fi" or "أفلام رعب".
 * Latin keywords match whole words (an "s" plural is accepted); Arabic ones also match with the "ال" article.
 */
object GenreDetector {

    // Declared first: the keyword table below is normalized during initialization.
    private val NON_LETTERS = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")

    private val keywords: List<Pair<Genre, List<String>>> = listOf(
        Genre.SCIFI to listOf("sci fi", "scifi", "science fiction", "ciencia ficcion", "fantascienza", "ficcao cientifica", "bilim kurgu", "خيال علمي"),
        Genre.ANIMATION to listOf(
            "animation", "anime", "animated", "cartoon", "dessin anime", "dessins animes", "animacion", "animazione", "animacao",
            "zeichentrick", "animasyon", "رسوم متحركة", "انمي", "كرتون",
        ),
        Genre.DOCUMENTARY to listOf("documentary", "documentaire", "documental", "documentario", "dokumentation", "belgesel", "docu", "وثائقي", "وثائقية"),
        Genre.ACTION to listOf("action", "accion", "azione", "acao", "aksiyon", "اكشن", "أكشن"),
        Genre.COMEDY to listOf("comedy", "comedie", "comedia", "commedia", "komodie", "komedi", "كوميدي", "كوميديا", "كوميدية"),
        Genre.HORROR to listOf("horror", "horreur", "terror", "terreur", "korku", "رعب"),
        Genre.THRILLER to listOf("thriller", "suspense", "gerilim", "اثارة", "تشويق"),
        Genre.CRIME to listOf("crime", "criminal", "policier", "polar", "krimi","جريمة", "جريمه"),
        Genre.DRAMA to listOf("drama", "drame", "dramma", "dram", "دراما"),
        Genre.FAMILY to listOf("family", "famille", "familia", "kids", "enfants", "jeunesse", "kinder", "cocuk", "اطفال", "عائلي", "عائلية"),
        Genre.ROMANCE to listOf("romance", "romantic", "romantique", "romantico", "romantik", "رومانسي", "رومانسية", "رومانسيه"),
        Genre.ADVENTURE to listOf("adventure", "aventure", "aventura", "avventura", "abenteuer", "macera", "مغامرة", "مغامرات"),
        Genre.WAR to listOf("war", "guerre", "guerra", "krieg", "savas", "حرب", "حربي"),
        Genre.WESTERN to listOf("western", "westerns", "ويسترن"),
    ).map { (genre, words) -> genre to words.map(::normalize) }

    fun detect(categoryName: String): Genre? {
        val text = " ${normalize(categoryName)} "
        return keywords.firstOrNull { (_, words) -> words.any { matches(text, it) } }?.first
    }

    private fun matches(text: String, word: String): Boolean =
        text.contains(" $word ") || text.contains(" ${word}s ") || text.contains(" ال$word ")

    /** Lower case, no accents or hamza marks, words separated by single spaces. */
    private fun normalize(text: String): String =
        SearchText.normalize(text).replace(NON_LETTERS, " ").replace(SPACES, " ").trim()
}
