package com.mikblast.lyricas.client;

import com.mikblast.lyricas.LyricaS;
import com.mikblast.lyricas.lyrics.LyricsManager;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Follows the Spotify track, loads its lyrics and keeps the HUD line in sync with playback. */
@EventBusSubscriber(modid = LyricaS.MODID, value = Dist.CLIENT)
public final class LyricsTracker {
    private static String requestedTrackId = "";

    private LyricsTracker() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        SpotifyPlayerClient.pollIfDue();
        SpotifyPlayerClient.PlayerState state = SpotifyPlayerClient.getState();
        if (!SpotifyPlayerClient.isAuthenticated() || !state.available() || state.trackId().isEmpty()) {
            if (!requestedTrackId.isEmpty()) {
                reset();
            }
            return;
        }
        if (!state.trackId().equals(requestedTrackId)) {
            requestLyrics(state);
        }
        LyricsManager.updateForProgress(state.estimatedProgressMs());
    }

    /** Drops lyrics state and the LRCLIB cache. Safe to call from any thread. */
    public static void reset() {
        LrcLibClient.clearCache();
        Minecraft.getInstance().execute(() -> {
            requestedTrackId = "";
            LyricsManager.clear();
        });
    }

    private static void requestLyrics(SpotifyPlayerClient.PlayerState state) {
        String trackId = state.trackId();
        requestedTrackId = trackId;
        LyricsManager.clear();
        String artist = state.artists().split(",")[0].strip();
        LrcLibClient.fetch(trackId, state.title(), artist, state.albumName(), Math.round(state.durationMs() / 1000.0))
                .thenAccept(lines -> Minecraft.getInstance().execute(() -> {
                    if (trackId.equals(requestedTrackId)) {
                        LyricsManager.setLines(lines);
                    }
                }));
    }
}
