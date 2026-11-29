<div align="center">

<img src="docs/logo.png" alt="FileBot Remote logo" width="128" height="128">

# FileBot Remote

**Organize your self-hosted media library from your phone with FileBot Node.**

[![Build](https://github.com/macxado/FileBot-Remote/actions/workflows/build.yml/badge.svg)](https://github.com/macxado/FileBot-Remote/actions/workflows/build.yml) [![Release](https://img.shields.io/github/v/release/macxado/FileBot-Remote)](https://github.com/macxado/FileBot-Remote/releases/latest) [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE) ![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84) ![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF)

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/macxado/FileBot-Remote"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="56"></a>
&nbsp;
<a href="https://github.com/macxado/FileBot-Remote/releases/latest"><img src="https://img.shields.io/badge/Download-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download APK" height="56"></a>

</div>

**FileBot Remote** is an unofficial Android client for [FileBot Node](https://www.filebot.net/node.html). It lets you organize a self-hosted media library from your phone. You can browse the server's disks, identify movies and TV episodes with [TMDB](https://www.themoviedb.org/), preview how FileBot will rename them, and then move them into your Plex / Jellyfin / Emby / Kodi library, all without opening a desktop or a web UI.

> **Disclaimer.** FileBot Remote is an independent, community project. It is **not** developed, endorsed or supported by the author of FileBot (rednoah) or by TMDB. "FileBot" is a trademark of its respective owner. You need your own FileBot installation **and a valid FileBot license** on the server; this app only sends it commands.
>
> This product uses the TMDB API but is not endorsed or certified by TMDB.

- **Written in:** **Kotlin**, UI built with **Jetpack Compose** (Material 3), 100% native Android. The server-side helpers are **Groovy** snippets run by FileBot.
- **Platform:** Android 8.0+ (API 26), targets Android 16 (API 36)
- **Languages:** English and Spanish (follows the system language; per-app language supported on Android 13+)
- **Dependencies:** Jetpack Compose (Material 3), AndroidX Activity, Kotlin coroutines, [Haze](https://github.com/chrisbanes/haze) (background blur). Networking uses the framework (`HttpURLConnection`, `org.json`, Android Keystore): no HTTP or image libraries
- **Size:** ~2.2 MB APK (R8-minified), no trackers, no analytics, no ads
- **Current version:** 2.3.2

**Download:** get the latest signed APK from [Releases](https://github.com/macxado/FileBot-Remote/releases/latest), or add the repository to [Obtainium](https://github.com/ImranR98/Obtainium) to receive updates automatically. Changes are listed in [CHANGELOG.md](CHANGELOG.md).

---

## Screenshots

| Search | Rename | Review & move | Folders |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/01-search.jpg" width="200" alt="TMDB search"> | <img src="docs/screenshots/02-rename.jpg" width="200" alt="Rename: episodes"> | <img src="docs/screenshots/03-review.jpg" width="200" alt="Review and move"> | <img src="docs/screenshots/04-folders.jpg" width="200" alt="Folders"> |
| **TV show or movie?** | **Activity** | **Settings** | **Appearance** |
| <img src="docs/screenshots/05-type-picker.jpg" width="200" alt="Type picker"> | <img src="docs/screenshots/06-activity.jpg" width="200" alt="Activity detail"> | <img src="docs/screenshots/07-settings.jpg" width="200" alt="Settings"> | <img src="docs/screenshots/08-appearance.jpg" width="200" alt="Appearance"> |

## Table of contents

1. [Screenshots](#screenshots)
1. [What it does](#what-it-does)
2. [Features in detail](#features-in-detail)
3. [How it works](#how-it-works)
4. [Requirements](#requirements)
5. [Setting up FileBot Node](#setting-up-filebot-node)
6. [First run and configuration](#first-run-and-configuration)
7. [Naming presets and templates](#naming-presets-and-templates)
8. [Permissions, data and privacy](#permissions-data-and-privacy)
9. [Security notes](#security-notes)
10. [Safety rules for file operations](#safety-rules-for-file-operations)
11. [Building from source](#building-from-source)
12. [Project structure](#project-structure)
13. [Custom scripts engine (advanced)](#custom-scripts-engine-advanced)
14. [Localization](#localization)
15. [Troubleshooting](#troubleshooting)
16. [Contributing](#contributing)
17. [AI-assisted development](#ai-assisted-development)
18. [License and credits](#license-and-credits)

---

## What it does

A typical home media server downloads files with names like `Some.Show.S03E05.1080p.WEB-DL.x265-GROUP.mkv` into a downloads folder. Media servers such as Plex want them organized like this:

```
/media/TV/Some Show (2014) {tmdb-12345}/Season 03/Some Show (2014) - S03E05 - Episode Title.mkv
/media/Movies/Some Movie (2021) {tmdb-67890}/Some Movie (2021).mkv
```

FileBot does that renaming very well, but it is a desktop/CLI tool. **FileBot Node** exposes FileBot over HTTP. FileBot Remote is a phone UI on top of it:

1. **Browse** the server's folders (downloads, library…) like a file manager.
2. **Select** folders or loose files and tap **Rename**, choosing *TV show* or *Movie*.
3. FileBot **analyzes** them (dry run) and the app shows the match: poster, title, year, synopsis and the exact destination path of every file.
4. If the match is wrong, **change it**, assign episodes manually or rename the source first.
5. **Test** (still a dry run) or **Move**. The files are renamed and moved into the library. Optionally, the emptied download folder and its leftovers (`.nfo`, images, samples…) are removed.
6. Every change is logged and can be **undone** from the Activity tab.

It is also handy as a general remote file manager for the server (delete, move, copy, create folders, details) and as a quick TMDB lookup tool (episode lists, synopsis, posters).

---

## Features in detail

The app has four tabs in a floating "liquid glass" bottom bar (icons only). Swipe left and right to switch between them. Each tab has a large title that collapses into a compact frosted bar when you scroll.

### 1. Folders: remote file manager

- Browses the server inside a configurable **root folder** (e.g. `/HDD`). Opens in your configured **downloads folder**.
- Breadcrumb path, search/filter box with **paste** and **clear** buttons, **pull down to refresh**.
- Shows sub-folders and files with size and modification date, each with a colored tile (folders, videos, other files). You can show *all files* or *only videos*.
- **Sort** by name, date or size, with reverse order.
- The ⋮ menu opens a **bottom sheet** with a grid of actions (show all / only videos, go to downloads, select all, details, new folder, refresh) and the sort options.
- **Long-press** to select; multi-selection and *select all*.
- Actions on the selection:
  - **Rename** (FileBot): opens the review screen after asking *TV show or movie?*
  - **Edit name**: manual rename of one file/folder (the extension is kept)
  - **Delete**: recursive, with confirmation
  - **Move to…** / **Copy to…**: with a remote folder picker. Moves can be undone.
  - **Details**: total size, number of files/folders, modification date, path
- **New folder**.
- Floating **Rename** / **Edit name** buttons appear while items are selected.

### 2. Rename: TMDB lookup

- One search box for **TV shows and movies**. Each result is a card with the poster on the left and, on the right, the title, a *TV show* / *Movie* chip, the year, the **TMDB rating** (★ 8.9) and as much synopsis as fits. The card background is the title's **horizontal backdrop** (dimmed and slightly blurred so the text stays readable) or, when there is none, an *ambient light* made from the blurred poster.
- Searching from the keyboard (or pasting) closes the keyboard so the results are visible.
- Tap the card to open a **full information sheet**: full synopsis, tagline, original title, release/air dates, seasons and episodes, runtime, genres, TMDB rating, director/creators, cast, network/studio, status, original language and a link to TMDB. Tap the poster to view it full screen.
- The selected title is shown in a **header card**: backdrop, poster, title, *year · seasons · episodes*, synopsis, type and rating, then the **Order** and **Language** options and a *Rename a folder* action. When you scroll the episodes, the header **folds** to poster + title and unfolds again at the top.
- **TV shows:** works like FileBot's *Episodes* panel:
  - Season tabs and episode lists (number, `S01E01` code, title, air date) with order (*Airdate*, *DVD*, *Absolute*) and language
  - Copy one episode or a whole season as `Show - 3x05 - Title`
  - **Rename a folder with this list**: pick a folder and the episodes are assigned in order to its videos. The app respects `SxxEyy` already present, lets you change any assignment and continues into the next season if needed. The files are renamed **in place** to `Show - S03E05 - Title.ext`. Then you can go straight to *Review and move*.
  - **Paste list**: paste an episode list (e.g. copied from FileBot desktop) and use it even when TMDB does not find the show.
- **Movies:** shows the canonical `Title (Year)` name and lets you rename a folder and/or its video files in place (`Title (Year).mkv`, `CD1`/`CD2` for multi-part) before moving.

### 3. Review and move (FileBot preview)

For each selected item the app runs FileBot in **test mode** and shows:

- Poster, title, year, type chip, number of seasons and a short synopsis over the title's backdrop (or ambient light). Tap it for the full sheet.
- Source folder/file and, per group, *N of M episodes → destination folder*. Expand it to see every `from → to` pair, and uncheck individual files if needed.
- Loose episode files of the same show in the same folder are **grouped** into a single card and a single FileBot call.
- Videos FileBot could not match are listed separately, and you can rename them manually.
- Per-card actions: **Change** (search another title), **Episodes** (manual assignment), **Name** (rename the source), **It's a movie / It's a TV show**, **Retry**.
- Floating glass **Test** and **Move N** buttons. *Move* asks for confirmation and offers **Delete empty folder** (source folder and leftovers, only when no real videos remain). A haptic tick confirms success (a different one signals errors).
- After moving, **Undo** puts everything back.

### 4. Activity

A local log of every operation: moves, in-place renames, tests and file-manager moves, with per-file results and errors. Each entry is a card with the title's **poster**, its **backdrop** as background and a small status badge (moved, renamed, test, error). Older entries without artwork look it up once on TMDB by *Title (Year)*. Tapping an entry opens a dialog with the artwork on top and every `from → to` pair.

Entries can be **undone**: files go back to their original path and empty folders created at the destination are removed. Deleted leftovers cannot be restored.

### Settings

| Section | What you can configure |
|---|---|
| **Server** | FileBot Node URL, user and password, connection test (`/status`, `/auth`, `/version`) |
| **Library** | Root folder, downloads folder, and the **TV shows** and **Movies** presets: destination folder, naming format, data source, language, episode order, matching mode. Includes ready-made **naming templates**. |
| **TMDB** | Optional personal TMDB API key (v3 key or v4 read token) for faster, richer searches and posters directly from the phone |
| **Appearance** | Theme (system / light / dark / AMOLED black), color (system Material You palette, including grayscale palettes, or a fixed color), **glass effect** |
| **Backup** | Export / import the whole configuration as a JSON file (the password is never exported) |
| **Advanced** | Engine (*built-in* or *own scripts*), scripts folder, temp folder, diagnostics, reset |
| **About** | Version, disclaimer, TMDB attribution, link to this repository |

The main Settings page is an inset grouped list with colored icons and a header showing the user and the server. Long help texts are behind an ⓘ *More info* toggle.

A first-run **setup wizard** asks for the server, folders and optional TMDB key, or imports a backup.

---

## How it works

### Architecture

```
┌──────────────────────┐   HTTP(S) + Basic auth    ┌─────────────────────────────┐
│   FileBot Remote     │ ────────────────────────▶ │  FileBot Node (port 5452)   │
│   (Android)          │   POST /command [args]    │   └─ runs `filebot …`       │
│                      │ ◀──────────────────────── │      on the server's disks   │
│                      │   streamed console output └─────────────────────────────┘
│                      │
│                      │   HTTPS (optional)        ┌─────────────────────────────┐
│                      │ ────────────────────────▶ │  api.themoviedb.org         │
│                      │                           │  image.tmdb.org (posters)   │
└──────────────────────┘                           └─────────────────────────────┘
```

The app never touches files directly. Every disk operation is a FileBot command that runs **on the server**, through FileBot Node.

### FileBot Node endpoints used

| Endpoint | Method | Purpose |
|---|---|---|
| `/status` | GET | Server reachable, Node version (connection test) |
| `/auth` | GET | Credentials valid (connection test) |
| `/version` | GET | FileBot version (connection test) |
| `/folders?q=<path>` | GET | List sub-folders of a path |
| `/command` | POST (JSON array of CLI arguments) | Run `filebot` with arguments and stream its output |

The app intentionally uses only these endpoints. It does not use Node's task scheduler or log endpoints, and it never needs your FileBot Node configuration.

### Running code on the server

FileBot can run Groovy scripts (`filebot -script …`). FileBot Remote uses this to do everything that the plain CLI cannot: list files with sizes and dates, rename, move, delete, copy, clean up, undo, and query TMDB through FileBot's own web services.

1. The app builds a small Groovy snippet (see `net/GCode.kt`) and sends it **inline**: `filebot -script "g:<code>" --log warning`.
2. The snippet prints its result as JSON between two marker lines:

   ```
   <<<JSON
   {"ok":1}
   JSON>>>
   ```

   FileBot Node echoes the command line back in its output. To cope with that, the markers are assembled at runtime inside the script, and the app only accepts the **last line-anchored** block (`net/Marker.kt`).
3. On first use the app **probes** which mode works:
   - **Mode 1 (default):** inline `g:` scripts.
   - **Mode 2 (fallback):** if your FileBot does not accept inline scripts, copy [`server/fbm.groovy`](server/fbm.groovy) into the container's scripts folder (default `/data/scripts`). The app then calls `-script /data/scripts/fbm.groovy --def code=<base64>`.
4. Commands are queued and run one at a time. A floating "Loading…" card shows what the server is doing.

### Rename / move pipeline (built-in engine)

1. **Preview:**

   ```
   filebot -rename <inputs…> -r --db <TheMovieDB::TV|TheMovieDB|…> --format <preset format>
           --lang <lang> --action test --conflict skip [-non-strict] [--order Airdate|DVD|Absolute]
           [--output <dest>] [--q <forced title or TMDB id>] --log info
   ```

   The app parses FileBot's `[TEST] from [...] to [...]` lines into a rename plan. The TMDB id in the destination path (`tmdb-123`, `{tmdb-123}`, `[tmdbid-123]`) is used to show the poster and synopsis.
2. **Test:** the same plan is checked again without changing anything.
3. **Move:** a Groovy snippet applies the plan using FileBot's own `StandardRenameAction.MOVE`, falling back to `java.nio.file.Files.move`. It never overwrites existing files.
4. **Clean up (optional):** deletes the source folder only if no real video remains (videos > 50 MB that are not samples). For loose files it only deletes their sidecar files (same base name: `.nfo`, `.jpg`, `.srt`, …).
5. **History:** the `from → to` pairs are stored locally so the operation can be undone.

### TMDB access

- **With a personal TMDB key** (recommended), searches, details, posters, **backdrops**, **ratings** and episode lists are requested **directly from the phone** to `api.themoviedb.org` and `image.tmdb.org`. This is faster and gives full information sheets.
- **Without a key**, the app asks FileBot on the server (FileBot ships its own TMDB access) through Groovy snippets. Posters/details may be limited depending on your FileBot version; backdrops and ratings are not available, so cards fall back to the ambient-light background.
- The rating shown is TMDB's own user average (labelled *TMDB*), not IMDb's.

### Tech stack

| Layer | Technology |
|---|---|
| App language | **Kotlin** 2.x (JVM target 17) |
| UI | **Jetpack Compose** + Material 3 (Compose BOM), single activity, no XML layouts |
| Concurrency | Kotlin coroutines (`suspend` API, one `/command` at a time through a `Mutex`) |
| Networking | `java.net.HttpURLConnection` (FileBot Node and TMDB), `org.json` for JSON |
| Security | Android Keystore + AES-256-GCM (`javax.crypto`) for the stored password |
| Server-side logic | **Groovy** snippets generated by the app (`GCode.kt`) and executed by FileBot (`filebot -script`) |
| Build | Gradle 8.14 (wrapper included), Android Gradle Plugin 8.13, Kotlin DSL build scripts, R8 minify + resource shrinking |
| Tests | JUnit: the Groovy snippets are compiled and run with Groovy 4 (the version in FileBot 5.x) against temporary folders. Screenshot tests render the main screens with Robolectric (native graphics) + Roborazzi |
| Third-party libraries | AndroidX / Jetpack, kotlinx-coroutines and Haze (Apache-2.0) for real-time background blur. Test-only: JUnit, org.json, Groovy, Robolectric, Roborazzi |

> Versions up to 1.8.0 were written in Java with Android `View`s and no dependencies. 2.0.0 is a full rewrite in Kotlin + Compose with the same features, package name, signing key and settings, so it installs over 1.8.0 and keeps the configuration.

### UI

- **Jetpack Compose + Material 3**: single activity, `HorizontalPager` to swipe between tabs, animated per-tab back stacks, `PullToRefreshBox`, predictive back gesture (Android 13+), edge-to-edge.
- **Top bar**: on the four main tabs, an iOS-style large title that collapses into a compact bar (`LargeTopAppBar` + `exitUntilCollapsed`); inner screens use a compact, fixed bar. The bar always paints the app's own background, so content scrolling underneath never shows through; with the glass effect on, that content is also shown softly blurred.
- **Navigation bar**: floating "liquid glass" capsule (very transparent, real-time blur, light rim, soft shadow); the selected tab is a frosted square that glides with a spring.
- **Artwork**: cards use the title's TMDB **backdrop**, anchored top-right, dimmed, slightly blurred and fading into the card towards the text; without a backdrop, an **ambient light** made from the blurred poster. Dialogs use the backdrop as a banner with the poster on top. The poster viewer grows out of the tapped poster and shrinks back on close.
- **Color**: the system Material You palette on Android 12+ (`dynamicColorScheme`), or tonal palettes computed in CIELAB/LCh from a seed color (`ui/theme/Theme.kt`); light/dark/AMOLED themes over a static soft-gradient backdrop.
- **Glass effect** (setting): real-time blur with [Haze](https://github.com/chrisbanes/haze) (`RenderEffect`, Android 12+) only for floating chrome (top bar, navigation bar, floating buttons, loading card); list cards are translucent with a hairline edge (cheap to draw). Dialogs blur the app behind them through the system compositor. Below Android 12, or with the setting off, the same pieces use a solid tint.
- **Components**: symmetric dialogs (icon or artwork, centered title, equal-width buttons), bottom sheets with an action grid, gradient icon tiles, type chips and rating badges, inset grouped settings, compact ⓘ help toggles.
- **Motion and feedback**: press-scale on cards, rows and buttons, staggered list entrance (only when a folder or season is opened), folding header in *Rename*, haptic feedback on confirmations and errors.
- Per-app language, adaptive and themed (monochrome) icon.

---

## Requirements

### On the phone

- Android **8.0 (API 26)** or newer.
- Network access to the FileBot Node server (same LAN, VPN such as WireGuard/Tailscale, or an HTTPS reverse proxy).

### On the server

- **FileBot Node**, for example the official Docker image `rednoah/filebot:node`.
- A **valid FileBot license** activated in that FileBot installation. FileBot is commercial software, and without a license the commands fail.
- **HTTP Basic authentication** enabled in FileBot Node (strongly recommended, see below).
- The media folders mounted **inside the container with the paths you will use in the app**. For example, if your disk is mounted at `/HDD` in the container, configure `/HDD` as the root folder in the app.
- Read/write permissions for the container user on those folders.
- *(Optional)* A **TMDB API key**: free, from <https://www.themoviedb.org/settings/api>.

---

## Setting up FileBot Node

### Docker Compose example

```yaml
services:
  filebot-node:
    container_name: filebot-node
    image: rednoah/filebot:node
    restart: unless-stopped
    ports:
      - "5452:5452"
    environment:
      - FILEBOT_NODE_AUTH=BASIC
      - FILEBOT_NODE_AUTH_USER=your_user
      - FILEBOT_NODE_AUTH_PASS=a_long_random_password
      # Optional: run as your user so moved files keep the right owner
      - PUID=1000
      - PGID=1000
    volumes:
      - ./filebot-data:/data        # FileBot settings, license, scripts (/data/scripts)
      - /mnt/media:/HDD             # your disks: use these paths in the app
```

Start it and activate your license (see FileBot's documentation for the exact license command for your version and image). For example:

```bash
docker compose up -d
docker run --rm -it -v ./filebot-data:/data -v "$PWD:/volume1" rednoah/filebot --license /volume1/YourLicense.psm
```

### Check that it works

```bash
# Reachability
curl http://SERVER:5452/status

# Credentials
curl --user "your_user:a_long_random_password" http://SERVER:5452/auth

# A FileBot command through Node
curl --user "your_user:a_long_random_password" http://SERVER:5452/command \
     --header "Content-Type: application/json" --data '["-script", "fn:sysinfo"]'
```

If `fn:sysinfo` prints your FileBot version and license, FileBot Remote will work.

### Optional: `fbm.groovy` fallback

Only needed if the app reports that inline scripts are not supported (see *Settings → Advanced → Diagnostics*). Copy [`server/fbm.groovy`](server/fbm.groovy) to the scripts folder inside the container (by default `/data/scripts/fbm.groovy`, which is `./filebot-data/scripts/` in the example above), and set the same folder in *Settings → Advanced*.

---

## First run and configuration

1. Install the APK and open it. The **setup wizard** starts.
2. **Server:** URL (e.g. `http://192.168.1.10:5452`), user and password, then **Test connection**. The app checks `/status`, `/auth` and `/version`, and probes the script mode.
3. **Folders:**
   - **Root folder:** the top folder the app may access, e.g. `/HDD`. Nothing outside it is ever touched.
   - **Downloads folder:** where the Folders tab opens, e.g. `/HDD/Downloads`.
4. **TMDB key** (optional, recommended).
5. Open **Settings → Library** and review the **TV shows** and **Movies** presets. Choose a destination folder and a naming template (see below).
6. Done. Go to *Folders*, long-press a download, tap **Rename**, choose *TV show* or *Movie*, review, **Test**, **Move**.

To move the configuration to another phone, use **Settings → Backup → Export**. The password is never included, so enter it again after importing.

---

## Naming presets and templates

There are two presets, **TV shows** and **Movies**. Each one has:

| Field | Meaning |
|---|---|
| Destination folder | Library folder where FileBot creates the structure (`--output`) |
| Format | FileBot [format expression](https://www.filebot.net/naming.html), relative to the destination |
| Data source | `TheMovieDB::TV` / `TheMovieDB` (others supported by FileBot can be typed) |
| Language | Language for titles (`en`, `es`, …) |
| Order | Episode order: Airdate, DVD, Absolute (TV shows only) |
| Matching | Opportunistic (`-non-strict`) or strict |

Built-in templates (*Settings → Library → preset → Naming templates*):

| Template | TV shows | Movies |
|---|---|---|
| **Plex + TMDB ID** (recommended) | `{ny} {'{tmdb-'+tmdbid+'}'}/Season {s.pad(2)}/{ny} - {s00e00} - {t}` | `{ny} {'{tmdb-'+tmdbid+'}'}/{ny}{' - cd'+pi}{subt}` |
| Plex | `{ny}/Season {s.pad(2)}/{ny} - {s00e00} - {t}` | `{ny}/{ny}{' - cd'+pi}{subt}` |
| Jellyfin / Emby | `{ny} [tmdbid-{tmdbid}]/Season {s.pad(2)}/{ny} - {s00e00} - {t}` | `{ny} [tmdbid-{tmdbid}]/{ny}{' - part'+pi}{subt}` |
| Kodi | `{n}/Season {s}/{n} - {s00e00} - {t}` | `{ny}/{ny}{' cd'+pi}{subt}` |
| Classic / simple | `{n}/{n} - {sxe} - {t}` | `{ny}{' CD'+pi}{subt}` |

Example output with *Plex + TMDB ID*:

```
Power (2014) {tmdb-54650}/Season 03/Power (2014) - S03E05 - Title.mkv
Dune (2021) {tmdb-438631}/Dune (2021).mkv
```

You can type any FileBot expression. The editor shows a live example.

---

## Permissions, data and privacy

### Android permissions

| Permission | Why |
|---|---|
| `INTERNET` | Talk to your FileBot Node server and (optionally) TMDB |
| `ACCESS_NETWORK_STATE` | Show a meaningful error when there is no network |

That is all. The app has **no** storage, camera, location, contacts or notification permissions. Backups are written and read with the system file picker (Storage Access Framework), which needs no permission.

### What is stored on the phone

| Data | Where | Notes |
|---|---|---|
| Server URL, user, folders, presets, appearance, TMDB key | `SharedPreferences` (app-private) | |
| **FileBot Node password** | `SharedPreferences`, **encrypted** with AES-256-GCM | Key generated and kept in the **Android Keystore** (non-exportable) |
| Activity log (last 60 operations) | `SharedPreferences` | Paths and results only, needed for *Undo* |
| Poster thumbnails | In-memory cache | Not written to disk |

- `allowBackup="false"`. Data extraction rules exclude preferences from cloud backup and device transfer, so your credentials never leave the device through Android backups.
- **Configuration export** (Backup) excludes the password and internal state.

### Network connections

The app only connects to:

1. **Your FileBot Node server**, at the URL you configure.
2. **TMDB** (`api.themoviedb.org`, `image.tmdb.org`) for searches, posters and backdrops. When you have not set a key, posters are still downloaded from `image.tmdb.org`.
3. A browser intent to `themoviedb.org`, only when you tap *Open in TMDB*.

There is **no telemetry, analytics, crash reporting or advertising**.

---

## Security notes

- FileBot Node with Basic auth over **plain HTTP** sends your password base64-encoded (not encrypted) on every request. This is acceptable on a trusted home LAN. **Do not expose port 5452 to the internet.** For remote use:
  - use a **VPN** (WireGuard, Tailscale, …), or
  - put FileBot Node behind an **HTTPS reverse proxy** (Caddy, Nginx Proxy Manager, Traefik…), or enable FileBot Node's own HTTPS (`FILEBOT_NODE_HTTPS=YES`), and use an `https://` URL in the app.
- Cleartext HTTP is allowed by the app (`network_security_config.xml`) because most users run FileBot Node on their LAN without TLS. HTTPS URLs work as well.
- FileBot Node can run arbitrary FileBot/Groovy commands on your server. Anyone with your credentials has that power too. Use a strong, unique password.
- The app deliberately avoids FileBot Node endpoints and log files that may reveal server configuration or environment variables. Do not share FileBot Node logs publicly without checking them first.
- Keep your release keystore and its password out of the repository (see `.gitignore`).

---

## Safety rules for file operations

All file operations run on the server as Groovy snippets with these guards (`net/GCode.kt`):

- **Confinement:** every path is canonicalized and must be inside the configured **root folder**. Anything else is rejected (`E:outside`).
- **Protected folders:** the root itself, its direct children, the downloads folder, the preset destination folders, and any folder that contains them **cannot be deleted, moved or renamed** (`E:protected`). Their contents can.
- **No overwrites:** rename, move, copy and undo never replace an existing file or folder (`E:exists`).
- **No recursion traps:** a folder cannot be moved or copied into itself.
- **Confirmation:** moves into the library and deletions always ask first. *Test* runs FileBot with `--action test` and changes nothing.
- **Cleanup is conservative:** a source folder is deleted only when no real video (> 50 MB, not a sample) remains in it.
- **Undo** moves files back in reverse order and removes only folders that became empty, never protected roots.
- Moving across filesystems falls back to copy + delete of the original.

---

## Building from source

Requirements: **JDK 17+**, Android SDK Platform 36 and Build-Tools 36 (Android Studio installs them). Dependencies are downloaded from Google Maven and Maven Central.

### Android Studio

Open the project folder in Android Studio (Ladybug or newer) and run it, or *Build → Build App Bundle(s) / APK(s) → Build APK(s)*.

### Command line

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties   # if ANDROID_HOME is not set
./gradlew assembleRelease            # → app/build/outputs/apk/release/app-release.apk
./gradlew testReleaseUnitTest        # Groovy snippet tests (Groovy 4, temporary folders)
./gradlew testDebugUnitTest --tests '*ScreenshotTest*'   # renders the main screens to app/build/shots (Robolectric + Roborazzi)
```

To sign release builds, create a `keystore.properties` file in the project root. It is already git-ignored:

```properties
storeFile=keystore/release.jks
storePassword=…
keyAlias=release
keyPassword=…
```

Without it, `assembleRelease` produces an unsigned APK (`assembleDebug` is signed with the debug key).

### Releases (GitHub Actions)

- `.github/workflows/build.yml` runs the unit tests and builds a debug APK on every push and pull request.
- `.github/workflows/release.yml` builds, tests and **signs** the release APK and publishes a GitHub Release (notes taken from `CHANGELOG.md`) when a new `versionName` reaches `main` (tag `v<versionName>`, skipped if that release already exists), when a `v*` tag is pushed, or by hand from the Actions tab. It needs four repository secrets: `KEYSTORE_BASE64` (`base64 -w0 release.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. The keystore is written only for the build and deleted afterwards.

To create a signing key:

```bash
keytool -genkeypair -v -keystore keystore/release.jks -alias release \
        -keyalg RSA -keysize 4096 -validity 10000
```

> Keep the keystore and its password safe (e.g. in a password manager). Updates must be signed with the same key, or Android refuses to install them over the previous version.

---

## Project structure

```
app/src/main/
├── AndroidManifest.xml
├── java/com/macxado/filebot/
│   ├── MainActivity.kt          Single activity: edge-to-edge, setContent { App() }
│   ├── net/
│   │   ├── Api.kt               FileBot Node client (HTTP, auth, command queue, busy state),
│   │   │                        high-level operations (preview, apply, file manager…)
│   │   ├── GCode.kt             Groovy snippets executed on the server (pure Kotlin, tested)
│   │   ├── Marker.kt            Extracts JSON / [TEST] lines from FileBot output
│   │   ├── Tmdb.kt              Direct TMDB client (search, details, info, episodes)
│   │   ├── Prefs.kt             Settings, Keystore-encrypted password, backup import/export
│   │   ├── Presets.kt           TV shows / Movies naming presets
│   │   └── History.kt           Local activity log (for Activity and Undo)
│   ├── model/Model.kt           Path helpers, title guessing, episodes (Ep, Eps), templates
│   ├── screens/
│   │   ├── FoldersScreen.kt     File manager tab
│   │   ├── RenameScreen.kt      "Rename" tab, manual episode assignment, in-place movie rename
│   │   ├── ReviewScreen.kt      FileBot preview / test / move / cleanup / undo
│   │   ├── ActivityScreen.kt    Activity log
│   │   └── SettingsScreen.kt    Settings pages (server, library, presets, TMDB, appearance,
│   │                            backup, advanced, about) and the first-run wizard
│   └── ui/
│       ├── App.kt               Theme, setup gate, tabs (pager), floating bar, loading card
│       ├── Nav.kt               Route (screen with its own state and coroutine scope), back stacks
│       ├── ScreenKit.kt         Screen scaffold (floating glass top bar), floating bottom action
│       ├── Glass.kt             Blur panels, backdrop / ambient artwork, symmetric dialogs,
│       │                        action sheets, motion, haptics
│       ├── Components.kt        Cards, rows, search field (paste/clear), chips, dialogs…
│       ├── Dialogs.kt           Type picker, rename, folder picker, TMDB search, info sheet, undo
│       ├── Images.kt            Poster/backdrop loading (LRU cache) and full-screen viewer
│       ├── theme/Theme.kt       Material You / tonal palettes, glass backdrop
│       └── S.kt                 Localized strings helper
├── res/
│   ├── values/strings.xml       English (default)
│   ├── values-es/strings.xml    Spanish
│   ├── drawable/                Vector icons (Material Symbols paths)
│   ├── mipmap-*/                Adaptive + monochrome launcher icon
│   └── xml/                     locales_config, network_security_config, data_extraction_rules
app/src/test/                    Unit tests (Groovy 4 execution of the server snippets)
app/src/testDebug/               Screenshot tests of the main screens (Robolectric native graphics)
server/fbm.groovy                Optional server-side helper (inline-script fallback)
```

Code comments are mostly in Spanish. Contributions translating them are welcome.

---

## Custom scripts engine (advanced)

*Settings → Advanced → Engine* lets you replace the built-in preview/apply logic with **your own Groovy scripts** in a folder on the server (default `/data/scripts`). The app calls:

| Script | Arguments (`--def`) | Must print (between `<<<JSON` / `JSON>>>`) |
|---|---|---|
| `search.groovy` | `query`, `db` (`tv`/`movie`), `lang` | Array of `{id, title, year, overview?, poster?}` |
| `preview.groovy` | `input`, `db`, `query`, `format`, `output`, `lang`, `datasource`, `order`, `strict` | `{"renames":[{"from":…, "to":…}]}` (or a plain array) |
| `apply.groovy` | `plan` (base64 JSON `[{from,to}]`) or `map` (file path), `action` (`move`/`test`) | Array (or `{"results":[…]}`) of `{from, to, ok, error?}` |
| `library.groovy` | `root`, `limit` | `{"files":[{path, size}]}` |

Scripts are invoked as `filebot -script <dir>/<name>.groovy --def k=v … --log warning`. In this mode, each file is analyzed separately, so loose-episode grouping is disabled.

---

## Localization

Strings live in `res/values/strings.xml` (English, default) and `res/values-es/strings.xml` (Spanish). To add a language:

1. Copy `values/strings.xml` to `values-<code>/strings.xml` and translate it. Keep the `%1$s`/`%1$d` placeholders and plurals.
2. Add `<locale android:name="<code>"/>` to `res/xml/locales_config.xml`.

TMDB data is requested in the app language. File names follow the language set in each preset.

---

## Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| Connection test fails on `/status` | Wrong URL/port, server down, phone not on the same network/VPN |
| `/status` OK, `/auth` → 401 | Wrong user/password, or Basic auth not enabled in FileBot Node |
| "The script did not return JSON" with a FileBot error | Read the attached output. Common causes: no/expired FileBot license, path not mounted in the container, permission denied |
| "Inline scripts not supported" in diagnostics | Install `server/fbm.groovy` (see above) |
| Everything is "outside the root folder" | The root folder in the app must match the path **inside the container** (e.g. `/HDD`, not the host path) |
| Files move but end up owned by root / unreadable by Plex | Set `PUID`/`PGID` in the container to the media user |
| No posters, backdrops or ratings / short synopsis | Add a TMDB key in *Settings → TMDB* |
| Wrong show matched | Use **Change** on the card, or give the folder a clearer name, or use *Plex + TMDB ID* templates so future matches are pinned |
| Moving between disks is slow | Expected: across filesystems FileBot has to copy and then delete |
| Background blur not visible | Needs Android 12+ and system blur enabled (disabled in battery saver on some phones) |
| Scrolling feels heavy on an older phone | Turn off *Settings → Appearance → Glass effect* (real-time blur off, solid tints instead) |

*Settings → Advanced → Diagnostics* prints FileBot, Java and Groovy versions and which TMDB methods your FileBot exposes. Include it, with passwords and paths removed, when reporting issues.

---

## Contributing

Issues and pull requests are welcome. Please:

- keep dependencies to AndroidX / Jetpack, kotlinx and Haze (no HTTP, image or analytics libraries),
- keep all server-side code in `GCode.kt` safe: confined to the root, no overwrites, protected folders,
- add both English and Spanish strings,
- test against a real FileBot Node with a throwaway folder before touching a real library.

---

## AI-assisted development

This project was **vibe coded**: it was built with the help of an AI coding assistant (Claude, by Anthropic), which wrote most of the code from natural-language instructions.

It was **not** generated and published unattended:

- a human defined every feature, made every design decision and **supervised the whole development**,
- every build was **installed and tested by a human on a real Android device against a real FileBot Node server** and real media folders, and the issues found were fixed iteratively,
- the **code was reviewed and verified**. The server-side Groovy snippets that touch files were also tested in isolation against temporary folders: listing, rename, move, copy, delete, undo, protected folders, no overwrites.

Even so, treat it like any other open-source tool that manages your files: read the [safety rules](#safety-rules-for-file-operations), keep backups of anything important, and try it first on a test folder. Bug reports and code reviews are very welcome.

## License and credits

- **License:** [MIT](LICENSE) © 2026 macxado.
- **FileBot** and **FileBot Node** © rednoah. See <https://www.filebot.net>. A license is required to use FileBot.
- **TMDB:** metadata and images are provided by [The Movie Database](https://www.themoviedb.org/). *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- App by **macxado**.
