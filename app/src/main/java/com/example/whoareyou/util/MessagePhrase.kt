package com.example.whoareyou.util

object MessagePhrase {
    /**
     * Собирает фразу для озвучки из сообщений (время, автор, текст).
     * Если по настройкам сказать нечего, сообщает только о факте нового сообщения.
     */
    fun build(
        messages: List<Triple<Long, String, String>>,
        speakAuthor: Boolean,
        speakText: Boolean
    ): String {
        if (messages.isEmpty()) return ""
        var currentAuthor: String? = null
        val parts = mutableListOf<String>()
        for ((_, author, text) in messages.sortedBy { it.first }) {
            if (speakAuthor && currentAuthor != author) {
                parts.add("сообщение от $author")
                currentAuthor = author
            }
            if (speakText && text.isNotBlank()) parts.add(text)
        }
        return parts.joinToString(". ").ifEmpty { "новое сообщение" }
    }
}
