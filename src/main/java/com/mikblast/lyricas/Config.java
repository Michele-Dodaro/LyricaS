package com.mikblast.lyricas;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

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

    private static final ModConfigSpec.BooleanValue ENABLE_SCROLLING = BUILDER
            .comment("Enable horizontal marquee scrolling for long lyric lines")
            .define("enableScrolling", false);

    private static final ModConfigSpec.IntValue SCROLL_SPEED = BUILDER
            .comment("Scrolling speed in pixels per second")
            .defineInRange("scrollSpeed", 40, 5, 200);

    private static final ModConfigSpec.IntValue MAX_TEXT_WIDTH = BUILDER
            .comment("Maximum width in pixels before text starts scrolling")
            .defineInRange("maxTextWidth", 260, 50, 1000);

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
    public static boolean enableScrolling = false;
    public static int scrollSpeed = 40;
    public static int maxTextWidth = 260;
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
            new FontOption("Iosevka", "lyricas:iosevka"),
            new FontOption("IBM Plex Mono", "lyricas:ibm_plex_mono"),
            new FontOption("Source Code Pro", "lyricas:source_code_pro"),
            new FontOption("Hack", "lyricas:hack"),
            new FontOption("Victor Mono", "lyricas:victor_mono"),
            new FontOption("Martian Mono", "lyricas:martian_mono"),
            new FontOption("Lilex", "lyricas:lilex"),
            new FontOption("Inconsolata", "lyricas:inconsolata"),
            new FontOption("Anonymous Pro", "lyricas:anonymous_pro")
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
        enableScrolling = ENABLE_SCROLLING.get();
        scrollSpeed = SCROLL_SPEED.get();
        maxTextWidth = MAX_TEXT_WIDTH.get();
        selectedFont = SELECTED_FONT.get();
        spotifyClientId = SPOTIFY_CLIENT_ID.get();
    }
    
    public static void save() {
        TEXT_COLOR.set(textColor);
        TEXT_SCALE.set((double) textScale);
        HUD_Y_OFFSET.set(hudYOffset);
        ENABLE_SCROLLING.set(enableScrolling);
        SCROLL_SPEED.set(scrollSpeed);
        MAX_TEXT_WIDTH.set(maxTextWidth);
        SELECTED_FONT.set(selectedFont);
        SPOTIFY_CLIENT_ID.set(spotifyClientId);
        SPEC.save();
    }

}