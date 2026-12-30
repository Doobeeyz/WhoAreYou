package com.example.whoareyou.util

object MessagePhrase {
    fun <T> splitByChat(messages: List<T>, chatOf: (T) -> String): List<List<T>> {
        val groups = mutableListOf<MutableList<T>>()
        for (message in messages) {
            val group = groups.lastOrNull()
            if (group != null && chatOf(group.last()) == chatOf(message)) group.add(message)
            else groups.add(mutableListOf(message))
        }
        return groups
    }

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
