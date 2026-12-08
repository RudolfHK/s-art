package app.sart.core

/**
 * Built-in character sets. They are listed roughly light → dense, but the app still measures
 * and sorts them against the font it actually renders with.
 */
object Presets {
    const val CLASSIC = " .:-=+*#%@"
    const val DETAILED = " .'`^\",:;Il!i><~+_-?][}{1)(|\\/tfjrxnuvczXYUJCLQ0OZmwqpdbkhao*#MW&8%B@$"
    const val BLOCKS = " ░▒▓█"
    const val DOTS = " ·•●"
    const val BINARY = "01"

    val ALL: List<String> = listOf(CLASSIC, DETAILED, BLOCKS, DOTS, BINARY)
}
