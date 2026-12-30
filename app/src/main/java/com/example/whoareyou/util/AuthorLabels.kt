package com.example.whoareyou.util

class AuthorLabels {
    private val chatsByAuthor = mutableMapOf<String, MutableMap<String, MutableList<String>>>()

    fun remember(author: String, messenger: String, chat: String?) {
        val chats = chatsByAuthor.getOrPut(author) { mutableMapOf() }
            .getOrPut(messenger) { mutableListOf() }
        if (chat != null && chat !in chats) chats.add(chat)
    }

    fun label(author: String, messenger: String, chat: String): String {
        val messengers = chatsByAuthor[author].orEmpty()
        val chats = messengers[messenger].orEmpty()
        return buildString {
            append(author)
            if (messengers.size > 1) append(", $messenger")
            if (chats.size > 1 && chat in chats) append(", чат ${chats.indexOf(chat) + 1}")
        }
    }
}
