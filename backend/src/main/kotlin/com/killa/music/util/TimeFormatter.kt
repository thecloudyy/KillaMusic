package com.killa.music.util
object TimeFormatter {
    fun format(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
}
