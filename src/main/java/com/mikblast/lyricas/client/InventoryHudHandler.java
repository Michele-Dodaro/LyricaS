package com.mikblast.lyricas.client;

import com.mikblast.lyricas.LyricaS;
import com.mikblast.lyricas.lyrics.LyricasConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Adds LyricaS settings and the Spotify playback panel to the player inventory screens. */
@EventBusSubscriber(modid = LyricaS.MODID, value = Dist.CLIENT)
public class InventoryHudHandler {

    private static final ResourceLocation LOGO_TEXTURE = ResourceLocation.fromNamespaceAndPath(LyricaS.MODID, "logo.png");
    private static Button lyricasButton;

    private static boolean isPlayerInventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    private static int buttonX(AbstractContainerScreen<?> screen) {
        return screen.getGuiLeft() + (screen instanceof CreativeModeInventoryScreen ? 175 : 128);
    }

    private static int buttonY(AbstractContainerScreen<?> screen) {
        return screen.getGuiTop() + (screen instanceof CreativeModeInventoryScreen ? 1 : 61);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!isPlayerInventory(event.getScreen())) {
            return;
        }
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) event.getScreen();
        
        lyricasButton = new Button(
                buttonX(screen), buttonY(screen), 20, screen instanceof CreativeModeInventoryScreen ? 16 : 18, Component.empty(),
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

        lyricasButton.visible = SpotifyPlayerClient.isAuthenticated();
        event.addListener(lyricasButton);
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (!isPlayerInventory(event.getScreen()) || lyricasButton == null) {
            return;
        }
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) event.getScreen();

        lyricasButton.visible = SpotifyPlayerClient.isAuthenticated();
        lyricasButton.setPosition(buttonX(screen), buttonY(screen));
        if (!lyricasButton.visible) {
            InventoryPlayerPanel.cancelDrag();
        }
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!isPlayerInventory(event.getScreen()) || !SpotifyPlayerClient.isAuthenticated()) {
            return;
        }
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) event.getScreen();
        InventoryPlayerPanel.render(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent
    public static void onMouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (isPlayerInventory(event.getScreen())
                && SpotifyPlayerClient.isAuthenticated()
                && event.getScreen() instanceof AbstractContainerScreen<?> screen
                && InventoryPlayerPanel.mouseClicked(screen, event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (isPlayerInventory(event.getScreen())
                && SpotifyPlayerClient.isAuthenticated()
                && event.getScreen() instanceof AbstractContainerScreen<?> screen
                && InventoryPlayerPanel.mouseDragged(screen, event.getMouseX(), event.getMouseY(), event.getMouseButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (isPlayerInventory(event.getScreen())
                && SpotifyPlayerClient.isAuthenticated()
                && event.getScreen() instanceof AbstractContainerScreen<?> screen
                && InventoryPlayerPanel.mouseReleased(screen, event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        if (isPlayerInventory(event.getScreen())) {
            InventoryPlayerPanel.cancelDrag();
        }
    }
}