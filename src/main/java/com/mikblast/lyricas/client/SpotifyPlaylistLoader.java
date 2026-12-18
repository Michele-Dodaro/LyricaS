package com.mikblast.lyricas.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

/** Caches the current playlist name; all fields are accessed on the client thread. */
public final class SpotifyPlaylistLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long RETRY_INTERVAL_MS = 60_000L;
    private static String playlistId = "";
    private static String playlistName = "";
    private static long generation;
    private static long lastAttemptMs;
    private static boolean loading;

    private SpotifyPlaylistLoader() {
    }

    public static String get(String id) {
        if (!playlistId.equals(id)) {
            clear();
            playlistId = id;
        }
        if (!id.isEmpty() && playlistName.isEmpty() && !loading
                && System.currentTimeMillis() - lastAttemptMs >= RETRY_INTERVAL_MS) {
            loading = true;
            lastAttemptMs = System.currentTimeMillis();
            long requestGeneration = generation;
            long session = SpotifyAuthManager.getSessionGeneration();
            CompletableFuture.supplyAsync(() -> fetchName(id, session)).whenComplete((name, error) -> {
                if (error != null) {
                    LOGGER.error("Could not read Spotify playlist name", error);
                }
                Minecraft.getInstance().execute(() -> {
                    if (generation == requestGeneration && session == SpotifyAuthManager.getSessionGeneration()) {
                        loading = false;
                        if (name != null) {
                            playlistName = name;
                        }
                    }
                });
            });
        }
        return playlistName;
    }

    public static void clear() {
        generation++;
        playlistId = "";
        playlistName = "";
        lastAttemptMs = 0L;
        loading = false;
    }

    private static String fetchName(String id, long session) {
        try {
            HttpResponse<String> response = SpotifyPlayerClient.execute("GET", "/playlists/" + id + "?fields=name", session);
            if (response.statusCode() != 200) {
                LOGGER.warn("Spotify playlist name request failed with HTTP {}", response.statusCode());
                return "";
            }
            JsonObject playlist = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonElement name = playlist.get("name");
            if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) {
                LOGGER.warn("Spotify playlist response did not contain a name");
                return "";
            }
            return name.getAsString();
        } catch (IOException | JsonParseException | IllegalStateException exception) {
            LOGGER.warn("Could not read Spotify playlist name", exception);
            return "";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Spotify playlist name request interrupted", exception);
            return "";
        }
    }
}
