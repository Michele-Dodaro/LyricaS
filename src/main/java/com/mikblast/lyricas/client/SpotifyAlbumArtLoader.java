package com.mikblast.lyricas.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Keeps one album cover on the render thread and decodes downloads off-thread. */
public final class SpotifyAlbumArtLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static String currentUrl = "";
    private static ResourceLocation texture;
    private static long generation;
    private static long lastAttemptMs;
    private static boolean loading;

    private SpotifyAlbumArtLoader() {
    }

    public static ResourceLocation get(String url) {
        if (!currentUrl.equals(url)) {
            clear();
            currentUrl = url;
        }
        if (!url.isEmpty() && texture == null && !loading
                && System.currentTimeMillis() - lastAttemptMs >= 30_000L) {
            long requestGeneration = generation;
            loading = true;
            lastAttemptMs = System.currentTimeMillis();
            CompletableFuture.runAsync(() -> download(url, requestGeneration)).whenComplete((result, error) -> {
                if (error != null) {
                    LOGGER.error("Spotify album image processing failed for {}", url, error);
                }
                Minecraft.getInstance().execute(() -> {
                    if (generation == requestGeneration) {
                        loading = false;
                    }
                });
            });
        }
        return texture;
    }

    public static void clear() {
        generation++;
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(texture);
            texture = null;
        }
        currentUrl = "";
        loading = false;
        lastAttemptMs = 0L;
    }

    private static void download(String url, long requestGeneration) {
        try {
            URI uri = URI.create(url);
            if (uri.getHost() == null || (!"https".equalsIgnoreCase(uri.getScheme())
                    && !"http".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException("Unsupported album image URL");
            }
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).GET().build();
            HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("Image download failed with HTTP " + response.statusCode());
            }
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(response.body()));
            if (image == null) {
                throw new IOException("Unsupported Spotify album image format");
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", png)) {
                throw new IOException("No PNG image writer available");
            }
            NativeImage nativeImage = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
            Minecraft.getInstance().execute(() -> register(nativeImage, url, requestGeneration));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Spotify album image download interrupted", exception);
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.warn("Could not download or decode Spotify album image {}", url, exception);
        }
    }

    private static void register(NativeImage image, String url, long requestGeneration) {
        if (generation != requestGeneration || !currentUrl.equals(url)) {
            image.close();
            return;
        }
        DynamicTexture dynamicTexture;
        try {
            dynamicTexture = new DynamicTexture(image);
        } catch (RuntimeException exception) {
            image.close();
            LOGGER.error("Could not create Spotify album texture for {}", url, exception);
            return;
        }
        try {
            texture = Minecraft.getInstance().getTextureManager().register("lyricas_spotify_album", dynamicTexture);
        } catch (RuntimeException exception) {
            dynamicTexture.close();
            LOGGER.error("Could not register Spotify album texture for {}", url, exception);
        }
    }
}
