package com.mikblast.spoticraft.client;

import com.mikblast.spoticraft.Spoticraft;
import com.mikblast.spoticraft.lyrics.LyricsManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = Spoticraft.MODID, value = Dist.CLIENT)
public class ClientHudHandler {

    public static final ResourceLocation LYRICS_LAYER = ResourceLocation.fromNamespaceAndPath(Spoticraft.MODID, "lyrics_overlay");

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, LYRICS_LAYER, (guiGraphics, deltaTracker) -> {
            renderLyrics(guiGraphics);
        });
    }

    private static void renderLyrics(GuiGraphics guiGraphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }

        String line = LyricsManager.getCurrentLine();
        if (line == null || line.isEmpty()) {
            return;
        }

        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int textWidth = mc.font.width(line);

        int x = (screenWidth - textWidth) / 2;
        int y = screenHeight - 58;

        guiGraphics.drawString(mc.font, line, x, y, 0xFFFFFF, true);
    }
}