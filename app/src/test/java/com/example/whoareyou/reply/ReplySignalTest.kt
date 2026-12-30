package com.example.whoareyou.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplySignalTest {
    private val leadMs = 600
    private val samples = ReplySignal.samples(ReplySignal.Kind.SPEAK, leadMs)
    private val tonesStart = ReplySignal.count(leadMs)
    private val tonesEnd = tonesStart + ReplySignal.count(ReplySignal.TONES_MS)

    @Test
    fun silentBeforeAndAfterTones() {
        assertTrue(samples.take(tonesStart).all { it == 0.toShort() })
        assertTrue(samples.drop(tonesEnd).all { it == 0.toShort() })
        assertEquals(ReplySignal.count(ReplySignal.TAIL_MS), samples.size - tonesEnd)
    }

    @Test
    fun cancelledSoundsLowerAndFalls() {
        val (first, second) = ReplySignal.Kind.CANCELLED.tones
        assertTrue(second < first)
        assertTrue(first < ReplySignal.Kind.SPEAK.tones.min())
    }

    @Test
    fun tonesAreLoudWithoutClipping() {
        val peak = samples.maxOf { it.toInt() }
        assertTrue("peak=$peak", peak in 15_000..25_000)
    }
}
