package com.mikblast.lyricas.client;

import com.mikblast.lyricas.LyricaS;
import com.mikblast.lyricas.ModConfigData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Adds the Spotify login button and connected-account avatar to the Minecraft title screen. */
@EventBusSubscriber(modid = LyricaS.MODID, value = Dist.CLIENT)
public class TitleScreenHandler {
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen screen) {
            int menuY = screen.height / 4 + 32;
            boolean demo = Minecraft.getInstance().isDemo();
            int controlsY = menuY + (demo ? 84 : 106);
            int centerX = screen.width / 2;
            for (var listener : event.getListenersList()) {
                if (listener instanceof AbstractWidget widget && widget.getY() == controlsY
                        && (widget.getX() == centerX - 124 || widget.getX() == centerX - 100
                        || widget.getX() == centerX + 2 || widget.getX() == centerX + 104)) {
                    widget.setY(controlsY + 24);
                }
            }
            event.addListener(Button.builder(Component.literal("Spotify"),
                    button -> Minecraft.getInstance().setScreen(new SpotifyLoginScreen(screen)))
                    .bounds(centerX - 100, spotifyButtonY(screen), 200, 20).build());
        }
    }

    private static int spotifyButtonY(TitleScreen screen) {
        return screen.height / 4 + 32 + (Minecraft.getInstance().isDemo() ? 48 : 96);
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof TitleScreen screen) || ModConfigData.profileImage == null) {
            return;
        }

        int size = 20;
        int imageX = screen.width / 2 + 104;
        int imageY = spotifyButtonY(screen);
        if (imageX + size > screen.width || imageY + size > screen.height) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        event.getGuiGraphics().blit(ModConfigData.profileImage, imageX, imageY, 0, 0, size, size, size, size);
        RenderSystem.disableBlend();
    }
}
