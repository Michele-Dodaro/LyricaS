package com.mikblast.lyricas.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mikblast.lyricas.lyrics.LyricLine;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Asynchronous LRCLIB client. Never blocks the game thread; failures resolve to an empty lyrics list. */
public final class LrcLibClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String API_URL = "https://lrclib.net/api/get";
    private static final String USER_AGENT = "LyricaS/1.0 (Minecraft NeoForge Mod)";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Pattern LRC_LINE = Pattern.compile("^\\s*((?:\\[\\d+:\\d{1,2}(?:[.:]\\d{1,3})?])+)\\s*(.*)$");
    private static final Pattern LRC_TIME = Pattern.compile("\\[(\\d+):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

    private static final Object CACHE_LOCK = new Object();
    private static String cachedTrackId;
    private static List<LyricLine> cachedLines = List.of();

    private LrcLibClient() {
    }

    /** Returns the lyrics for the track, using the in-memory cache of the last loaded track when possible. */
    public static CompletableFuture<List<LyricLine>> fetch(String trackId, String title, String artist,
                                                           String album, long durationSeconds) {
        synchronized (CACHE_LOCK) {
            if (trackId.equals(cachedTrackId)) {
                return CompletableFuture.completedFuture(cachedLines);
            }
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(API_URL + "?track_name=" + encode(title)
                            + "&artist_name=" + encode(artist) + "&album_name=" + encode(album)
                            + "&duration=" + durationSeconds))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", USER_AGENT)
                    .GET().build();
        } catch (IllegalArgumentException exception) {
            LOGGER.info("Could not build LRCLIB request for '{}'", title);
            return CompletableFuture.completedFuture(List.of());
        }
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    List<LyricLine> lines = List.of();
                    int status = response.statusCode();
                    if (status == 200) {
                        lines = parseResponse(response.body());
                    } else {
                        LOGGER.info("LRCLIB returned HTTP {} for '{}' - no lyrics", status, title);
                    }
                    store(trackId, lines);
                    return lines;
                })
                .exceptionally(error -> {
                    LOGGER.info("LRCLIB request failed for '{}': {}", title, error.toString());
                    return List.of();
                });
    }

    public static void clearCache() {
        synchronized (CACHE_LOCK) {
            cachedTrackId = null;
            cachedLines = List.of();
        }
    }

    private static void store(String trackId, List<LyricLine> lines) {
        synchronized (CACHE_LOCK) {
            cachedTrackId = trackId;
            cachedLines = lines;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    static List<LyricLine> parseResponse(String body) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            String synced = string(root, "syncedLyrics");
            if (!synced.isBlank()) {
                List<LyricLine> lines = parseLrc(synced);
                if (!lines.isEmpty()) {
                    return lines;
                }
            }
            for (String line : string(root, "plainLyrics").split("\\R")) {
                if (!line.isBlank()) {
                    return List.of(new LyricLine(0L, line.strip()));
                }
            }
        } catch (RuntimeException exception) {
            LOGGER.info("Could not parse LRCLIB response: {}", exception.toString());
        }
        return List.of();
    }

    static List<LyricLine> parseLrc(String lrc) {
        List<LyricLine> lines = new ArrayList<>();
        for (String raw : lrc.split("\\R")) {
            Matcher line = LRC_LINE.matcher(raw);
            if (!line.matches()) {
                continue;
            }
            String text = line.group(2).strip();
            Matcher time = LRC_TIME.matcher(line.group(1));
            while (time.find()) {
                long minutes = Long.parseLong(time.group(1));
                long seconds = Long.parseLong(time.group(2));
                long millis = 0L;
                String fraction = time.group(3);
                if (fraction != null) {
                    millis = Long.parseLong(fraction) * (fraction.length() == 1 ? 100 : fraction.length() == 2 ? 10 : 1);
                }
                lines.add(new LyricLine(minutes * 60_000L + seconds * 1000L + millis, text));
            }
        }
        lines.sort(Comparator.comparingLong(LyricLine::timestampMs));
        return List.copyOf(lines);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }
}
