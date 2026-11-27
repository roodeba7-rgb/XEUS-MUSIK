\
package com.xeus.music

data class LyricLine(val timeMs: Long, val text: String)

/** Parses standard [mm:ss.xx] LRC timestamps, including multiple timestamps per line. */
object LrcParser {
    private val timestamp = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{1,3}))?]""")

    fun parse(contents: String): List<LyricLine> =
        contents.lineSequence().flatMap { line ->
            val matches = timestamp.findAll(line).toList()
            val lyric = line.replace(timestamp, "").trim()
            matches.asSequence().map { match ->
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val millis = match.groupValues[3].padEnd(3, '0').ifBlank { "000" }.toLong()
                LyricLine(minutes * 60_000 + seconds * 1_000 + millis, lyric)
            }
        }.sortedBy { it.timeMs }.toList()

    fun activeLine(lines: List<LyricLine>, positionMs: Long): Int =
        lines.indexOfLast { it.timeMs <= positionMs }
}
