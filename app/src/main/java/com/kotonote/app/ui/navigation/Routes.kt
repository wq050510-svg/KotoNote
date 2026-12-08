package com.kotonote.app.ui.navigation

object Routes {
    const val WORD_LIST = "word_list"
    const val WORD_DETAIL = "word_detail/{wordId}"
    const val FLASHCARD_REVIEW = "flashcard_review"
    const val SETTINGS = "settings"

    fun wordDetail(wordId: Long): String = "word_detail/$wordId"
}
