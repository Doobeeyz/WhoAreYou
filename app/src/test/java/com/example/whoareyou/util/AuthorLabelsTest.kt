package com.example.whoareyou.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthorLabelsTest {
    private val labels = AuthorLabels()

    @Test
    fun uniqueNameIsNotExtended() {
        labels.remember("Анна", "Telegram", "t1")
        labels.remember("Анна", "Telegram", "t1")
        labels.remember("Борис", "WhatsApp", "w1")
        assertEquals("Анна", labels.label("Анна", "Telegram", "t1"))
    }

    @Test
    fun sameNameInTwoMessengers() {
        labels.remember("Анна", "Telegram", "t1")
        labels.remember("Анна", "WhatsApp", "w1")
        assertEquals("Анна, Telegram", labels.label("Анна", "Telegram", "t1"))
        assertEquals("Анна, WhatsApp", labels.label("Анна", "WhatsApp", "w1"))
    }

    @Test
    fun sameNameInTwoChatsOfOneMessenger() {
        labels.remember("Саша", "Telegram", "t1")
        labels.remember("Саша", "Telegram", "t2")
        assertEquals("Саша, чат 1", labels.label("Саша", "Telegram", "t1"))
        assertEquals("Саша, чат 2", labels.label("Саша", "Telegram", "t2"))
    }

    @Test
    fun unknownChatIsNotNumbered() {
        labels.remember("Саша", "Telegram", "t1")
        labels.remember("Саша", "Telegram", null)
        assertEquals("Саша", labels.label("Саша", "Telegram", "other"))
    }
}
