package dev.phosphor.mobil3.ui

/**
 * The tower's lamp in its room. Most of the time it burns steady. Now and then it keeps a
 * rhythm for a few seconds, for whoever watches long enough.
 */
internal object TowerLamp {
    /** Short and long, letter by letter. */
    const val SIGN = ".. .-.. --- ...- . ..-"

    /** A short mark lasts this long; a long one, three of them. */
    const val UNIT_S = 0.17f

    /** The rhythm comes round this often, at the end of each turn. */
    const val EVERY_S = 33f

    /** What the lamp keeps between marks. */
    const val LOW = 0.2f

    /** Dark before the first mark and after the last, so the rhythm stands apart from the steady light. */
    private const val LEAD = 5

    /** One entry per unit of time: whether the lamp is up. */
    val marks: BooleanArray = build()

    /** How long the rhythm takes, dark edges included. */
    val lasts: Float get() = marks.size * UNIT_S

    private fun build(): BooleanArray {
        val out = ArrayList<Boolean>()
        repeat(LEAD) { out.add(false) }
        for (c in SIGN) {
            when (c) {
                '.' -> { out.add(true); out.add(false) }
                '-' -> { repeat(3) { out.add(true) }; out.add(false) }
                // Between letters: three units of dark in all.
                else -> repeat(2) { out.add(false) }
            }
        }
        repeat(LEAD - 1) { out.add(false) }
        return out.toBooleanArray()
    }

    /** How bright the lamp is at [t] seconds: 1 when steady or on a mark, [LOW] in the dark between marks. */
    fun glow(t: Float): Float {
        val at = ((t % EVERY_S) + EVERY_S) % EVERY_S - (EVERY_S - lasts)
        if (at < 0f) return 1f
        val i = (at / UNIT_S).toInt()
        return if (i < marks.size && !marks[i]) LOW else 1f
    }
}
