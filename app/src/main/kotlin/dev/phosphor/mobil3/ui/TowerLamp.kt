package dev.phosphor.mobil3.ui

/**
 * The tower's lamp in its room. Most of the time it burns steady. Now and then it keeps a
 * rhythm for a few seconds, for whoever watches long enough. And when something in the room
 * is listening, the rhythm does not go unanswered.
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
    val marks: BooleanArray = build(SIGN, LEAD, LEAD - 1)

    /** What comes back, in the same hand. */
    const val BACK = "- --- ---"

    /** A pause after the lamp is steady again, before anything comes back. */
    private const val PAUSE = 4

    /** One entry per unit of time from the start of a turn: whether the answer is up. */
    val backMarks: BooleanArray = build(BACK, PAUSE, 0)

    /** How long the rhythm takes, dark edges included. */
    val lasts: Float get() = marks.size * UNIT_S

    private fun build(sign: String, before: Int, after: Int): BooleanArray {
        val out = ArrayList<Boolean>()
        repeat(before) { out.add(false) }
        for (c in sign) {
            when (c) {
                '.' -> { out.add(true); out.add(false) }
                '-' -> { repeat(3) { out.add(true) }; out.add(false) }
                // Between letters: three units of dark in all.
                else -> repeat(2) { out.add(false) }
            }
        }
        repeat(after) { out.add(false) }
        return out.toBooleanArray()
    }

    /** How bright the lamp is at [t] seconds: 1 when steady or on a mark, [LOW] in the dark between marks. */
    fun glow(t: Float): Float {
        val at = ((t % EVERY_S) + EVERY_S) % EVERY_S - (EVERY_S - lasts)
        if (at < 0f) return 1f
        val i = (at / UNIT_S).toInt()
        return if (i < marks.size && !marks[i]) LOW else 1f
    }

    /**
     * 1 while a mark of the answer is up at [t] seconds, else 0. The answer opens each turn after the
     * first, so it only ever follows a rhythm the lamp has already kept.
     */
    fun back(t: Float): Float {
        if (t < EVERY_S) return 0f
        val i = ((t % EVERY_S) / UNIT_S).toInt()
        return if (i < backMarks.size && backMarks[i]) 1f else 0f
    }
}
