package com.mikblast.spoticraft.lyrics;

public class LyricsManager {

    private static String currentLine = "SpotiCraft HUD attivo!";

    public static String getCurrentLine() {
        return currentLine;
    }

    public static void setCurrentLine(String line) {
        currentLine = line;
    }
}
