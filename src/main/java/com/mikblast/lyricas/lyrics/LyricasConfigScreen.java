package com.mikblast.lyricas.lyrics;

import com.mikblast.lyricas.Config;
import com.mikblast.lyricas.ModConfigData;
import com.mikblast.lyricas.client.ClientHudHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/** Provides settings for lyric appearance and placement, including a searchable font selector. */
public class LyricasConfigScreen extends Screen {
    private final Screen parent;
    private EditBox hexInput;
    private EditBox fontSearch;
    private Button fontButton;
    private boolean fontDropdownOpen;
    private int fontScroll;
    private int dropdownY;
    private int visibleFontRows;
    private static final int FONT_WIDTH = 160;
    private static final int FONT_ROW_HEIGHT = 20;
    private static final int MAX_FONT_ROWS = 6;

    public LyricasConfigScreen(Screen parent) {
        super(Component.literal("LyricaS Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int startY = 35;

        
        this.hexInput = new EditBox(this.font, centerX - 60, startY + 27, 120, 20, Component.literal("HEX color"));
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

        
        this.fontDropdownOpen = false;
        this.fontButton = this.addRenderableWidget(Button.builder(Component.literal(selectedFontName()), button -> openFontDropdown())
                .bounds(centerX - 80, startY + 91, FONT_WIDTH, 20).build());
        this.fontSearch = new EditBox(this.font, centerX - 80, 0, FONT_WIDTH, 20, Component.literal("Search fonts"));
        this.fontSearch.setMaxLength(100);
        this.fontSearch.setResponder(value -> fontScroll = 0);

        this.addRenderableWidget(Button.builder(Component.literal(enabledLabel()), btn -> {
            Config.lyricsEnabled = !Config.lyricsEnabled;
            btn.setMessage(Component.literal(enabledLabel()));
        }).bounds(centerX - 80, startY + 117, 78, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal(positionLabel()), btn -> {
            Config.lyricsAtTop = !Config.lyricsAtTop;
            btn.setMessage(Component.literal(positionLabel()));
        }).bounds(centerX + 2, startY + 117, 78, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> {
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

        guiGraphics.drawCenteredString(this.font, "HEX color:", centerX, startY + 15, 0xAAAAAA);
        guiGraphics.drawCenteredString(this.font, Config.textScale + "x", centerX, startY + 69, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font, "Text size:", centerX, startY + 51, 0xAAAAAA);

        
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(centerX, startY + 141, 0);
        guiGraphics.pose().scale(Config.textScale, Config.textScale, 1.0f);

        Component preview = Component.literal("Text preview")
                .withStyle(Style.EMPTY.withFont(ClientHudHandler.selectedFontId()).withColor(Config.textColor));

        guiGraphics.drawCenteredString(this.font, preview, 0, 0, Config.textColor);
        guiGraphics.pose().popPose();

        if (fontDropdownOpen) {
            renderFontDropdown(guiGraphics, mouseX, mouseY, partialTick);
        }
    }

    private static String enabledLabel() {
        return "Lyrics: " + (Config.lyricsEnabled ? "ON" : "OFF");
    }

    private static String positionLabel() {
        return "Position: " + (Config.lyricsAtTop ? "Top" : "Bottom");
    }

    private String selectedFontName() {
        return Config.AVAILABLE_FONTS.stream()
                .filter(option -> option.id().equals(Config.selectedFont))
                .map(Config.FontOption::name).findFirst().orElse(Config.selectedFont);
    }

    private List<Config.FontOption> filteredFonts() {
        String query = fontSearch.getValue().toLowerCase(Locale.ROOT);
        return Config.AVAILABLE_FONTS.stream()
                .filter(option -> option.name().toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private void openFontDropdown() {
        int below = height - (fontButton.getY() + fontButton.getHeight());
        int above = fontButton.getY();
        boolean opensBelow = below >= above;
        int available = opensBelow ? below : above;
        visibleFontRows = Math.max(0, Math.min(MAX_FONT_ROWS, (available - 20) / FONT_ROW_HEIGHT));
        int dropdownHeight = 20 + visibleFontRows * FONT_ROW_HEIGHT;
        dropdownY = opensBelow ? fontButton.getY() + fontButton.getHeight() : fontButton.getY() - dropdownHeight;
        fontSearch.setPosition(fontButton.getX(), dropdownY);
        fontSearch.setValue("");
        fontScroll = 0;
        fontDropdownOpen = true;
        setFocused(null);
        fontSearch.setFocused(true);
    }

    private void closeFontDropdown() {
        fontDropdownOpen = false;
        fontSearch.setFocused(false);
    }

    private void renderFontDropdown(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        List<Config.FontOption> fonts = filteredFonts();
        fontScroll = Math.min(fontScroll, Math.max(0, fonts.size() - visibleFontRows));
        int x = fontButton.getX();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(x, dropdownY, x + FONT_WIDTH, dropdownY + 20 + visibleFontRows * FONT_ROW_HEIGHT, 0xFF202020);
        fontSearch.render(graphics, mouseX, mouseY, partialTick);
        for (int row = 0; row < visibleFontRows && fontScroll + row < fonts.size(); row++) {
            int y = dropdownY + 20 + row * FONT_ROW_HEIGHT;
            if (mouseX >= x && mouseX < x + FONT_WIDTH && mouseY >= y && mouseY < y + FONT_ROW_HEIGHT) {
                graphics.fill(x, y, x + FONT_WIDTH, y + FONT_ROW_HEIGHT, 0xFF505050);
            }
            graphics.drawString(font, fonts.get(fontScroll + row).name(), x + 5, y + 6, 0xFFFFFFFF, false);
        }
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (fontDropdownOpen) {
            int x = fontButton.getX();
            int bottom = dropdownY + 20 + visibleFontRows * FONT_ROW_HEIGHT;
            if (mouseX >= x && mouseX < x + FONT_WIDTH && mouseY >= dropdownY && mouseY < bottom) {
                if (button == 0 && mouseY >= dropdownY + 20) {
                    int index = fontScroll + (int) (mouseY - dropdownY - 20) / FONT_ROW_HEIGHT;
                    List<Config.FontOption> fonts = filteredFonts();
                    if (index < fonts.size()) {
                        Config.selectedFont = fonts.get(index).id();
                        fontButton.setMessage(Component.literal(fonts.get(index).name()));
                        closeFontDropdown();
                    }
                } else if (mouseY < dropdownY + 20) {
                    fontSearch.mouseClicked(mouseX, mouseY, button);
                }
            } else {
                closeFontDropdown();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (fontDropdownOpen) {
            if (mouseX >= fontButton.getX() && mouseX < fontButton.getX() + FONT_WIDTH
                    && mouseY >= dropdownY && mouseY < dropdownY + 20 + visibleFontRows * FONT_ROW_HEIGHT) {
                int maxScroll = Math.max(0, filteredFonts().size() - visibleFontRows);
                fontScroll = Math.clamp(fontScroll - (int) Math.signum(scrollY), 0, maxScroll);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (fontDropdownOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closeFontDropdown();
            } else {
                fontSearch.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return fontDropdownOpen ? fontSearch.charTyped(character, modifiers) : super.charTyped(character, modifiers);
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