package com.mikblast.lyricas.client;

import com.mikblast.lyricas.Config;
import com.mikblast.lyricas.LyricaS;
import com.mikblast.lyricas.lyrics.LyricsManager;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = LyricaS.MODID, value = Dist.CLIENT)
public class ClientHudHandler {

    public static final ResourceLocation LYRICS_LAYER = ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "lyrics_overlay");

    public static ResourceLocation selectedFontId() {
        ResourceLocation id = Config.selectedFontId();
        boolean customFont = Config.AVAILABLE_FONTS.stream()
                .anyMatch(option -> option.id().equals(id.toString()) && id.getNamespace().equals(LyricaS.MODID));
        if (customFont && Minecraft.getInstance().getResourceManager()
                .getResource(id.withPath("font/" + id.getPath() + ".ttf")).isEmpty()) {
            return ResourceLocation.withDefaultNamespace("default");
        }
        return id;
    }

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

        
        Component textComponent = Component.literal(line).withStyle(Style.EMPTY.withFont(selectedFontId()));

        int screenWidth = mc.getWindow().getGuiScaledWidth();
        float scale = Config.textScale;
        int textWidth = mc.font.width(textComponent);
        int y = Config.hudYOffset;

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();

        
        if (Config.enableScrolling && textWidth * scale > Config.maxTextWidth) {
            int boxWidth = Config.maxTextWidth;
            int boxX = (screenWidth - boxWidth) / 2;
            int boxHeight = (int) Math.ceil(mc.font.lineHeight * scale) + 2;

            guiGraphics.enableScissor(boxX, y, boxX + boxWidth, y + boxHeight);

            float cycleWidth = textWidth + 40; 
            float offset = (System.currentTimeMillis() / 1000.0f * Config.scrollSpeed) % cycleWidth;

            poseStack.translate(boxX - offset * scale, y, 0);
            poseStack.scale(scale, scale, 1.0f);
            guiGraphics.drawString(mc.font, textComponent, 0, 0, Config.textColor, true);

            poseStack.translate(cycleWidth, 0, 0);
            guiGraphics.drawString(mc.font, textComponent, 0, 0, Config.textColor, true);

            guiGraphics.disableScissor();
        } else {
            float x = (screenWidth - (textWidth * scale)) / 2.0f;
            poseStack.translate(x, y, 0);
            poseStack.scale(scale, scale, 1.0f);
            guiGraphics.drawString(mc.font, textComponent, 0, 0, Config.textColor, true);
        }

        poseStack.popPose();
    }
}