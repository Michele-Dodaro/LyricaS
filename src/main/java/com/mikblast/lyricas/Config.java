package com.mikblast.lyricas;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Defines, loads, and saves the client settings for lyrics display and Spotify connection. */
@EventBusSubscriber(modid = LyricaS.MODID)
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    
    private static final ModConfigSpec.IntValue TEXT_COLOR = BUILDER
            .comment("Text color in hexadecimal RGB format (e.g. 16777215 for white, 1947988 for Spotify green)")
            .defineInRange("textColor", 0xFFFFFF, 0x000000, 0xFFFFFF);

    private static final ModConfigSpec.DoubleValue TEXT_SCALE = BUILDER
            .comment("Scale factor for the lyrics text size")
            .defineInRange("textScale", 1.0, 0.5, 3.0);

    private static final ModConfigSpec.IntValue HUD_Y_OFFSET = BUILDER
            .comment("Vertical offset in pixels from the top of the screen")
            .defineInRange("hudYOffset", 10, 0, 500);

    private static final ModConfigSpec.BooleanValue LYRICS_ENABLED = BUILDER
            .comment("Show the lyrics on the HUD")
            .define("lyricsEnabled", true);

    private static final ModConfigSpec.BooleanValue LYRICS_AT_TOP = BUILDER
            .comment("Show the lyrics at the top of the screen (true) or at the bottom (false)")
            .define("lyricsAtTop", true);

    private static final ModConfigSpec.ConfigValue<String> SELECTED_FONT = BUILDER
            .comment("Selected font resource ID (e.g. minecraft:default or lyricas:jetbrains_mono)")
            .define("selectedFont", "minecraft:default");

    private static final ModConfigSpec.ConfigValue<String> SPOTIFY_CLIENT_ID = BUILDER
            .comment("Client ID of your own Spotify developer app")
            .define("spotifyClientId", "");

    static final ModConfigSpec SPEC = BUILDER.build();

    public static int textColor = 0xFFFFFF;
    public static float textScale = 1.0f;
    public static int hudYOffset = 10;
    public static boolean lyricsEnabled = true;
    public static boolean lyricsAtTop = true;
    public static String selectedFont = "minecraft:default";
    public static String spotifyClientId = "";

    public record FontOption(String name, String id) {
    }

    public static final List<FontOption> AVAILABLE_FONTS = List.of(
            new FontOption("Default", "minecraft:default"),
            new FontOption("Uniform", "minecraft:uniform"),
            new FontOption("Alt", "minecraft:alt"),
            new FontOption("JetBrains Mono", "lyricas:jetbrains_mono"),
            new FontOption("Fira Code", "lyricas:fira_code"),
            new FontOption("Inconsolata", "lyricas:inconsolata")
    );

    public static ResourceLocation selectedFontId() {
        ResourceLocation id = ResourceLocation.tryParse(selectedFont);
        return id != null ? id : ResourceLocation.withDefaultNamespace("default");
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        
        textColor = TEXT_COLOR.get();
        textScale = TEXT_SCALE.get().floatValue();
        hudYOffset = HUD_Y_OFFSET.get();
        lyricsEnabled = LYRICS_ENABLED.get();
        lyricsAtTop = LYRICS_AT_TOP.get();
        selectedFont = SELECTED_FONT.get();
        spotifyClientId = SPOTIFY_CLIENT_ID.get();
    }
    
    public static void save() {
        TEXT_COLOR.set(textColor);
        TEXT_SCALE.set((double) textScale);
        HUD_Y_OFFSET.set(hudYOffset);
        LYRICS_ENABLED.set(lyricsEnabled);
        LYRICS_AT_TOP.set(lyricsAtTop);
        SELECTED_FONT.set(selectedFont);
        SPOTIFY_CLIENT_ID.set(spotifyClientId);
        SPEC.save();
    }

}