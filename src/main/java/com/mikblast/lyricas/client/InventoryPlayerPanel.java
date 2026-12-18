package com.mikblast.lyricas.client;

import com.mikblast.lyricas.LyricaS;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** Draws and handles the compact Spotify player next to the inventory. */
public final class InventoryPlayerPanel {
    private static final ResourceLocation PLAY = icon("play.png");
    private static final ResourceLocation PAUSE = icon("pause.png");
    private static final ResourceLocation BACK = icon("back.png");
    private static final ResourceLocation FORWARD = icon("forward.png");
    private static final ResourceLocation[] VOLUME_ICONS = {icon("volume.0.png"), icon("volume.1.png"), icon("volume.2.png")};
    private static final int VOLUME_ICON_TEXTURE_SIZE = 48;
    private static final int VOLUME_ICON_SIZE = 12;
    private static final int ICON_TEXTURE_SIZE = 64;
    private static final int VOLUME_TRACK_WIDTH = 4;
    private static final int VOLUME_TRACK_TOP = 6;
    private static final int VOLUME_TRACK_HEIGHT = 34;
    private static final int VOLUME_COLUMN_WIDTH = 16;

    private static final int PANEL_WIDTH = 120;
    private static final int PANEL_HEIGHT = 84;
    private static final int MIN_AVAILABLE_WIDTH = 72;
    private static final int GAP = 2;
    private static final int BUTTON_SIZE = 14;
    private static final int BUTTON_SPACING = 4;
    private static final int BAR_HEIGHT = 4;
    private static final int COVER_SIZE = 30;
    private static final int HANDLE_WIDTH = 6;
    private static final int OPEN_BUTTON_HEIGHT = 20;
    private static final Button OPEN_SPOTIFY = Button.builder(Component.literal("Open Spotify"),
            button -> Util.getPlatform().openUri("https://open.spotify.com/"))
            .bounds(0, 0, MIN_AVAILABLE_WIDTH - 8, OPEN_BUTTON_HEIGHT).build();
    private static AbstractContainerScreen<?> dragScreen;
    private static String dragTrackId = "";
    private static long dragDurationMs;
    private static long dragPositionMs;
    private static AbstractContainerScreen<?> volumeDragScreen;

    private InventoryPlayerPanel() {
    }

    private record Layout(int x, int y, int width) {
        int buttonY() {
            return y + 38;
        }

        int backX() {
            return x + (width - (3 * BUTTON_SIZE + 2 * BUTTON_SPACING)) / 2;
        }

        int playX() {
            return backX() + BUTTON_SIZE + BUTTON_SPACING;
        }

        int forwardX() {
            return playX() + BUTTON_SIZE + BUTTON_SPACING;
        }

        int barX() {
            return x + 8;
        }

        int barWidth() {
            return width - 16;
        }

        int barY() {
            return y + 58;
        }

        int volumeCenterX() {
            return x + width - VOLUME_COLUMN_WIDTH / 2 - 3;
        }

        int volumeTop() {
            return y + VOLUME_TRACK_TOP;
        }

        int volumeIconY() {
            return volumeTop() + VOLUME_TRACK_HEIGHT + 2;
        }
    }

    private static Layout layout(AbstractContainerScreen<?> screen) {
        if (screen.width < MIN_AVAILABLE_WIDTH || screen.height < PANEL_HEIGHT) {
            return null;
        }
        int rightX = screen.getGuiLeft() + screen.getXSize() + GAP;
        int rightWidth = screen.width - rightX;
        int leftWidth = screen.getGuiLeft() - GAP;
        int effects = Minecraft.getInstance().player == null ? 0
                : Minecraft.getInstance().player.getActiveEffects().size();
        int y = Math.clamp(screen.getGuiTop(), 0, screen.height - PANEL_HEIGHT);
        int x;
        int width;
        if (rightWidth >= MIN_AVAILABLE_WIDTH && (effects == 0 || screen.getGuiTop() >= PANEL_HEIGHT + GAP)) {
            x = rightX;
            width = Math.min(PANEL_WIDTH, rightWidth);
            if (effects > 0) {
                y = screen.getGuiTop() - GAP - PANEL_HEIGHT;
            }
        } else if (leftWidth >= MIN_AVAILABLE_WIDTH) {
            width = Math.min(PANEL_WIDTH, leftWidth);
            x = screen.getGuiLeft() - GAP - width;
        } else {
            // Never obscure inventory slots or active effects on small screens.
            return null;
        }
        return new Layout(x, y, width);
    }

