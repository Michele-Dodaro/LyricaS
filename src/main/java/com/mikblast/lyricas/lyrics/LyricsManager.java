package com.mikblast.lyricas.lyrics;

public class LyricsManager {

    private static String currentLine = "LyricaS HUD attivo!";

    public static String getCurrentLine() {
        return currentLine;
    }

    public static void setCurrentLine(String line) {
        currentLine = line;
    }
}
