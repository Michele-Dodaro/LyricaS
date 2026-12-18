package com.mikblast.lyricas.lyrics;

import java.util.List;

/** Stores the current track's timed lyrics and selects the line matching playback progress. */
public class LyricsManager {

    private static volatile String currentLine = "";
    private static volatile List<LyricLine> lines = List.of();

    public static String getCurrentLine() {
        return currentLine;
    }

    public static void setCurrentLine(String line) {
        currentLine = line == null ? "" : line;
    }

    public static void setLines(List<LyricLine> newLines) {
        lines = newLines == null ? List.of() : newLines;
    }

    /** Shows the latest line whose timestamp is <= progressMs. */
    public static void updateForProgress(long progressMs) {
        List<LyricLine> snapshot = lines;
        int low = 0;
        int high = snapshot.size() - 1;
        int found = -1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (snapshot.get(mid).timestampMs() <= progressMs) {
                found = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        setCurrentLine(found < 0 ? "" : snapshot.get(found).text());
    }

    public static void clear() {
        lines = List.of();
        currentLine = "";
    }
}