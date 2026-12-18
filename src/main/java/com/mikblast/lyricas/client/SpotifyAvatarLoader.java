package com.mikblast.lyricas.client;

import com.mikblast.lyricas.ModConfigData;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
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
import java.util.concurrent.atomic.AtomicLong;

/** Downloads Spotify profile images, converts them to circular textures, and releases replaced textures. */
public class SpotifyAvatarLoader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicLong REQUEST_ID = new AtomicLong();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public static void loadFromUrl(String imageUrl) {
        long requestId = REQUEST_ID.incrementAndGet();
        CompletableFuture.runAsync(() -> {
            try {
                URI uri = URI.create(imageUrl);
                if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
                    throw new IllegalArgumentException("Unsupported image URL scheme");
                }
                LOGGER.info("Downloading Spotify profile image from {}", imageUrl);
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(20)).GET().build();
                HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IOException("Image download failed with HTTP " + response.statusCode());
                }
                BufferedImage bufferedImage = ImageIO.read(new ByteArrayInputStream(response.body()));
                if (bufferedImage == null) {
                    throw new IOException("Unsupported Spotify profile image format");
                }
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                if (!ImageIO.write(makeCircular(bufferedImage), "png", png)) {
                    throw new IOException("No PNG image writer available");
                }
                LOGGER.info("Converted Spotify profile image from {} to PNG", imageUrl);
                NativeImage image = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
                Minecraft.getInstance().execute(() -> {
                    if (REQUEST_ID.get() != requestId) {
                        image.close();
                        return;
                    }
                    DynamicTexture texture;
                    try {
                        texture = new DynamicTexture(image);
                    } catch (RuntimeException exception) {
                        image.close();
                        LOGGER.error("Could not create the Spotify profile texture for {}", imageUrl, exception);
                        return;
                    }
                    try {
                        Minecraft minecraft = Minecraft.getInstance();
                        ResourceLocation previous = ModConfigData.profileImage;
                        ResourceLocation location = minecraft.getTextureManager().register("lyricas_spotify_avatar", texture);
                        ModConfigData.profileImage = location;
                        ModConfigData.profileImageUrl = imageUrl;
                        if (previous != null) {
                            minecraft.getTextureManager().release(previous);
                        }
                    } catch (RuntimeException exception) {
                        texture.close();
                        LOGGER.error("Could not register the Spotify profile image for {}", imageUrl, exception);
                    }
                });
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOGGER.error("Spotify profile image download interrupted for {}", imageUrl, exception);
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not download or decode the Spotify profile image from {}", imageUrl, exception);
            }
        });
    }

    private static BufferedImage makeCircular(BufferedImage source) {
        int size = Math.min(source.getWidth(), source.getHeight());
        int sourceX = (source.getWidth() - size) / 2;
        int sourceY = (source.getHeight() - size) / 2;
        BufferedImage avatar = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = avatar.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.fillOval(0, 0, size, size);
            graphics.setComposite(AlphaComposite.SrcIn);
            graphics.drawImage(source, 0, 0, size, size, sourceX, sourceY, sourceX + size, sourceY + size, null);
        } finally {
            graphics.dispose();
        }
        return avatar;
    }

    public static void clear() {
        REQUEST_ID.incrementAndGet();
        Minecraft minecraft = Minecraft.getInstance();
        if (ModConfigData.profileImage != null) {
            minecraft.getTextureManager().release(ModConfigData.profileImage);
        }
        ModConfigData.profileImage = null;
        ModConfigData.profileImageUrl = "";
    }
}
