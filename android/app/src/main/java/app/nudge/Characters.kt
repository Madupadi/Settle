package app.nudge

import kotlin.random.Random

data class Body(val name: String, val colors: Map<Char, Int>, val grid: List<String>)

object Characters {
    private fun c(hex: String) = (0xFF000000 or hex.removePrefix("#").toLong(16)).toInt()

    val BODIES: Map<String, Body> = linkedMapOf(
        "pip" to Body(
            "Pip",
            mapOf('B' to c("#ff9fb8"), 'S' to c("#e87496"), 'H' to c("#ffd6e2"), 'A' to c("#e87496"), 'C' to c("#ff6f8d")),
            listOf(
                "................", ".........AA.....", "........A.......", ".....BBBBBB.....",
                "...BBBBBBBBBB...", "..BBHHBBBBBBBB..", "..BHHBBBBBBBBB..", ".BBBBBBBBBBBBBB.",
                ".BBBBBBBBBBBBBB.", ".BBBBBBBBBBBBBB.", ".BCCBBBBBBBBCCB.", ".BBBBBBBBBBBBBB.",
                "..BBBBBBBBBBBB..", "..SBBBBBBBBBBS..", "...SSBBBBBBSS...", ".....SSSSSS.....",
            ),
        ),
        "mochi" to Body(
            "Mochi",
            mapOf('B' to c("#f4f1ff"), 'S' to c("#c4b8ea"), 'H' to c("#ffffff"), 'A' to c("#ffb3c6"), 'C' to c("#ffb3c6")),
            listOf(
                "................", "..S..........S..", "..SS........SS..", "..SAS......SAS..",
                "..SBBBBBBBBBBS..", ".SBBBBBBBBBBBBS.", ".SBHHBBBBBBBBBS.", ".SBHBBBBBBBBBBS.",
                ".SBBBBBBBBBBBBS.", ".SBBBBBBBBBBBBS.", ".SBCCBBBBBBCCBS.", ".SBBBBBBBBBBBBS.",
                ".SBBBBBBBBBBBBS.", "..SBBBBBBBBBBS..", "...SSSSSSSSSS...", "................",
            ),
        ),
        "sprout" to Body(
            "Sprout",
            mapOf('B' to c("#9be3a5"), 'S' to c("#5fbf74"), 'H' to c("#d4f7d9"), 'A' to c("#3e9a52"), 'C' to c("#ff9fb8")),
            listOf(
                "................", "......AA.AA.....", ".......AAA......", "........A.......",
                ".....BBBBBB.....", "...BBBBBBBBBB...", "..BHHBBBBBBBBB..", ".BBHBBBBBBBBBBB.",
                ".BBBBBBBBBBBBBB.", ".BBBBBBBBBBBBBB.", ".BCCBBBBBBBBCCB.", ".BBBBBBBBBBBBBB.",
                ".BBBBBBBBBBBBBB.", "..SBBBBBBBBBBS..", "...SSSSSSSSSS...", "................",
            ),
        ),
        "bolt" to Body(
            "Bolt",
            mapOf('B' to c("#ffe27a"), 'S' to c("#c9a43a"), 'H' to c("#fff5c2"), 'A' to c("#ff7a93"), 'C' to c("#ffb07a")),
            listOf(
                "........A.......", ".......AAA......", "........S.......", "..SSSSSSSSSSSS..",
                "..SBBBBBBBBBBS..", "..SBHHBBBBBBBS..", ".ASBHBBBBBBBBSA.", ".ASBBBBBBBBBBSA.",
                ".ASBBBBBBBBBBSA.", "..SBBBBBBBBBBS..", "..SCCBBBBBBCCS..", "..SBBBBBBBBBBS..",
                "..SBBBBBBBBBBS..", "..SBBBBBBBBBBS..", "..SSSSSSSSSSSS..", "................",
            ),
        ),
    )

    val IDS = BODIES.keys.toList()
    val EXPRESSIONS = listOf("happy", "smug", "sleepy", "surprised")

    private val K = c("#2b2238")
    private val W = c("#ffffff")
    private val Z = c("#7a6aa8")

    private fun rect(x: Int, y: Int, w: Int, h: Int, col: Int) =
        (0 until w * h).map { Triple(x + it % w, y + it / w, col) }

    private val FACES: Map<String, List<Triple<Int, Int, Int>>> = mapOf(
        "happy" to rect(4, 7, 2, 3, K) + Triple(5, 7, W) + rect(10, 7, 2, 3, K) + Triple(11, 7, W) +
            Triple(5, 11, K) + Triple(10, 11, K) + rect(6, 12, 4, 1, K),
        "smug" to rect(3, 8, 3, 1, K) + rect(4, 9, 2, 1, K) + rect(10, 8, 3, 1, K) + rect(10, 9, 2, 1, K) +
            rect(6, 12, 3, 1, K) + Triple(9, 12, K) + Triple(10, 11, K),
        "sleepy" to rect(3, 9, 3, 1, K) + rect(10, 9, 3, 1, K) + rect(7, 12, 2, 1, K) +
            rect(12, 0, 3, 1, Z) + Triple(13, 1, Z) + rect(12, 2, 3, 1, Z),
        "surprised" to rect(3, 6, 3, 3, W) + Triple(4, 7, K) + rect(10, 6, 3, 3, W) + Triple(11, 7, K) +
            rect(7, 11, 2, 1, K) + Triple(6, 12, K) + Triple(9, 12, K) + rect(7, 13, 2, 1, K),
    )

    fun name(id: String) = BODIES[id]?.name ?: "Random"

    fun resolve(id: String) = if (BODIES.containsKey(id)) id else IDS[Random.nextInt(IDS.size)]

    /** 16x16 colour grid (0 = transparent) for a character with an expression. */
    fun pixels(id: String, expr: String): Array<IntArray> {
        val body = BODIES[id] ?: BODIES.getValue("pip")
        val px = Array(16) { IntArray(16) }
        body.grid.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> body.colors[ch]?.let { px[y][x] = it } } }
        (FACES[expr] ?: FACES.getValue("happy")).forEach { (x, y, col) -> px[y][x] = col }
        return px
    }
}
