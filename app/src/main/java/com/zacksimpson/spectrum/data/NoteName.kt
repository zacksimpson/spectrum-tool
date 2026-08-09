package com.zacksimpson.spectrum.data

import kotlin.math.ln
import kotlin.math.roundToInt

data class NoteReading(val name: String, val octave: Int, val cents: Int)

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** nearest equal-temperament note to [frequencyHz] (a4 = 440 hz), with the offset in cents */
fun noteFor(frequencyHz: Float): NoteReading? {
    if (frequencyHz <= 0f) return null

    val midi = 69.0 + 12.0 * log2(frequencyHz / 440.0)
    val roundedMidi = midi.roundToInt()
    val exactFrequency = 440.0 * Math.pow(2.0, (roundedMidi - 69) / 12.0)
    val cents = (1200.0 * log2(frequencyHz / exactFrequency)).roundToInt()

    val name = NOTE_NAMES[((roundedMidi % 12) + 12) % 12]
    val octave = roundedMidi / 12 - 1
    return NoteReading(name, octave, cents)
}

private fun log2(value: Double) = ln(value) / ln(2.0)
