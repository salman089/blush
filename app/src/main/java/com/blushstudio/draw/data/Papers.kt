package com.blushstudio.draw.data

/**
 * A page size to start from, given upright (portrait). Print sizes are 300 dots per inch. [w] = 0 means "this screen": an
 * edge-to-edge canvas shaped like the device. [note] is the real-world size shown under the name.
 */
class Paper(val name: String, val w: Int, val h: Int, val note: String) {
    val isScreen: Boolean get() = w == 0

    /** Width and height for the chosen way up. Squares stay as they are. */
    fun size(landscape: Boolean): Pair<Int, Int> = if (landscape && w != h) h to w else w to h
}

object Papers {
    val screen = Paper("This screen", 0, 0, "Edge to edge")

    val all: List<Paper> = listOf(
        screen,
        Paper("A4", 2480, 3508, "210 × 297 mm"),
        Paper("A5", 1748, 2480, "148 × 210 mm"),
        Paper("A6", 1240, 1748, "105 × 148 mm"),
        Paper("B5", 2079, 2953, "176 × 250 mm"),
        Paper("Letter", 2550, 3300, "216 × 279 mm"),
        Paper("Square", 2560, 2560, "2560 px"),
        Paper("Story 9:16", 1620, 2880, "1620 × 2880 px"),
        Paper("Wallpaper", 1440, 3200, "1440 × 3200 px"),
    )

    fun byName(name: String): Paper? = all.firstOrNull { it.name == name }
}
