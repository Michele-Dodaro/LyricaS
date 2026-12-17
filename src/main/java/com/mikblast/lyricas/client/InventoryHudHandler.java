package com.mikblast.lyricas.client;

import com.mikblast.lyricas.LyricaS;
import com.mikblast.lyricas.lyrics.LyricasConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = LyricaS.MODID, value = Dist.CLIENT)
public class InventoryHudHandler {

    private static final ResourceLocation LOGO_TEXTURE = ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "logo.png");
    private static Button lyricasButton;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }

        int buttonX = screen.getGuiLeft() + 128;
        int buttonY = screen.getGuiTop() + 61;

        
        lyricasButton = new Button(
                buttonX, buttonY, 20, 18, Component.empty(),
                btn -> Minecraft.getInstance().setScreen(new LyricasConfigScreen(screen)),
                supplier -> supplier.get()
        ) {
            @Override
            public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
                super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
                int iconSize = 14;
                int iconX = this.getX() + (this.width - iconSize) / 2;
                int iconY = this.getY() + (this.height - iconSize) / 2;
                guiGraphics.blit(LOGO_TEXTURE, iconX, iconY, 0, 0, iconSize, iconSize, iconSize, iconSize);
            }
        };

        event.addListener(lyricasButton);
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen) || lyricasButton == null) {
            return;
        }

        lyricasButton.setPosition(screen.getGuiLeft() + 128, screen.getGuiTop() + 61);
    }
}