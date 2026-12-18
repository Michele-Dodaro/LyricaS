package com.mikblast.lyricas.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Asynchronous client for the Spotify playback endpoints. All network work runs off the render thread
 * and publishes its result through an immutable snapshot stored in a volatile field.
 */
public final class SpotifyPlayerClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String BASE_URL = "https://api.spotify.com/v1/me/player";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final long POLL_INTERVAL_MS = 2000L;

    private static final AtomicBoolean POLL_IN_FLIGHT = new AtomicBoolean();
    private static final AtomicBoolean SEEK_IN_FLIGHT = new AtomicBoolean();
    private static final Object STATE_LOCK = new Object();
    private static volatile PlayerState state = PlayerState.EMPTY;
    private static volatile long lastPollStartMs;
    private static long stateRevision;
    private static final long VOLUME_HOLD_MS = 3000L;
    private static volatile int volumePercent = -1;
    private static volatile long lastVolumeSetMs;
    private static volatile long lastVolumeSentMs;
    private static final long VOLUME_SEND_INTERVAL_MS = 250L;

    private SpotifyPlayerClient() {
    }

    public record PlayerState(boolean available, boolean playing, long progressMs, long durationMs,
                              long receivedAtMs, boolean controlsDenied, boolean seekDenied,
                              String trackId, String title, String imageUrl, String artists, String playlistId,
                              String albumName) {
        public static final PlayerState EMPTY = new PlayerState(false, false, 0, 0, 0, false, false,
                "", "", "", "", "", "");

        /** Progress extrapolated locally between polls while the track is playing. */
        public long estimatedProgressMs() {
            if (!playing || durationMs <= 0) {
                return durationMs > 0 ? Math.min(durationMs, progressMs) : progressMs;
            }
            long elapsed = System.currentTimeMillis() - receivedAtMs;
            return Math.min(durationMs, progressMs + Math.max(0, elapsed));
        }

        public float fraction() {
            return durationMs <= 0 ? 0.0F : Math.min(1.0F, Math.max(0.0F, (float) estimatedProgressMs() / durationMs));
        }
    }

    public static boolean isAuthenticated() {
        String token = SpotifyAuthManager.getAccessToken();
        return token != null && !token.isBlank();
    }

    public static PlayerState getState() {
        return state;
    }

    /** Current device volume (0-100), or -1 when unknown or unsupported by the device. */
    public static int getVolumePercent() {
        return volumePercent;
    }

    /** Updates the local volume immediately; intermediate drag values are rate limited, the final one is always sent. */
    public static void setVolume(int percent, boolean finalValue) {
        int value = Math.clamp(percent, 0, 100);
        if (!isAuthenticated() || volumePercent < 0) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean changed = value != volumePercent;
        volumePercent = value;
        lastVolumeSetMs = now;
        if ((changed || finalValue) && (finalValue || now - lastVolumeSentMs >= VOLUME_SEND_INTERVAL_MS)) {
            lastVolumeSentMs = now;
            sendCommand("PUT", "/volume?volume_percent=" + value);
        }
    }

    public static String getPlaylistName(PlayerState current) {
        return SpotifyPlaylistLoader.get(current.playlistId());
    }

    /** Starts a refresh if the last one is old enough. Safe to call every frame. */
    public static void pollIfDue() {
        if (!isAuthenticated() || SEEK_IN_FLIGHT.get()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastPollStartMs < POLL_INTERVAL_MS || !POLL_IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }
        lastPollStartMs = now;
        long revision;
        synchronized (STATE_LOCK) {
            revision = stateRevision;
        }
        long session = SpotifyAuthManager.getSessionGeneration();
        CompletableFuture.runAsync(() -> fetchState(revision, session)).whenComplete((result, error) -> {
            POLL_IN_FLIGHT.set(false);
            if (error != null) {
                LOGGER.error("Spotify playback polling failed", error);
            }
        });
    }

    public static void forcePoll() {
        lastPollStartMs = 0L;
    }

    public static void togglePlayback() {
        boolean wantPlaying;
        synchronized (STATE_LOCK) {
            PlayerState current = state;
            wantPlaying = !current.playing();
            state = copyState(current, wantPlaying, current.estimatedProgressMs(), current.controlsDenied());
            stateRevision++;
        }
        sendCommand("PUT", wantPlaying ? "/play" : "/pause");
    }

    public static void previousTrack() {
        sendCommand("POST", "/previous");
    }

    public static void nextTrack() {
        sendCommand("POST", "/next");
    }

    public static boolean canSeek(PlayerState current) {
        return current.available() && !current.controlsDenied() && !current.seekDenied()
                && current.durationMs() > 0 && !SEEK_IN_FLIGHT.get();
    }

    public static void seek(long positionMs, String trackId) {
        synchronized (STATE_LOCK) {
            PlayerState current = state;
            if (!isAuthenticated() || !canSeek(current) || !current.trackId().equals(trackId)
                    || !SEEK_IN_FLIGHT.compareAndSet(false, true)) {
                LOGGER.debug("Ignoring Spotify seek because playback or the track changed");
                return;
            }
            long position = Math.max(0, Math.min(current.durationMs() - 1, positionMs));
            state = copyState(current, current.playing(), position, current.controlsDenied());
            stateRevision++;
            sendCommand("PUT", "/seek?position_ms=" + position, true);
        }
    }

    public static void clear() {
        synchronized (STATE_LOCK) {
            state = PlayerState.EMPTY;
            stateRevision++;
            lastPollStartMs = 0L;
        }
        volumePercent = -1;
        LyricsTracker.reset();
    }

    private static void sendCommand(String method, String path) {
        sendCommand(method, path, false);
    }

    private static void sendCommand(String method, String path, boolean seek) {
        if (!isAuthenticated()) {
            if (seek) {
                SEEK_IN_FLIGHT.set(false);
            }
            return;
        }
        long session = SpotifyAuthManager.getSessionGeneration();
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> response = execute(method, path, session);
                if (response.statusCode() == 403) {
                    LOGGER.warn("Spotify denied playback command {}", path);
                    synchronized (STATE_LOCK) {
                        if (session == SpotifyAuthManager.getSessionGeneration()) {
                            PlayerState current = state;
                            state = new PlayerState(current.available(), current.playing(), current.progressMs(),
                                    current.durationMs(), current.receivedAtMs(), !seek || current.controlsDenied(),
                                    seek || current.seekDenied(), current.trackId(), current.title(), current.imageUrl(),
                                    current.artists(), current.playlistId(), current.albumName());
                            stateRevision++;
                        }
                    }
                } else if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    LOGGER.warn("Spotify playback command {} failed with HTTP {}", path, response.statusCode());
                }
            } catch (IOException exception) {
                LOGGER.debug("Spotify playback command {} failed", path, exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            try {
                Thread.sleep(400L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                if (seek) {
                    SEEK_IN_FLIGHT.set(false);
                }
                forcePoll();
            }
        }).exceptionally(error -> {
            if (seek) {
                SEEK_IN_FLIGHT.set(false);
            }
            forcePoll();
            LOGGER.error("Spotify playback command {} failed", path, error);
            return null;
        });
    }

    private static void fetchState(long revision, long session) {
        try {
            HttpResponse<String> response = execute("GET", "", session);
            int status = response.statusCode();
            PlayerState result = switch (status) {
                case 200 -> parse(response.body());
                case 204 -> PlayerState.EMPTY;
                case 403 -> new PlayerState(false, false, 0, 0, 0, true, true, "", "", "", "", "", "");
                default -> null;
            };
            if (result == null) {
                LOGGER.warn("Spotify playback state request failed with HTTP {}", status);
            } else {
                synchronized (STATE_LOCK) {
                    if (revision == stateRevision && session == SpotifyAuthManager.getSessionGeneration()
                            && isAuthenticated()) {
                        state = result;
                    }
                }
            }
        } catch (IOException | JsonParseException | IllegalStateException exception) {
            LOGGER.debug("Could not read Spotify playback state", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static PlayerState parse(String body) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        boolean playing = root.has("is_playing") && root.get("is_playing").getAsBoolean();
        long progress = root.has("progress_ms") && !root.get("progress_ms").isJsonNull()
                ? root.get("progress_ms").getAsLong() : 0L;
        long duration = 0L;
        String title = "";
        String trackId = "";
        String imageUrl = "";
        String artists = "";
        String playlistId = "";
        String albumName = "";
        JsonElement item = root.get("item");
        if (item != null && item.isJsonObject()) {
            JsonObject track = item.getAsJsonObject();
            JsonElement durationElement = track.get("duration_ms");
            if (durationElement != null && !durationElement.isJsonNull()) {
                duration = Math.max(0, durationElement.getAsLong());
            }
            title = stringValue(track, "name");
            artists = artistNames(track);
            trackId = stringValue(track, "uri");
            if (trackId.isEmpty()) {
                trackId = stringValue(track, "id") + ":" + title;
            }
            JsonElement context = root.get("context");
            if (context != null && context.isJsonObject()) {
                JsonObject contextObject = context.getAsJsonObject();
                String uri = stringValue(contextObject, "uri");
                String prefix = "spotify:playlist:";
                if ("playlist".equals(stringValue(contextObject, "type")) && uri.startsWith(prefix)) {
                    String id = uri.substring(prefix.length());
                    if (id.matches("[A-Za-z0-9]{1,64}")) {
                        playlistId = id;
                    }
                }
            }
            JsonElement album = track.get("album");
            if (album != null && album.isJsonObject()) {
                imageUrl = imageUrl(album.getAsJsonObject());
                albumName = stringValue(album.getAsJsonObject(), "name");
            }
        }
        updateVolume(root.get("device"));
        boolean seekDenied = false;
        JsonElement actions = root.get("actions");
        if (actions != null && actions.isJsonObject()) {
            JsonElement disallows = actions.getAsJsonObject().get("disallows");
            if (disallows != null && disallows.isJsonObject()) {
                JsonElement seeking = disallows.getAsJsonObject().get("seeking");
                seekDenied = seeking != null && !seeking.isJsonNull() && seeking.getAsBoolean();
            }
        }
        return new PlayerState(item != null && item.isJsonObject(), playing, Math.max(0, progress), duration,
                System.currentTimeMillis(), false, seekDenied, trackId, title, imageUrl, artists, playlistId, albumName);
    }

    private static void updateVolume(JsonElement deviceElement) {
        int volume = -1;
        if (deviceElement != null && deviceElement.isJsonObject()) {
            JsonObject device = deviceElement.getAsJsonObject();
            JsonElement value = device.get("volume_percent");
            JsonElement supported = device.get("supports_volume");
            boolean allowed = supported == null || supported.isJsonNull() || supported.getAsBoolean();
            if (allowed && value != null && value.isJsonPrimitive()) {
                volume = Math.clamp(value.getAsInt(), 0, 100);
            }
        }
        // Keep the optimistic value briefly so the slider does not jump back before Spotify applies the change.
        if (volume < 0 || System.currentTimeMillis() - lastVolumeSetMs > VOLUME_HOLD_MS) {
            volumePercent = volume;
        }
    }

    private static String artistNames(JsonObject track) {
        JsonElement artists = track.get("artists");
        if (artists == null || !artists.isJsonArray()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (JsonElement element : artists.getAsJsonArray()) {
            if (element.isJsonObject()) {
                String name = stringValue(element.getAsJsonObject(), "name");
                if (!name.isBlank()) {
                    names.add(name);
                }
            }
        }
        return String.join(", ", names);
    }

    private static String stringValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : "";
    }

    private static String imageUrl(JsonObject album) {
        JsonElement imagesElement = album.get("images");
        if (imagesElement == null || !imagesElement.isJsonArray()) {
            return "";
        }
        JsonArray images = imagesElement.getAsJsonArray();
        String best = "";
        int bestScore = Integer.MAX_VALUE;
        for (JsonElement element : images) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject image = element.getAsJsonObject();
            String url = stringValue(image, "url");
            if (url.isEmpty()) {
                continue;
            }
            JsonElement width = image.get("width");
            int size = width != null && !width.isJsonNull() ? width.getAsInt() : 0;
            int score = size >= 64 ? size - 64 : 10000 - size;
            if (score < bestScore) {
                best = url;
                bestScore = score;
            }
        }
        return best;
    }

    private static PlayerState copyState(PlayerState current, boolean playing, long progress, boolean controlsDenied) {
        return new PlayerState(current.available(), playing, progress, current.durationMs(), System.currentTimeMillis(),
                controlsDenied, current.seekDenied(), current.trackId(), current.title(), current.imageUrl(),
                current.artists(), current.playlistId(), current.albumName());
    }

    static HttpResponse<String> execute(String method, String path, long session)
            throws IOException, InterruptedException {
        String token = SpotifyAuthManager.getAccessToken();
        if (token == null || session != SpotifyAuthManager.getSessionGeneration()) {
            throw new IOException("Spotify session changed before the request");
        }
        HttpResponse<String> response = HTTP.send(buildRequest(method, path, token),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 && session == SpotifyAuthManager.getSessionGeneration()) {
            String refreshed = SpotifyAuthManager.refreshAccessToken();
            if (refreshed != null && session == SpotifyAuthManager.getSessionGeneration()) {
                response = HTTP.send(buildRequest(method, path, refreshed), HttpResponse.BodyHandlers.ofString());
            }
        }
        return response;
    }

    private static HttpRequest buildRequest(String method, String path, String token) {
        String baseUrl = path.startsWith("/playlists/") ? "https://api.spotify.com/v1" : BASE_URL;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + token);
        return switch (method) {
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.noBody()).build();
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.noBody()).build();
            default -> builder.GET().build();
        };
    }
}
