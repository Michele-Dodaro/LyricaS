package com.mikblast.lyricas.lyrics;

/** Stores one lyric text line and its playback timestamp in milliseconds. */
public record LyricLine(long timestampMs, String text) {
}
