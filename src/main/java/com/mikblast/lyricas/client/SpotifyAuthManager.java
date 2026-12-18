package com.mikblast.lyricas.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mikblast.lyricas.ModConfigData;
import com.mojang.logging.LogUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Handles Spotify authorization, local OAuth callbacks, token refresh, and account disconnection. */
public final class SpotifyAuthManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final String REDIRECT_URI = "http://127.0.0.1:8888/callback";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object LOCK = new Object();
    private static final Object REFRESH_LOCK = new Object();
    private static volatile Attempt currentAttempt;
    private static volatile String accessToken;
    private static volatile String refreshToken;
    private static volatile String activeClientId;
    private static volatile long sessionGeneration;
    private static volatile String status = "";
    private static volatile boolean error;

    private SpotifyAuthManager() {
    }

    public static void startAuth(String clientId) {
        String normalizedClientId = clientId.trim();
        Attempt attempt = new Attempt();
        synchronized (LOCK) {
            if (currentAttempt != null) {
                return;
            }
            if (normalizedClientId.isEmpty()) {
                status = "Enter your Spotify Client ID first.";
                error = true;
                return;
            }
            currentAttempt = attempt;
            status = "Waiting for authorization in your browser...";
            error = false;
        }
        CompletableFuture.runAsync(() -> authenticate(attempt, normalizedClientId));
    }

    public static void logout() {
        synchronized (LOCK) {
            Attempt attempt = currentAttempt;
            currentAttempt = null;
            if (attempt != null) {
                attempt.callback.cancel(false);
                if (attempt.server != null) {
                    attempt.server.stop(0);
                }
            }
            accessToken = null;
            refreshToken = null;
            activeClientId = null;
            sessionGeneration++;
            status = "";
            error = false;
        }
        ModConfigData.connectedAccount = ModConfigData.NO_CONNECTED_ACCOUNT;
        SpotifyAvatarLoader.clear();
        SpotifyPlayerClient.clear();
        SpotifyAlbumArtLoader.clear();
        SpotifyPlaylistLoader.clear();
        InventoryPlayerPanel.cancelDrag();
    }

    public static boolean isAuthenticating() {
        return currentAttempt != null;
    }

    public static String getStatus() {
        return status;
    }

    public static boolean hasError() {
        return error;
    }

    public static String getAccessToken() {
        return accessToken;
    }

    public static String getRefreshToken() {
        return refreshToken;
    }

    public static long getSessionGeneration() {
        return sessionGeneration;
    }

    /** Exchanges the refresh token for a new access token. Blocking: call from a background thread only. */
    public static String refreshAccessToken() {
        synchronized (REFRESH_LOCK) {
            String currentRefresh = refreshToken;
            String clientId = activeClientId;
            long session = sessionGeneration;
            if (currentRefresh == null || clientId == null) {
                return null;
            }
            try {
                String body = form(Map.of("grant_type", "refresh_token", "refresh_token", currentRefresh,
                        "client_id", clientId));
                HttpRequest request = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
                        .timeout(Duration.ofSeconds(20))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                JsonObject tokens = sendJson(request);
                String newAccessToken = requiredString(tokens, "access_token");
                String newRefreshToken = optionalString(tokens, "refresh_token");
                synchronized (LOCK) {
                    if (session != sessionGeneration || !currentRefresh.equals(refreshToken)
                            || !clientId.equals(activeClientId)) {
                        return null;
                    }
                    accessToken = newAccessToken;
                    if (!newRefreshToken.isBlank()) {
                        refreshToken = newRefreshToken;
                    }
                }
                return newAccessToken;
            } catch (IOException | JsonParseException | IllegalStateException exception) {
                LOGGER.debug("Spotify token refresh failed", exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return null;
        }
    }

    private static void authenticate(Attempt attempt, String clientId) {
        try {
            String verifier = randomString(64);
            String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            String state = randomString(32);
            String successPage = successPage();
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8888), 0);
            synchronized (LOCK) {
                if (currentAttempt != attempt) {
                    server.stop(0);
                    return;
                }
                attempt.server = server;
                server.createContext("/callback", exchange -> handleCallback(exchange, attempt, state, successPage));
                server.start();
            }
            String authorizationUrl = "https://accounts.spotify.com/authorize?"
                    + form(Map.of("client_id", clientId, "response_type", "code", "redirect_uri", REDIRECT_URI,
                    "scope", "user-read-currently-playing user-read-playback-state user-modify-playback-state user-read-private playlist-read-private",
                    "code_challenge_method", "S256", "code_challenge", challenge, "state", state));
            Util.getPlatform().openUri(authorizationUrl);
            String code;
            try {
                code = attempt.callback.get(5, TimeUnit.MINUTES);
            } finally {
                server.stop(0);
                attempt.server = null;
            }
            if (currentAttempt != attempt) {
                return;
            }
            String body = form(Map.of("client_id", clientId, "grant_type", "authorization_code",
                    "code", code, "redirect_uri", REDIRECT_URI, "code_verifier", verifier));
            HttpRequest tokenRequest = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            JsonObject tokens = sendJson(tokenRequest);
            String newAccessToken = requiredString(tokens, "access_token");
            String newRefreshToken = requiredString(tokens, "refresh_token");
            if (currentAttempt != attempt) {
                return;
            }
            HttpRequest profileRequest = HttpRequest.newBuilder(URI.create("https://api.spotify.com/v1/me"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + newAccessToken).GET().build();
            JsonObject profile = sendJson(profileRequest);
            String name = optionalString(profile, "display_name");
            if (name.isBlank()) {
                name = requiredString(profile, "id");
            }
            String imageUrl = firstImageUrl(profile);
            JsonElement images = profile.get("images");
            LOGGER.info("Spotify profile images: array present={}, count={}, extracted URL={}",
                    images != null && images.isJsonArray(),
                    images != null && images.isJsonArray() ? images.getAsJsonArray().size() : 0, imageUrl);
            String accountName = name;
            Minecraft.getInstance().execute(() -> {
                synchronized (LOCK) {
                    if (currentAttempt != attempt) {
                        return;
                    }
                    sessionGeneration++;
                    SpotifyPlayerClient.clear();
                    SpotifyPlaylistLoader.clear();
                    SpotifyAlbumArtLoader.clear();
                    accessToken = newAccessToken;
                    refreshToken = newRefreshToken;
                    activeClientId = clientId;
                    SpotifyAvatarLoader.clear();
                    ModConfigData.connectedAccount = accountName;
                    ModConfigData.profileImageUrl = imageUrl;
                    if (!imageUrl.isEmpty()) {
                        SpotifyAvatarLoader.loadFromUrl(imageUrl);
                    }
                    currentAttempt = null;
                    status = "Spotify account connected.";
                    error = false;
                }
            });
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            fail(attempt, "Spotify authorization was interrupted.");
        } catch (TimeoutException exception) {
            fail(attempt, "Spotify authorization timed out. Please try again.");
        } catch (ExecutionException exception) {
            fail(attempt, "Spotify authorization was denied or could not be completed.");
        } catch (CancellationException exception) {
            fail(attempt, "Spotify authorization was cancelled.");
        } catch (SpotifyRequestException exception) {
            String message = exception.statusCode == 403
                    ? "Spotify denied access (HTTP 403). Check User Management in your app settings."
                    : "Spotify request failed (HTTP " + exception.statusCode + "). Check your app settings.";
            fail(attempt, message);
        } catch (IOException exception) {
            fail(attempt, "Could not connect to Spotify or start the local callback server.");
        } catch (NoSuchAlgorithmException | IllegalArgumentException | IllegalStateException | JsonParseException
                 | SecurityException | UnsupportedOperationException exception) {
            fail(attempt, "Spotify returned an invalid response or authorization could not be started.");
        } finally {
            synchronized (LOCK) {
                if (attempt.server != null) {
                    attempt.server.stop(0);
                    attempt.server = null;
                }
            }
        }
    }

    private static void handleCallback(HttpExchange exchange, Attempt attempt, String expectedState,
                                       String successPage) throws IOException {
        try (exchange) {
            if (!"GET".equals(exchange.getRequestMethod()) || !"/callback".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 404, "Not found.");
                return;
            }
            Map<String, String> parameters;
            try {
                parameters = parseQuery(exchange.getRequestURI().getRawQuery());
            } catch (IllegalArgumentException exception) {
                respond(exchange, 400, "Invalid authorization response.");
                return;
            }
            if (!expectedState.equals(parameters.get("state"))) {
                respond(exchange, 400, "Invalid authorization state.");
                return;
            }
            String code = parameters.get("code");
            if (parameters.containsKey("error") || code == null || code.isBlank()) {
                respond(exchange, 400, "Authorization was not completed. You can return to Minecraft.");
                attempt.callback.completeExceptionally(new IllegalStateException("Authorization denied"));
                return;
            }
            respondHtml(exchange, 200, successPage);
            attempt.callback.complete(code);
        }
    }

    private static void respond(HttpExchange exchange, int statusCode, String message) throws IOException {
        respondHtml(exchange, statusCode, "<!doctype html><html><body>" + message + "</body></html>");
    }

    private static void respondHtml(HttpExchange exchange, int statusCode, String html) throws IOException {
        byte[] response = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set("Content-Security-Policy", "default-src 'none'; img-src data:; style-src 'unsafe-inline'");
        exchange.sendResponseHeaders(statusCode, response.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private static String successPage() throws IOException {
        String logo;
        try (InputStream input = SpotifyAuthManager.class.getResourceAsStream("/assets/lyricas/logo.png")) {
            if (input == null) {
                throw new IOException("LyricaS logo resource not found");
            }
            logo = Base64.getEncoder().encodeToString(input.readAllBytes());
        }
        return """
                <!doctype html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <title>LyricaS - Authorization received</title>
                    <style>
                        html, body {
                            margin: 0;
                            padding: 0;
                            overflow: hidden;
                            height: 100vh;
                            width: 100vw;
                        }
                        body {
                            display: flex;
                            align-items: center;
                            justify-content: center;
                            background: #121212;
                            color: #FFFFFF;
                            font-family: 'Circular', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                        }
                        main {
                            width: min(440px, 100%%);
                            text-align: center;
                        }
                        img { display: block; width: min(160px, 100%%); height: auto; margin: 0 auto 32px; }
                        h1 { margin: 0 0 12px; color: #1DB954; font-size: 2rem; }
                        p { margin: 0; line-height: 1.5; }
                    </style>
                </head>
                <body>
                    <main>
                        <img src="data:image/png;base64,%s" alt="LyricaS logo">
                        <h1>Authorization received</h1>
                        <p>Return to Minecraft to finish connecting your account.</p>
                    </main>
                </body>
                </html>
                """.formatted(logo);
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> parameters = new HashMap<>();
        if (query == null) {
            return parameters;
        }
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
            if (parameters.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Duplicate query parameter");
            }
        }
        return parameters;
    }

    private static JsonObject sendJson(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new SpotifyRequestException(response.statusCode());
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static String requiredString(JsonObject object, String key) {
        String value = optionalString(object, key);
        if (value.isBlank()) {
            throw new IllegalStateException("Missing Spotify response field");
        }
        return value;
    }

    private static String optionalString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : "";
    }

    private static String firstImageUrl(JsonObject profile) {
        JsonElement imagesElement = profile.get("images");
        if (imagesElement == null || !imagesElement.isJsonArray()) {
            return "";
        }
        JsonArray images = imagesElement.getAsJsonArray();
        for (JsonElement image : images) {
            if (image.isJsonObject()) {
                String url = optionalString(image.getAsJsonObject(), "url");
                try {
                    URI uri = URI.create(url);
                    if (uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme())
                            || "http".equalsIgnoreCase(uri.getScheme()))) {
                        return url;
                    }
                } catch (IllegalArgumentException exception) {
                    continue;
                }
            }
        }
        return "";
    }

    private static String randomString(int bytes) {
        byte[] random = new byte[bytes];
        RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private static String form(Map<String, String> values) {
        StringBuilder result = new StringBuilder();
        values.forEach((key, value) -> {
            if (!result.isEmpty()) {
                result.append('&');
            }
            result.append(URLEncoder.encode(key, StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        });
        return result.toString();
    }

    private static void fail(Attempt attempt, String message) {
        Minecraft.getInstance().execute(() -> {
            synchronized (LOCK) {
                if (currentAttempt == attempt) {
                    currentAttempt = null;
                    status = message;
                    error = true;
                }
            }
        });
    }

    private static final class Attempt {
        private final CompletableFuture<String> callback = new CompletableFuture<>();
        private volatile HttpServer server;
    }

    private static final class SpotifyRequestException extends IOException {
        private final int statusCode;

        private SpotifyRequestException(int statusCode) {
            this.statusCode = statusCode;
        }
    }
}
