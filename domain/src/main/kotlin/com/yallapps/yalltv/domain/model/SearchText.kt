package com.yallapps.yalltv.domain.model

import java.text.Normalizer

/** Accent- and case-insensitive form used to index and query names ("Télé Été" -> "tele ete"). */
object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(spaces, " ")
            .trim()
}
