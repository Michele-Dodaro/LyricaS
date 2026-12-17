package com.mikblast.lyricas.client;

import com.mikblast.lyricas.Config;
import com.mikblast.lyricas.ModConfigData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SpotifyLoginScreen extends Screen {
    private final Screen parent;
    private Button connectButton;
    private Button disconnectButton;
    private Button backButton;
    private EditBox clientIdInput;

    public SpotifyLoginScreen(Screen parent) {
        super(Component.literal("Spotify Account"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 100;
        String clientId = this.clientIdInput == null ? Config.spotifyClientId : this.clientIdInput.getValue();

        this.clientIdInput = new EditBox(this.font, this.width / 2 - 135, 108, 270, 20,
                Component.literal("Spotify Client ID"));
        this.clientIdInput.setMaxLength(256);
        this.clientIdInput.setValue(clientId);
        this.addRenderableWidget(this.clientIdInput);
        this.connectButton = this.addRenderableWidget(Button.builder(Component.literal("Connect Account"), button -> connect())
                .bounds(x, 134, 98, 20).build());
        this.disconnectButton = this.addRenderableWidget(Button.builder(Component.literal("Disconnect"), button -> disconnect())
                .bounds(x + 102, 134, 98, 20).build());
        this.backButton = this.addRenderableWidget(Button.builder(Component.literal("Back"), button -> this.onClose())
                .bounds(this.width / 2 - 60, this.height - 25, 120, 20).build());
        updateButtons();
    }

    private void connect() {
        String clientId = this.clientIdInput.getValue().trim();
        if (!clientId.isEmpty()) {
            Config.spotifyClientId = clientId;
            Config.save();
        }
        SpotifyAuthManager.startAuth(clientId);
        updateButtons();
    }

    private void disconnect() {
        SpotifyAuthManager.logout();
        updateButtons();
    }

    @Override
    public void tick() {
        super.tick();
        updateButtons();
    }

    private void updateButtons() {
        boolean connected = !ModConfigData.NO_CONNECTED_ACCOUNT.equals(ModConfigData.connectedAccount);
        this.clientIdInput.visible = !connected;
        this.clientIdInput.setEditable(!SpotifyAuthManager.isAuthenticating());
        this.connectButton.visible = !connected;
        this.connectButton.active = !connected && !SpotifyAuthManager.isAuthenticating();
        this.disconnectButton.active = SpotifyAuthManager.isAuthenticating()
                || connected;
        this.disconnectButton.setX(connected ? this.width / 2 - 49 : this.width / 2 + 2);
        this.disconnectButton.setY(connected ? this.height / 2 + 24 : 134);
        if (this.backButton != null) {
            this.backButton.setMessage(Component.literal(connected ? "Torna al menu" : "Back"));
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        boolean connected = !ModConfigData.NO_CONNECTED_ACCOUNT.equals(ModConfigData.connectedAccount);
        guiGraphics.drawCenteredString(this.font, this.title, centerX,
                connected ? this.height / 2 - 100 : 8, 0xFFFFFF);
        if (connected) {
            if (ModConfigData.profileImage != null) {
                int size = Math.min(64, Math.min(this.width, this.height));
                if (size > 0) {
                    int x = Math.max(0, Math.min(centerX - size / 2, this.width - size));
                    int y = Math.max(0, Math.min(this.height / 2 - 82, this.height - size));
                    RenderSystem.enableBlend();
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    guiGraphics.blit(ModConfigData.profileImage, x, y, 0, 0, size, size, size, size);
                    RenderSystem.disableBlend();
                }
            }
            guiGraphics.drawCenteredString(this.font, "connected", centerX, this.height / 2 - 14, 0x1DB954);
            String account = this.font.plainSubstrByWidth(ModConfigData.connectedAccount, 180);
            guiGraphics.drawCenteredString(this.font, account, centerX, this.height / 2, 0xFFFFFF);
        } else {
            guiGraphics.drawCenteredString(this.font, "1. Create a Web API app at developer.spotify.com", centerX, 25, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, "2. Set its Redirect URI to:", centerX, 37, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, "http://127.0.0.1:8888/callback", centerX, 49, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, "3. Paste your Client ID below.", centerX, 61, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, "App owner needs Spotify Premium.", centerX, 76, 0xAAAAAA);
            guiGraphics.drawCenteredString(this.font, "Spotify Client ID", centerX, 96, 0x55FF55);
            guiGraphics.drawWordWrap(this.font, Component.literal(SpotifyAuthManager.getStatus()), centerX - 135, 161,
                    270, SpotifyAuthManager.hasError() ? 0xFF5555 : 0x55FF55);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

}
