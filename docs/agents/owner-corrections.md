# Owner Corrections

Every point below is something the owner corrected at least once. Read this file before any UI, copy, design, network or workflow change, and never reintroduce what it rules out. When the owner corrects something new, add it here in the same change. Detailed tokens and components stay in [ui-and-compose.md](ui-and-compose.md); this file keeps the decisions and the reasons.

## Copy

- The app name is "maigo", always lowercase, in every human-readable text.
- Neutral voice in every UI string: no « tu », no « vous » (nor « ton », « votre », « vos »…), and no « you » / « your » in English. Write « les données de maigo », « l'appareil », or a noun phrase.
- No instruction sentences in body text, empty states or errors (« Réessayez », « Vérifiez l'adresse », « Tirer vers le bas pour actualiser », « Donnez un nom à ce serveur »). State the fact; a button carries the action.
- Empty states have a title and at most one short factual sentence (« Bibliothèque vide » / « Aucune musique sur le serveur pour l'instant. »). No text that promises what will happen later (« L'accueil se remplira dès que… »).
- English and French ship together from the start; every string exists in both.
- Home greeting (2026-11-29): English « Good morning » 5:00 to 11:59, « Good afternoon » 12:00 to 17:59, « Good evening » 18:00 to 4:59; French « Bonjour » 5:00 to 17:59, « Bonsoir » otherwise (`home_greeting_afternoon` is « Bonjour »).
- Server naming: a single « Nom » field, optional when the server reports its type, required otherwise.

## Visual design

- Flat dark theme in the logo's navy and blue, with a music-app feel close to the big streaming apps, but original: never copy another app's branding, layout or assets.
- The design is defined page by page through validated HTML mockups, never upfront.
- The brand icon is shown as is: no halo, glow, shine or background tile.
- Server type is a tab, even with one tab, so Jellyfin can be added later. No server brand text inside the tab; compatibility is a small light note under the form, not a question-mark icon.
- Fonts: Sora for titles, Outfit for the rest, M PLUS Rounded 1c as the fallback for Japanese and other characters Outfit lacks.
- A carousel that is at its start stays at its start when a refresh inserts an item at the front (no sliver of a card on the left); a scrolled one keeps its place.
- Text lines must be level across cards whatever the font: a Japanese title or artist never sits lower than a Latin one in the next card.
- Spacing must look even: a quick-access tile has the same 8dp gap on both sides of its text (after the cover and at the end), and a long name is cut on one line with « … ».
- Filter chips never overflow the screen width: compact chips (30dp high, 12dp side padding, 6dp gap).
- Home spacing: greeting title text → chips about 16dp at the largest title size (the title is centered in a 48dp row with the settings gear), chips → content 16dp (visual gap, measured to the 30dp pill).
- Covers fade in (150ms) over their gradient placeholder, without animation when « Remove animations » is on.
- The pull-to-refresh indicator overlays the top of the list, over the chips: accepted by the owner, never change it to match the mockup.
- The bottom navigation bar has a 1dp `divider` top border and only a light shadow.
- A refresh error is a notification (`MaigoErrorNotification` in a `MaigoNotificationHost`) that slides in from the top over the content, below the status bar and the connectivity banner. It is closable, fades out by itself after 6 s (longer when the accessibility timeout asks for it), has no time or progress bar and does not push the layout. The bottom of the screen belongs to the mini-player and the navigation bar; never show an error there.
- Navigation: four tabs (Home, Search, Library, Favorites), the settings open from the gear at the end of the home title, never from a tab. Features planned for a later batch (playback, download, play next, add to queue) show in their normal form, grayed out and inert, never hidden and never replaced by an invented screen.
- The home has no « Top rated » (« Mieux notés ») section. The tile grid is the Sélection rapide of tracks (owner, 2026-11-29): the favorites tile first, then quick picks, 8 tiles in all; only a new account (no favorite and nothing played: `HomeContent.hasFavorites` and `hasPlays`, the latter a recent album or a pick with `playCount` > 0) shows 8 random tracks and no favorites tile. The category tiles (« Random », genres) and the playlist and album tiles are gone. A tap on a track tile does nothing before the player exists; a long press opens the track menu. The second row is « Latest from most played artists » / « Dernières sorties des artistes les plus écoutés ».
- The home has no playlists, so it has no Playlists chip: `HomeFilter` is All, Albums and Artists, and `home_filter_playlists` is gone (EN and FR). A chip is back only with a home section that shows playlists.

## Behavior

- Destructive actions are never offered first: « Reset maigo » appears only after a retry has failed, behind a confirmation.
- Loading stays discreet: a thin indeterminate bar or skeletons, never a full-screen spinner over existing content.
- Library data is cache only: no full sync. Room keeps what screens fetched; a screen refreshes when stale on open and on pull-to-refresh. Offline shows only what was opened or downloaded.
- Search must be fast and match well (accents, partial words): FTS5 trigram over cached rows, server search3 online.
- Store the server type and version so behavior can adapt to what each server supports.
- Mobile data limits come later as a setting; do not block features on metered networks for now.

- Home sections never repeat an album (owner, 2026-11-29): an album shows only in the first section that has it, in display order: Recent (the grid holds no album), Latest from the most played artists (replaces Most played), New albums, Random, then the genre rows. The dedupe runs where `HomeContent` is built (`DefaultHomeRepository`), never in composition, and the lists are fetched larger than their row so each row stays full when the server has enough albums.
- An empty home section is hidden, and so is a home filter chip whose filter would show nothing (« Tout » / « All » always stays); when the selected chip disappears, the home goes back to All. The fixed decades do not keep the Albums chip alive.
- A Library tab with nothing (no playlist, no album…) shows the per-tab title-only empty state (« Aucune playlist » / « No playlists »…), without a sentence under it.
- Offline, the Library tabs show the cached rows with no footer line such as « N albums enregistrés sur l'appareil » (owner, 2026-11-29): the offline banner is enough, as on the search. The empty state « nothing saved on the device » (nothing cached) stays.
- Pages and tabs change with no animation (owner, 2026-11-29): the default 700 ms Navigation fade looked slow and the system back gesture blended both pages. No fade, no slide, no predictive back preview; a new page transition needs a mockup and the owner's validation.

## Server brands and licenses

- The settings server header shows the server type's own logo, unmodified, at 32dp at most, on the neutral circle: four cases only, Navidrome, Subsonic (a server reporting `subsonic`, or no type and no OpenSubsonic), Gonic, and the generic server icon for anything else (Airsonic…). Never as the app icon, never as the main image of a screen. The About section says maigo is independent from the Navidrome, Subsonic and Gonic projects, and has no « Zero telemetry » line. The README stays the header, the badges and an in-development note until the owner asks for a real one (2026-11-29).
- Navidrome (read 2026-11-29, https://www.navidrome.org/brand/): a third-party app may show the logo without asking where it stands for Navidrome (a badge on a server entry, a connection screen), unmodified (scaling allowed), not larger than the other server logos, not the main image of the app or a screen, never in the app icon, and the app must say it is an independent project (« not affiliated with or endorsed by the Navidrome project »). The vector drawable keeps the SVG paths and colors; its render was compared with the original (RMSE 1.4%, antialiasing only).
- Subsonic: no published usage rules (all rights reserved); the owner accepts the risk of a takedown request (2026-11-29). The logo file is used unmodified.
- Gonic (checked 2026-11-29): the repository is GPL-3.0 and says nothing about the logo; the drawing is the Go gopher of Renee French, under CC BY 4.0 (go.dev/blog/gopher: credit the creator wherever the images are used). The owner decided to show the Gonic logo whatever its license says; the credit (« Based on the Go gopher by Renee French, CC BY 4.0 ») is on the open source licenses screen. The owner's file (560 × 512) is not byte-identical to any image of the gonic repository (the repository has the 3724 × 957 banner with the name); it is used as provided.
- Open source licenses come from the `app.cash.licensee` Gradle plugin (report built at compile time and bundled as an asset; no runtime library, no Play Services). Allowed: Apache-2.0, plus two the plugin flagged and that the owner confirmed (2026-11-29): BSD-3-Clause (Protocol Buffers in DataStore Preferences) and the SQLCipher Community license by its URL (BSD-style, asks for its notice in the app: its text is on the licenses screen). Any other license fails the build and goes to the owner before it is allowed.

## Network

- User-Agent: `maigo/<versionName>+<versionCode> (Android <release>; API <sdk>; <buildType>) okhttp/<version>` toward saved or validating server origins, a short `maigo/<major.minor> (Android)` elsewhere. The last token names the real HTTP stack and changes if a request does not go through OkHttp.
- Known limitation, accepted for now: the « Offline » banner follows Android's `VALIDATED` capability, which depends on Android reaching Google's check server. When that is blocked (filtering DNS, Pi-hole; seen only on the owner's Windows AVD so far) the banner wrongly shows « Offline » while the server answers. No external probe site is contacted to work around it.
- Redirects are followed only from `http://` to `https://` on the same host and path, once. Any other redirect is refused.

## Workflow

- Never commit the owner's server dumps; test fixtures use invented names and numbers only.
- RAM is limited: one Gradle invocation at a time, stop Gradle and Kotlin daemons after heavy runs.
- Device and AVD tests run only when the owner allows them; the owner can pause them at any time. For the E2E runs of the navigation plan the owner's phone replaces the AVD (2026-11-29): the valid run is the whole suite on the phone, through `am instrument` when `connectedDebugAndroidTest` sees no device there (see tests.md); the run uninstalls maigo from the phone and nobody signs in with the owner's account. Never kill an adb server.
- Every behavior must be testable without a real server: a fake server (MockWebServer) and fake connectivity in tests. A state that only a real server can show is a test gap to fix. A real account is for exceptional manual checks only, and its values never enter the repository.
