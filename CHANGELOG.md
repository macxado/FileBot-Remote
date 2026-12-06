# Changelog

## 2.3.3
- Activity: moving several movies now logs one entry per movie (TV episodes of the same show stay together).
- Undo after a batch move still reverts everything and marks each entry as undone.
- Dialogs never grow taller than the screen: long content scrolls and the buttons are always visible.

## 2.3.2

- **About**: new *Source code on GitHub* link to this repository (releases, changelog and issues).
- README: logo, *Get it on Obtainium* badge, download button and screenshots.

Install or update: download `FileBotRemote-2.3.2.apk` below, or add `https://github.com/macxado/FileBot-Remote` to [Obtainium](https://github.com/ImranR98/Obtainium) to get updates automatically.

## 2.3.1

First public release.

**FileBot Remote** is an unofficial Android client for [FileBot Node](https://www.filebot.net/node.html): browse your server, identify TV shows and movies with TMDB, preview how FileBot will rename them and move them into your Plex / Jellyfin / Emby / Kodi library.

### Highlights

- **Folders**: remote file manager (browse, search, sort, select, rename, delete, move/copy with folder picker, new folder, details), pull to refresh.
- **Rename**: one search for TV shows and movies with posters, backdrops and TMDB ratings; episode lists by season (Airdate / DVD / Absolute, Spanish / English); rename a folder in place from the episode list or a pasted list; rename movie files and folders in place.
- **Review & move**: FileBot dry run per item with poster and synopsis, loose episodes grouped, unmatched videos listed, change match / type / episodes, **Test**, **Move** with optional cleanup of empty source folders, **Undo**.
- **Activity**: log of every operation with artwork, per-file results and undo.
- **Settings**: server with connection test, library folders and naming presets with templates, optional TMDB key, appearance (Material You, light/dark/AMOLED, glass effect), backup export/import, diagnostics.
- **Design**: Jetpack Compose + Material 3, large collapsing titles, floating "liquid glass" navigation bar, real-time blur on Android 12+, backdrop artwork on cards, symmetric dialogs, haptics.
- English and Spanish.

### Requirements

Android 8.0+, a FileBot Node server with Basic auth and a valid FileBot license. See the README for setup.

### Install

Download `FileBotRemote-2.3.1.apk` below and open it on the phone (allow installing from this source when asked).
