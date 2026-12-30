package com.example.whoareyou.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MessagePhraseTest {
    private val messages = listOf(
        Triple(3L, "Пётр", "пока"),
        Triple(1L, "Анна", "привет"),
        Triple(2L, "Анна", "как дела")
    )

    private fun build(author: Boolean, text: Boolean) = MessagePhrase.build(messages, author, text)

    @Test
    fun authorAndText() = assertEquals(
        "сообщение от Анна. привет. как дела. сообщение от Пётр. пока", build(author = true, text = true)
    )

    @Test
    fun onlyAuthor() =
        assertEquals("сообщение от Анна. сообщение от Пётр", build(author = true, text = false))

    @Test
    fun onlyText() = assertEquals("привет. как дела. пока", build(author = false, text = true))

    @Test
    fun neitherAuthorNorText() =
        assertEquals("новое сообщение", build(author = false, text = false))

    @Test
    fun blankTextWithoutAuthor() = assertEquals(
        "новое сообщение",
        MessagePhrase.build(listOf(Triple(1L, "Анна", "")), speakAuthor = false, speakText = true)
    )

    @Test
    fun splitKeepsOrderAndSeparatesChats() = assertEquals(
        listOf(listOf("А1", "А2"), listOf("Б1"), listOf("А3")),
        MessagePhrase.splitByChat(listOf("А1", "А2", "Б1", "А3")) { it.take(1) }
    )

    @Test
    fun noMessages() = assertEquals("", MessagePhrase.build(emptyList(), true, true))
}
