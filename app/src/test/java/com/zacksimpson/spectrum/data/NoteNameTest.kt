package com.zacksimpson.spectrum.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteNameTest {
    @Test
    fun exactA4IsZeroCents() {
        val note = noteFor(440f)

        requireNotNull(note)
        assertEquals("A", note.name)
        assertEquals(4, note.octave)
        assertEquals(0, note.cents)
    }

    @Test
    fun middleCIsIdentified() {
        val note = noteFor(261.63f)

        requireNotNull(note)
        assertEquals("C", note.name)
        assertEquals(4, note.octave)
        assertTrue(kotlin.math.abs(note.cents) <= 1)
    }

    @Test
    fun sharpFrequencyReportsPositiveCents() {
        val note = noteFor(445f)

        requireNotNull(note)
        assertEquals("A", note.name)
        assertTrue(note.cents > 0)
    }

    @Test
    fun nonPositiveFrequencyHasNoNote() {
        assertNull(noteFor(0f))
        assertNull(noteFor(-10f))
    }
}
