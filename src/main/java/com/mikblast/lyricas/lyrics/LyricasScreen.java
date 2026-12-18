package com.mikblast.lyricas.lyrics;

import com.mikblast.lyricas.Config;
import com.mikblast.lyricas.LyricaS;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Displays the legacy LyricaS control screen for lyric visibility, position, and playback buttons. */
public class LyricasScreen extends Screen {

    
    private static final ResourceLocation PLAY_TEXTURE = ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "textures/gui/play.png");
    private static final ResourceLocation PAUSE_TEXTURE = ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "textures/gui/pause.png");

    private final Screen parent;
    private boolean isPlaying = false;

    public LyricasScreen(Screen parent) {
        super(Component.literal("LyricaS"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        
        this.addRenderableWidget(Button.builder(Component.literal("<<"), btn -> {
            
        }).bounds(centerX - 65, centerY - 20, 40, 20).build());

        
        Button playPauseButton = new Button(
                centerX - 10, centerY - 20, 20, 20, Component.empty(),
                btn -> {
                    isPlaying = !isPlaying;
                    
                },
                supplier -> supplier.get()
        ) {
            @Override
            protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
                ResourceLocation currentIcon = isPlaying ? PAUSE_TEXTURE : PLAY_TEXTURE;
                guiGraphics.blit(currentIcon, this.getX(), this.getY(), 0, 0, this.width, this.height, this.width, this.height);
            }
        };
        this.addRenderableWidget(playPauseButton);

        
        this.addRenderableWidget(Button.builder(Component.literal(">>"), btn -> {
            
        }).bounds(centerX + 25, centerY - 20, 40, 20).build());

        
        this.addRenderableWidget(Button.builder(Component.literal("Lyrics: " + (Config.lyricsEnabled ? "ON" : "OFF")), btn -> {
            Config.lyricsEnabled = !Config.lyricsEnabled;
            btn.setMessage(Component.literal("Lyrics: " + (Config.lyricsEnabled ? "ON" : "OFF")));
        }).bounds(centerX - 65, centerY + 10, 63, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Position: " + (Config.lyricsAtTop ? "Top" : "Bottom")), btn -> {
            Config.lyricsAtTop = !Config.lyricsAtTop;
            btn.setMessage(Component.literal("Position: " + (Config.lyricsAtTop ? "Top" : "Bottom")));
        }).bounds(centerX + 2, centerY + 10, 63, 20).build());

        
        this.addRenderableWidget(Button.builder(Component.literal("Close"), btn -> {
            this.onClose();
        }).bounds(centerX - 50, centerY + 45, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int panelWidth = 170;
        int panelHeight = 130;
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        guiGraphics.fill(left, top, left + panelWidth, top + panelHeight, 0xCC121212);
        guiGraphics.renderOutline(left, top, panelWidth, panelHeight, 0xFF1DB954);

        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, top + 12, 0x1DB954);

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        
        Config.save();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}