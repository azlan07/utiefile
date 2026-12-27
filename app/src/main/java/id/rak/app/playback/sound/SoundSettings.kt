package id.rak.app.playback.sound

import androidx.compose.runtime.Immutable

/** What the owner wants to hear (PRD FR-21). [gains] are whole decibels, one for each of [BANDS]. */
@Immutable
data class SoundSettings(val equalizer: Boolean = false, val gains: List<Int> = Preset.Flat.gains, val even: Boolean = false) {
    /** Null when the bands were moved by hand. */
    val preset: Preset? get() = Preset.entries.firstOrNull { it.gains == gains }

    fun with(band: Int, gain: Int) = copy(equalizer = true, gains = gains.toMutableList().also { it[band] = gain.coerceIn(-MAX_GAIN, MAX_GAIN) })

    companion object {
        const val MAX_GAIN = 12

        /** The middle of each band in hertz. */
        val BANDS = listOf(60, 230, 910, 3_600, 14_000)

        fun read(text: String?): List<Int> =
            text?.split(',')?.mapNotNull { it.toIntOrNull()?.coerceIn(-MAX_GAIN, MAX_GAIN) }?.takeIf { it.size == BANDS.size } ?: Preset.Flat.gains
    }
}

enum class Preset(val gains: List<Int>) {
    Flat(listOf(0, 0, 0, 0, 0)),
    Bass(listOf(6, 4, 0, 0, 1)),
    Vocal(listOf(-2, 0, 3, 3, 1)),
    Treble(listOf(0, 0, 0, 3, 6)),
    Rock(listOf(4, 2, -1, 2, 4)),
    Acoustic(listOf(3, 1, 0, 1, 2)),
}
