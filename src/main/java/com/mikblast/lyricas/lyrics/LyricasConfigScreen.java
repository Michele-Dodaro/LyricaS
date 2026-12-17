package com.mikblast.lyricas.lyrics;

import com.mikblast.lyricas.Config;
import com.mikblast.lyricas.ModConfigData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public class LyricasConfigScreen extends Screen {
    private final Screen parent;
    private EditBox hexInput;

    
    private static final List<String> AVAILABLE_FONTS = List.of(
            "minecraft:default",
            "minecraft:uniform",
            "minecraft:alt"
    );

    public LyricasConfigScreen(Screen parent) {
        super(Component.literal("Impostazioni Lyricas"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int startY = 35;

        
        this.hexInput = new EditBox(this.font, centerX - 60, startY + 27, 120, 20, Component.literal("Colore HEX"));
        this.hexInput.setMaxLength(7);
        this.hexInput.setFilter(value -> value.matches("#?[0-9a-fA-F]{0,6}"));
        this.hexInput.setValue(String.format("#%06X", Config.textColor));
        this.hexInput.setResponder(value -> {
            String clean = value.startsWith("#") ? value.substring(1) : value;
            if (clean.length() == 6) {
                Config.textColor = Integer.parseInt(clean, 16);
            }
        });
        this.addRenderableWidget(this.hexInput);

        
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            Config.textScale = Math.max(0.5f, Math.round((Config.textScale - 0.1f) * 10f) / 10f);
        }).bounds(centerX - 60, startY + 63, 30, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            Config.textScale = Math.min(2.5f, Math.round((Config.textScale + 0.1f) * 10f) / 10f);
        }).bounds(centerX + 30, startY + 63, 30, 20).build());

        
        this.addRenderableWidget(CycleButton.<String>builder(fontId -> Component.literal(fontId.replace("minecraft:", "")))
                .withValues(AVAILABLE_FONTS)
                .withInitialValue(Config.selectedFont)
                .create(centerX - 80, startY + 91, 160, 20, Component.literal("Font"),
                        (button, value) -> Config.selectedFont = value));

        this.addRenderableWidget(Button.builder(
                Component.literal("Scorrimento: " + (Config.enableScrolling ? "ON" : "OFF")), btn -> {
                    Config.enableScrolling = !Config.enableScrolling;
                    btn.setMessage(Component.literal("Scorrimento: " + (Config.enableScrolling ? "ON" : "OFF")));
                }).bounds(centerX - 80, startY + 117, 160, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Fatto"), btn -> {
            this.onClose();
        }).bounds(centerX - 50, this.height - 35, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        int startY = 35;

        
        guiGraphics.drawCenteredString(this.font, this.title, centerX, 15, 0xFFFFFF);
        String account = ModConfigData.NO_CONNECTED_ACCOUNT.equals(ModConfigData.connectedAccount)
                ? "No account connected" : ModConfigData.connectedAccount;
        guiGraphics.drawCenteredString(this.font, "Account: " + account, centerX, startY, 0x55FF55);

        guiGraphics.drawCenteredString(this.font, "Colore HEX:", centerX, startY + 15, 0xAAAAAA);
        guiGraphics.drawCenteredString(this.font, Config.textScale + "x", centerX, startY + 69, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font, "Dimensione testo:", centerX, startY + 51, 0xAAAAAA);

        
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(centerX, startY + 141, 0);
        guiGraphics.pose().scale(Config.textScale, Config.textScale, 1.0f);

        ResourceLocation fontLoc = ResourceLocation.parse(Config.selectedFont);
        Component preview = Component.literal("Anteprima testo")
                .withStyle(Style.EMPTY.withFont(fontLoc).withColor(Config.textColor));

        guiGraphics.drawCenteredString(this.font, preview, 0, 0, Config.textColor);
        guiGraphics.pose().popPose();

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