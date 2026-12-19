# Kurtflix

A Netflix-style Android TV client for Jellyfin.

## Install on the TV box

Easiest: install the **Downloader** app on the TV and open this address (it never changes):

`https://github.com/lkurtovic/kurtflix/releases/latest/download/Kurtflix.apk`

Or manually:

1. Open the **Releases** page of this repository and download the newest `Kurtflix-0.1.x.apk`.
2. Copy it to the Android TV box (USB stick, or the *Send Files to TV* app) and open it with a file manager.
   The first time, Android asks to allow installing apps from that file manager. Allow it.
3. Open **Kurtflix**, enter your Jellyfin server address (e.g. `http://192.168.1.20:8096`) and pick your profile.

Every push to `main` builds a new APK automatically (GitHub Actions → *Build APK*).
New versions install over the old one; no need to uninstall.

## What's inside

| Part | Where |
| --- | --- |
| Jellyfin API client | `app/src/main/java/com/kurtflix/tv/data/JellyfinApi.kt` |
| Home / Shows / Movies / My List | `ui/home/` |
| Expanding cards, rows, billboard, side menu | `ui/components/` |
| Details page | `ui/details/` |
| Seasons & episodes | `ui/episodes/` |
| Search with on-screen keyboard | `ui/search/` |
| Server, profiles, sign-in | `ui/login/` |
| Video player (Media3/ExoPlayer) | `ui/player/PlayerActivity.kt` |

Built with Kotlin, Jetpack Compose, Media3 and Coil.

The signing key in `keystore/` is a debug key used only so updates install over each other.
