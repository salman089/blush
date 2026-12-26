package com.blushstudio.draw.data

/** The colour chart: every family runs from a pale tint to a very dark shade. Plain ARGB ints, so it has no UI dependencies. */
object Pigments {
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()

    class Family(val name: String, val shades: List<Int>)

    private fun family(name: String, vararg rgb: Long) = Family(name, rgb.map { (it or 0xFF000000L).toInt() })

    val chart: List<Family> = listOf(
        family("Black and grey", 0xFFFFFF, 0xD9D6D8, 0xA8A2A6, 0x6E676B, 0x35303A, 0x000000),
        family("Red", 0xFFD0CC, 0xFF8A80, 0xE53935, 0xB71C1C, 0x7F1010, 0x450606),
        family("Pink", 0xFFD6E4, 0xF894B8, 0xE9548A, 0xB82263, 0x7C1042, 0x430723),
        family("Orange", 0xFFE3C4, 0xFFB870, 0xF77F1B, 0xC05A08, 0x823A04, 0x472001),
        family("Yellow", 0xFFF6C2, 0xFFE566, 0xF7C600, 0xB48F00, 0x786000, 0x423500),
        family("Green", 0xD8F3D2, 0x93D987, 0x43A047, 0x2A7A30, 0x19511F, 0x0A2D0F),
        family("Teal", 0xCDF2EE, 0x74D6CB, 0x16A295, 0x0D756C, 0x084E48, 0x032C28),
        family("Blue", 0xD6E8FF, 0x86B8FF, 0x2F74E6, 0x1B50AD, 0x103474, 0x081B40),
        family("Purple", 0xEBE0FF, 0xBFA2FF, 0x8156DB, 0x5C36A8, 0x3C2172, 0x20103F),
        family("Brown and skin", 0xFBE3D2, 0xE3B08D, 0xB87B53, 0x8A5434, 0x5E361F, 0x351D0F),
    )

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 255
            val y = (b shr shift) and 255
            return (x + (y - x) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /**
     * Seven different steps of one colour, light to very dark, with the colour itself in the middle. A colour that is already
     * nearly black has nothing darker to offer, so all its steps go lighter (and the other way round for nearly white).
     */
    fun shades(argb: Int): List<Int> {
        val own = argb or (0xFF shl 24)
        val light = (0.299f * ((own shr 16) and 255) + 0.587f * ((own shr 8) and 255) + 0.114f * (own and 255)) / 255f
        return when {
            light < 0.16f -> listOf(0.88f, 0.74f, 0.59f, 0.44f, 0.30f, 0.15f).map { mix(own, WHITE, it) } + own
            light > 0.90f -> listOf(own) + listOf(0.14f, 0.28f, 0.42f, 0.56f, 0.72f, 0.88f).map { mix(own, BLACK, it) }
            else -> listOf(
                mix(own, WHITE, 0.72f), mix(own, WHITE, 0.48f), mix(own, WHITE, 0.24f), own,
                mix(own, BLACK, 0.26f), mix(own, BLACK, 0.50f), mix(own, BLACK, 0.74f),
            )
        }
    }

    fun darker(argb: Int): Int = mix(argb, BLACK, 0.42f)

    private fun pack(vararg rgb: Long): List<Int> = rgb.map { (it or 0xFF000000L).toInt() }

    /** Small curated sets. Each is followed in the picker by a darker version of itself. */
    val packs: List<Family> = listOf(
        Family("Strawberry", pack(0xFFD6E0, 0xFFB3C7, 0xF58AB4, 0xF0689B, 0xC72E6A, 0xFFE8D6, 0xFFB38A, 0xFFF1F5, 0xE7DDFF, 0xC9B6FF, 0xA890F0, 0x4A2C3A)),
        Family("Lavender", pack(0xF1EBFF, 0xE7DDFF, 0xD6C8FF, 0xC9B6FF, 0xB7A0FF, 0xA890F0, 0x8E78E0, 0x6F5BC4, 0xFFD6F0, 0xF9A0D8, 0x5B4B8A, 0x2E2447)),
        Family("Blossom", pack(0xFFF1F5, 0xFFE0EA, 0xFFC9D9, 0xFFB0C7, 0xFF94B2, 0xF77FAE, 0xE85C93, 0xC93D75, 0xFFE9D6, 0xF9D7C0, 0x8A5A66, 0x4A2C3A)),
    )
}
