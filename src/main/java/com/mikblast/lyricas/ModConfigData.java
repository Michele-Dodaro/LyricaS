package com.mikblast.lyricas;

import net.minecraft.resources.ResourceLocation;

/** Holds the Spotify account name and profile image displayed by the client UI. */
public class ModConfigData {
    public static final String NO_CONNECTED_ACCOUNT = "No account connected";
    public static String connectedAccount = NO_CONNECTED_ACCOUNT;
    public static ResourceLocation profileImage = null;
    public static String profileImageUrl = "";
}