# LyricaS

LyricaS is a client-side Minecraft mod that brings Spotify right into your game, adding a mini-player inside the inventory and a customizable HUD for lyrics.

## Disclaimer & Spotify API Notice
LyricaS is an independent fan-made mod and isn't affiliated with, endorsed, sponsored or officially connected to Spotify. "Spotify" and all related logos, trademarks and assets belong to their respective owners.

This project talks to the Spotify Web API using a personal **Spotify for Developers Client ID** configured by the user via local OAuth 2.0 callback:
* AI as been used to help me understand neo forge and to find the APIs, it has not been used to write any code, and all code is written by me.
* The mod never asks for your Spotify password. Login happens directly through Spotify in your browser.
* Your Client ID and mod settings are saved locally by NeoForge, usually at `config/lyricas-client.toml` inside your game directory (in a dev environment it'll be `run/config/lyricas-client.toml`). Any `.bak` files are just automatic backups, not where the data lives exclusively.
* Access and refresh tokens stay in memory during your session. Requests go straight to Spotify's servers, and images like album covers and avatars are fetched from the URLs Spotify returns.
* Using a Developer Client ID means the mod is subject to Spotify's rate limits, Development Mode restrictions and Terms of Service.
* comments are added to help understand if there is an issue for privacy or security, but the mod is open source, you can check the code yourself. If you have any concerns, please reach out to me on Discord `mikblast` or GitHub `mikdod2004-prog`.
* if you installed the mod outside curse forge, please check the mod's source code yourself to make sure it is safe to use. I cannot guarantee that any third-party distribution is safe or unmodified.

## Features
* Connect to Spotify using your own Client ID and OAuth 2.0 auth.
* Inventory mini-player showing album art, track title, artist, playlist name and progress bar.
* Playback controls to pause, resume, skip tracks and seek through the song (whenever Spotify allows it).
* Hover tooltips so you can read full track/artist names when they get cut off.
* Works in Survival, Creative, Adventure and Spectator. On smaller windows the player might hide itself to avoid overlapping UI stuff.
* Customizable HUD with HEX color, text size, font picker, live preview and horizontal scrolling.
* Searchable font dropdown featuring the default Minecraft font and TTF fonts bundled directly inside the mod JAR (JetBrains Mono, Fira Code, Inconsolata).
* Local config saving so your settings actually stick between sessions.

## Requirements
* Minecraft 1.21.1
* NeoForge 21.1.268
* Java 21
* An internet connection (obviously, for Spotify)
* A Spotify account and an app set up on Spotify for Developers
* Spotify Premium + an active Spotify device for playback controls (subject to API limits)

Since this is strictly client-side, you don't need to install it on a server.

## Installation
1. Install NeoForge for Minecraft 1.21.1.
2. Drop the LyricaS `.jar` file into your Minecraft `mods` folder.
3. Launch the game.

## Connecting to Spotify
1. Create a new app in the Spotify for Developers dashboard.
2. Add this exact URL to your app's Redirect URIs:
   `http://127.0.0.1:8888/callback`
3. From the Minecraft main menu, open the Spotify button and paste your app's Client ID.
4. Approve the permissions in your browser.

Make sure local port `8888` is free while authenticating. If your app is in Development Mode, your Spotify account needs to follow Spotify's rules for dev apps (e.g., being added to the user list).

## APIs & Services Used
* **Spotify Web API**: profile info, playback state/controls, track and playlist metadata.
* **Spotify Accounts API**: OAuth 2.0 auth with PKCE and token refresh.
* **NeoForge API**: hooking the mod into Minecraft.
* **Drawing for HUD: pixilart**
* **HUD fonts: fonts bundled with IntelliJ IDEA**