    public static void render(AbstractContainerScreen<?> screen, GuiGraphics graphics, int mouseX, int mouseY) {
        Layout layout = layout(screen);
        if (layout == null) {
            cancelDrag();
            return;
        }
        SpotifyPlayerClient.pollIfDue();
        SpotifyPlayerClient.PlayerState state = SpotifyPlayerClient.getState();
        if (dragScreen != null && !isCurrentDrag(screen, state)) {
            cancelDrag();
        }
        boolean enabled = state.available() && !state.controlsDenied();

        drawBackground(graphics, layout);
        if (!SpotifyPlayerClient.isAuthenticated() || !state.available()) {
            SpotifyAlbumArtLoader.get("");
            SpotifyPlaylistLoader.get("");
            positionOpenButton(layout);
            OPEN_SPOTIFY.render(graphics, mouseX, mouseY, 0.0F);
            return;
        }
        ResourceLocation cover = SpotifyAlbumArtLoader.get(state.imageUrl());
        int coverX = layout.x() + 5;
        int coverY = layout.y() + 4;
        graphics.fill(coverX, coverY, coverX + COVER_SIZE, coverY + COVER_SIZE, 0xFF303030);
        if (cover != null) {
            graphics.blit(cover, coverX, coverY, 0, 0, COVER_SIZE, COVER_SIZE, COVER_SIZE, COVER_SIZE);
        }
        int titleX = coverX + COVER_SIZE + 4;
        int titleWidth = layout.x() + layout.width() - 4 - VOLUME_COLUMN_WIDTH - titleX;
        var font = Minecraft.getInstance().font;
        String playlistName = SpotifyPlayerClient.getPlaylistName(state);
        boolean hasPlaylistName = !playlistName.isBlank();
        if (hasPlaylistName) {
            drawText(graphics, playlistName, titleX, layout.y() + 4, titleWidth, 0xFFAAAAAA);
        }
        drawText(graphics, state.title(), titleX, layout.y() + (hasPlaylistName ? 14 : 9), titleWidth, 0xFFFFFFFF);
        drawText(graphics, state.artists(), titleX, layout.y() + (hasPlaylistName ? 24 : 19), titleWidth, 0xFFAAAAAA);

        float alpha = enabled ? 1.0F : 0.4F;
        drawIcon(graphics, BACK, layout.backX(), layout.buttonY(), enabled && isOver(mouseX, mouseY, layout.backX(), layout.buttonY()), alpha);
        drawIcon(graphics, state.playing() ? PAUSE : PLAY, layout.playX(), layout.buttonY(),
                enabled && isOver(mouseX, mouseY, layout.playX(), layout.buttonY()), alpha);
        drawIcon(graphics, FORWARD, layout.forwardX(), layout.buttonY(), enabled && isOver(mouseX, mouseY, layout.forwardX(), layout.buttonY()), alpha);

        drawVolume(graphics, layout, enabled);

        int barX = layout.barX();
        int barY = layout.barY();
        int barWidth = layout.barWidth();
        graphics.fill(barX, barY, barX + barWidth, barY + BAR_HEIGHT, 0xFF303030);
        long progress = dragScreen == screen ? dragPositionMs : state.estimatedProgressMs();
        float fraction = state.durationMs() <= 0 ? 0.0F
                : Math.clamp((float) progress / state.durationMs(), 0.0F, 1.0F);
        int filled = Math.round(barWidth * fraction);
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, enabled ? 0xFF1DB954 : 0xFF2A6B42);
        }
        int handleX = barX + Math.round((barWidth - HANDLE_WIDTH) * fraction);
        drawHandle(graphics, handleX, barY - 2, SpotifyPlayerClient.canSeek(state) || dragScreen == screen);
        String elapsed = formatTime(progress);
        String duration = formatTime(state.durationMs());
        int timeY = barY + 9;
        graphics.drawString(font, elapsed, barX, timeY, 0xFFFFFFFF, false);
        graphics.drawString(font, duration, barX + barWidth - font.width(duration), timeY, 0xFFFFFFFF, false);

        String hoveredText = null;
        if (hasPlaylistName && isOverText(mouseX, mouseY, titleX, layout.y() + 4, titleWidth, playlistName)) {
            hoveredText = playlistName;
        } else if (isOverText(mouseX, mouseY, titleX, layout.y() + (hasPlaylistName ? 14 : 9), titleWidth, state.title())) {
            hoveredText = state.title();
        } else if (isOverText(mouseX, mouseY, titleX, layout.y() + (hasPlaylistName ? 24 : 19), titleWidth, state.artists())) {
            hoveredText = state.artists();
        }
        if (hoveredText != null && !hoveredText.isBlank()) {
            graphics.renderTooltip(font, font.split(Component.literal(hoveredText), Math.max(1, screen.width - 16)),
                    mouseX, mouseY);
        }
    }

    /** Returns true if the click was consumed by the panel. */
    public static boolean mouseClicked(AbstractContainerScreen<?> screen, double mouseX, double mouseY, int button) {
        Layout layout = layout(screen);
        if (layout == null || button != 0) {
            return false;
        }
        boolean overPanel = mouseX >= layout.x() && mouseX < layout.x() + layout.width()
                && mouseY >= layout.y() && mouseY < layout.y() + PANEL_HEIGHT;
        if (!overPanel) {
            return false;
        }
        SpotifyPlayerClient.PlayerState state = SpotifyPlayerClient.getState();
        if (!SpotifyPlayerClient.isAuthenticated() || !state.available()) {
            positionOpenButton(layout);
            OPEN_SPOTIFY.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        if (state.controlsDenied()) {
            return true;
        }
        if (SpotifyPlayerClient.getVolumePercent() >= 0 && isOverVolume(layout, mouseX, mouseY)) {
            volumeDragScreen = screen;
            updateVolume(layout, mouseY, false);
            return true;
        }
        if (SpotifyPlayerClient.canSeek(state) && mouseX >= layout.barX() - 3
                && mouseX <= layout.barX() + layout.barWidth() + 3
                && mouseY >= layout.barY() - 3 && mouseY < layout.barY() + BAR_HEIGHT + 3) {
            dragScreen = screen;
            dragTrackId = state.trackId();
            dragDurationMs = state.durationMs();
            updateDrag(layout, mouseX);
            return true;
        }
        Runnable action = null;
        if (isOver(mouseX, mouseY, layout.backX(), layout.buttonY())) {
            action = SpotifyPlayerClient::previousTrack;
        } else if (isOver(mouseX, mouseY, layout.playX(), layout.buttonY())) {
            action = SpotifyPlayerClient::togglePlayback;
        } else if (isOver(mouseX, mouseY, layout.forwardX(), layout.buttonY())) {
            action = SpotifyPlayerClient::nextTrack;
        }
        if (action != null) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            action.run();
        }
        return true;
    }

    public static boolean mouseDragged(AbstractContainerScreen<?> screen, double mouseX, double mouseY, int button) {
        if (button == 0 && volumeDragScreen == screen) {
            Layout volumeLayout = layout(screen);
            if (volumeLayout == null) {
                volumeDragScreen = null;
            } else {
                updateVolume(volumeLayout, mouseY, false);
            }
            return true;
        }
        if (button != 0 || dragScreen != screen) {
            return false;
        }
        Layout layout = layout(screen);
        if (layout == null || !isCurrentDrag(screen, SpotifyPlayerClient.getState())) {
            cancelDrag();
        } else {
            updateDrag(layout, mouseX);
        }
        return true;
    }

    public static boolean mouseReleased(AbstractContainerScreen<?> screen, double mouseX, double mouseY, int button) {
        if (button == 0 && volumeDragScreen == screen) {
            Layout volumeLayout = layout(screen);
            if (volumeLayout != null) {
                updateVolume(volumeLayout, mouseY, true);
            }
            volumeDragScreen = null;
            return true;
        }
        if (button != 0 || dragScreen != screen) {
            return false;
        }
        Layout layout = layout(screen);
        if (layout != null && isCurrentDrag(screen, SpotifyPlayerClient.getState())) {
            updateDrag(layout, mouseX);
            SpotifyPlayerClient.seek(dragPositionMs, dragTrackId);
        }
        cancelDrag();
        return true;
    }

    public static void cancelDrag() {
        volumeDragScreen = null;
        dragScreen = null;
        dragTrackId = "";
        dragDurationMs = 0;
        dragPositionMs = 0;
    }

    private static boolean isCurrentDrag(AbstractContainerScreen<?> screen, SpotifyPlayerClient.PlayerState state) {
        return dragScreen == screen && SpotifyPlayerClient.canSeek(state)
                && dragTrackId.equals(state.trackId()) && dragDurationMs == state.durationMs();
    }

    private static void updateDrag(Layout layout, double mouseX) {
        double fraction = Math.clamp((mouseX - layout.barX() - HANDLE_WIDTH / 2.0)
                / (layout.barWidth() - HANDLE_WIDTH), 0.0, 1.0);
        dragPositionMs = Math.round(fraction * dragDurationMs);
    }

    private static boolean isOverVolume(Layout layout, double mouseX, double mouseY) {
        return mouseX >= layout.volumeCenterX() - 5 && mouseX <= layout.volumeCenterX() + 5
                && mouseY >= layout.volumeTop() - 3 && mouseY <= layout.volumeTop() + VOLUME_TRACK_HEIGHT + 3;
    }

    private static void updateVolume(Layout layout, double mouseY, boolean finalValue) {
        double fraction = Math.clamp(1.0 - (mouseY - layout.volumeTop()) / VOLUME_TRACK_HEIGHT, 0.0, 1.0);
        SpotifyPlayerClient.setVolume((int) Math.round(fraction * 100), finalValue);
    }

    private static void drawVolume(GuiGraphics graphics, Layout layout, boolean enabled) {
        int volume = SpotifyPlayerClient.getVolumePercent();
        boolean available = volume >= 0 && enabled;
        int shown = Math.max(0, volume);
        int trackX = layout.volumeCenterX() - VOLUME_TRACK_WIDTH / 2;
        int top = layout.volumeTop();
        int bottom = top + VOLUME_TRACK_HEIGHT;
        graphics.fill(trackX, top, trackX + VOLUME_TRACK_WIDTH, bottom, 0xFF303030);
        int filled = Math.round(VOLUME_TRACK_HEIGHT * shown / 100.0F);
        if (filled > 0) {
            graphics.fill(trackX, bottom - filled, trackX + VOLUME_TRACK_WIDTH, bottom,
                    available ? 0xFF1DB954 : 0xFF2A6B42);
        }
        int handleY = bottom - filled;
        int handleLeft = layout.volumeCenterX() - 4;
        graphics.fill(handleLeft, handleY - 1, handleLeft + 8, handleY + 2, available ? 0xFFCCCCCC : 0xFF777777);

        int iconIndex = shown == 0 ? 0 : shown < 50 ? 1 : 2;
        graphics.setColor(1.0F, 1.0F, 1.0F, available ? 1.0F : 0.4F);
        graphics.blit(VOLUME_ICONS[iconIndex], layout.volumeCenterX() - VOLUME_ICON_SIZE / 2, layout.volumeIconY(),
                VOLUME_ICON_SIZE, VOLUME_ICON_SIZE, 0.0F, 0.0F, VOLUME_ICON_TEXTURE_SIZE, VOLUME_ICON_TEXTURE_SIZE,
                VOLUME_ICON_TEXTURE_SIZE, VOLUME_ICON_TEXTURE_SIZE);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static String formatTime(long milliseconds) {
        long seconds = Math.max(0, milliseconds) / 1000;
        return (seconds / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }

    private static void drawHandle(GuiGraphics graphics, int x, int y, boolean enabled) {
        int light = enabled ? 0xFFCCCCCC : 0xFF777777;
        int middle = enabled ? 0xFF888888 : 0xFF555555;
        int dark = enabled ? 0xFF444444 : 0xFF333333;
        graphics.fill(x, y, x + HANDLE_WIDTH, y + 8, dark);
        graphics.fill(x, y, x + HANDLE_WIDTH - 1, y + 7, light);
        graphics.fill(x + 1, y + 1, x + HANDLE_WIDTH - 1, y + 7, middle);
    }

    private static void drawBackground(GuiGraphics graphics, Layout layout) {
        int x = layout.x();
        int y = layout.y();
        int right = x + layout.width();
        int bottom = y + PANEL_HEIGHT;
        graphics.fill(x, y, right, bottom, 0xFF101010);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF777777);
        graphics.fill(x + 2, y + 2, right - 2, bottom - 2, 0xFF373737);
        graphics.fill(x + 3, y + 3, right - 3, bottom - 3, 0xFF202020);
    }

    private static void positionOpenButton(Layout layout) {
        OPEN_SPOTIFY.setWidth(layout.width() - 8);
        OPEN_SPOTIFY.setPosition(layout.x() + 4, layout.y() + (PANEL_HEIGHT - OPEN_BUTTON_HEIGHT) / 2);
    }

    private static void drawText(GuiGraphics graphics, String text, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        if (font.width(text) > width) {
            String ellipsis = "...";
            text = font.plainSubstrByWidth(text, Math.max(0, width - font.width(ellipsis))) + ellipsis;
        }
        graphics.enableScissor(x, y, x + width, y + font.lineHeight);
        graphics.drawString(font, text, x, y, color, false);
        graphics.disableScissor();
    }

    private static boolean isOverText(int mouseX, int mouseY, int x, int y, int width, String text) {
        var font = Minecraft.getInstance().font;
        return mouseX >= x && mouseX < x + Math.min(width, font.width(text))
                && mouseY >= y && mouseY < y + font.lineHeight;
    }

    private static boolean isOver(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + BUTTON_SIZE && mouseY >= y && mouseY < y + BUTTON_SIZE;
    }

    private static void drawIcon(GuiGraphics graphics, ResourceLocation texture, int x, int y,
                                 boolean hovered, float alpha) {
        int size = hovered ? BUTTON_SIZE : BUTTON_SIZE - 2;
        int offset = (BUTTON_SIZE - size) / 2;
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(texture, x + offset, y + offset, size, size, 0.0F, 0.0F, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE,
                ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "gui/" + name);
    }
}
