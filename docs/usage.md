# Usage

## Connecting a server

1. On first launch, maigo opens the add-server screen. Enter your Navidrome (or OpenSubsonic) server address, username, and password, then tap **Connect**.
2. An address that starts with `http://` is not encrypted: maigo asks you to confirm before it connects. For `https://`, the server certificate must come from an authority built into Android: authorities you install yourself are not trusted. If your server redirects `http://` to `https://` on the same host and path (a reverse proxy does this), maigo follows that redirect once and saves the `https://` address, so later requests are encrypted. Any other redirect is refused with a message asking you to enter the new address directly.
3. Once connected, name the server and tap **Save**. maigo opens the home screen.
4. The address, username, and password are stored encrypted via Android Keystore.
5. Password managers can fill the username and password, and offer to save them once the connection succeeds. The saved entry is tied to maigo, not to the server address.

## Moving around

A bar at the bottom of the screen holds four tabs: Home, Search, Library and Favorites. Each tab keeps its own pages: open an album from Search, switch to Home, come back to Search, and the album is still there. A page opened from a tab stays in that tab (an artist opened from an album of the library is in the Library tab), and the tab stays lit on every page it opened. Tapping the tab you are on goes back to its first screen.

The bar shows on the four tabs, on album, artist and playlist pages and in the settings (the gear of the home opens them in the Home tab). It is hidden on the add-server screen and in the settings search.

- **Back** goes to the previous page of the current tab. On the first screen of Search, Library or Favorites it goes to Home, and on Home it closes maigo.
- From the home, the Favorites tile opens the Favorites tab, and "See all" or a decade card opens the Library tab on the albums filtered on that genre or decade, in place of what the tab showed before.
- Signing out, or a server that refuses the saved credentials, closes every page of every tab before the add-server screen opens.

## Home

The home screen greets the user by name: "Good morning" from 5:00, "Good afternoon" from 12:00 and "Good evening" from 18:00 (in French, « Bonjour » until 17:59, then « Bonsoir »). The gear at the top right opens the settings. Under the title, the chips All, Albums and Artists filter what the home shows. It opens on the quick picks: a grid of eight tiles with the Favorites tile first, then seven tracks (a new account, with nothing played and no favorite, gets eight tracks and no Favorites tile), each with its title in bold and its artists under it. The tracks come from a random draw on the server, and the ones already played come first. Then come the rows Recent, Latest from most played artists (the newest albums of the artists played the most), New albums, Random, Artists, By decade (The 2020s, 2010s, 2000s and 1990s) and one row for each of the two main genres, with covers loaded from the server. An album appears in one place only: one shown in Recent is not repeated in Latest from most played artists, and so on down the page. A row with nothing in it is not shown, and neither is a chip that would show nothing (All is always there). While the home loads for the first time, the Favorites tile is there and the other tiles are placeholders. Every card opens its page: an album, an artist, the favorites, or the library filtered on a genre or a decade ("See all" opens that genre). A tap on a track tile does nothing yet. A long press on a track, an album or an artist opens its menu (a track offers the heart, "Go to album" and "Go to artist").

- **Refresh**: the home refreshes by itself when it is opened or when maigo comes back to the foreground, and the data is more than 15 minutes old. Pulling down refreshes it at any time. If a refresh fails, a notification slides in from the top, over the content, with **Retry** and a close button; it closes by itself after 6 seconds.
- **Offline**: a grey banner shows at the top: "Offline" while the device has no connection, or "Server unreachable" when the connection works but the server does not answer. When the connection comes back, the home refreshes if its data is more than 15 minutes old, and a green banner, "Back online" or "Server reachable again", shows for 3 seconds. The home stays visible: the quick picks, the albums and the covers seen before. When nothing was ever loaded, the screen reads "No connection" (or "Server unreachable" when only the server does not answer) with a **Retry** button.
- **Other failures**: with nothing saved yet, a server error shows "Loading failed" and **Retry**. A server without music shows "Empty library".
- **Rejected credentials**: when the server refuses the saved username or password, maigo forgets that server (its saved data, covers and credentials) and opens the add-server screen with the address and username filled in, and "Incorrect username or password." shown. Only the password is typed again.

## Library

The library tab starts with the pinned items (pinned from the "…" menu of an album, an artist or a playlist) in a row of small tiles that scrolls sideways; the row is not shown when nothing is pinned. Under it, the chips Albums, Artists, Playlists and Tracks pick the list, and a toolbar sets how it shows:

- **Filters** opens a sheet: "Favorites only", the year by decade ("2020 and later", "2010 to 2019", "2000 to 2009", "Before 2000") and the genres of the server. Each choice applies at once and **Clear** removes them all. The pill turns blue with the number of filters on. Artists can be filtered by favorites and genre; playlists have no filters. A genre tile or a decade card of the home opens the albums filtered on it (the 1990s card adds a "1990 to 1999" chip).
- **Sort**: A-Z, Recently added or Year (newest first) for albums and tracks, A-Z for artists and playlists. maigo keeps the sort of each list and the album view across launches.
- **List or grid**, for the albums only: a two column grid with the title and the artist, or a list with "artist, year".

Artists show their number of albums, playlists their number of tracks and their owner, tracks their artist and length. Tapping an album, an artist or a playlist opens its page; tapping a track does nothing yet. On every row, card and pinned tile, "…" (when shown) and a long press open the menu; the grid and the pinned tiles have no "…", only the long press.

- **Loading**: lists load page by page as the list scrolls. A filtered list, or a sort the server cannot give, shows the first pages in the order they arrive with a thin bar under the toolbar, keeps loading by itself, then takes its sort.
- **Refresh**: pulling down loads the list again from the server. Coming back to the tab, or to maigo, loads it again when it is more than 15 minutes old. A failed load shows the same notification as the home, with **Retry**. When the connection comes back, the list goes on loading from where it stopped.
- **Offline**: the list shows what the device kept, with filters and sort working on it, and a line such as "4 albums saved on the device" at the end. With nothing saved, it reads "No connection" with **Retry**. A server without music shows "Empty library", a list with nothing in it says so ("No playlists", for example), and filters that match nothing show "No results" with **Clear filters**.

## Search

The search tab holds a field ("Tracks, artists, albums"). Before anything is typed, it lists the last ten searches kept on the device for that server, with **Clear** to forget them all and a cross on each line; tapping one runs it again. With no recent search, nothing shows under the field. A search counts as recent when the keyboard's search key is pressed, or when an artist or an album from the results is opened. Signing out forgets them.

Results appear as the text is typed, matching accents and parts of words, first from what the device holds, then from the server (a thin bar under the field while it answers). Chips choose what shows: All, Tracks, Artists or Albums. Under All, each kind shows a few rows, with **See all** to open that kind alone. The sort button at the end of the chips offers Relevance, A-Z or Year (newest first); it turns blue when another sort than Relevance is on. Artists and albums open their page; a track does nothing yet, and "…" or a long press opens the menu. Offline, the results come from the device only.

"No results" and the searched text show when nothing matches.

## Favorites

The favorites tab lists everything starred on the server, in three chips: Tracks, Albums and Artists. The latest star comes first; the sort button at the end of the chips offers Recently added or A-Z, and turns blue when A-Z is on; maigo keeps that sort across launches. Under the chips, a row reads like an album page: download, then the count and length ("6 tracks, 24 min", "4 albums, 3 h 12 min", "3 artists"), then shuffle and play. Download, shuffle and play are grayed out until downloads and playback exist, and the row has no heart or "…" since everything here is a favorite.

Tracks show their cover, artists, a blue heart and their length; albums fill a two column grid; artists are a list with a round picture and their number of albums. Albums and artists open their page; a track does nothing yet. "…" or a long press opens the menu (favorite or remove from favorites, pin for albums and artists, go to album, go to artist).

A heart changed offline shows at once: a track added without a connection is in the list with a gray heart and a small clock until the server receives it, and one removed is gone. The list refreshes when the tab opens or the app returns to the foreground if it is more than 15 minutes old, on pull down and when the connection returns; a refresh that fails shows a notification over the top, and offline the list comes from the device, and a chip with nothing in it (no favorite album, for example) reads "No favorites" once the favorites were fetched before. "No favorites" and a sentence for the chip ("No favorite tracks yet.") show when there is nothing to list.

## Album page

An album opens from a card, a tile or a menu. It shows the cover, the title, the artist (tap it to open the artist), then the year, the number of tracks and the total length, for example "2024, 12 tracks, 52 min". Under it, the heart adds the album to the favorites or removes it, and "…" opens the album menu (favorite, pin, go to artist). Play, shuffle and download are shown grayed out: they come with playback and downloads. The tracks follow, with a "Disc 1", "Disc 2" header when the album has several discs; each track shows its number on its disc, its artists when they differ from the album's, a small heart when it is a favorite, and its length. Tapping a track does nothing yet; its "…" opens the track menu (favorite, go to album, go to artist, one entry per artist when there are several).

- **Favorites offline**: a heart changed without a connection shows at once, gray with a small clock until the server receives it. If the server refuses it, the heart goes back to what it was.
- **Refresh**: the page refreshes when it is opened or when maigo comes back to the foreground and the album is more than 15 minutes old, when the connection comes back, and when you pull down. A failed refresh shows the same notification as the home, with **Retry**.
- **Offline**: an album opened before shows as it was saved. An album never opened shows "No connection" (or "Server unreachable") and "This album is not saved on the device yet.", with **Retry**. Another failure shows "Loading failed" and **Retry**.

## Artist page

An artist opens from a card, a tile or a menu. It shows a round picture (a silhouette on a colored background when the server has no picture for the artist), the name and the number of albums, for example "4 albums". Under it, the heart adds the artist to the favorites or removes it, and "…" opens the artist menu (favorite, pin). Play, shuffle and download are shown grayed out: they come with playback and downloads. The albums follow in a two column grid, the most recent first, with the title and the year under each cover; tapping one opens it.

- **Refresh and offline**: same as the album page. An artist never opened shows "No connection" (or "Server unreachable") and "This artist is not saved on the device yet.", with **Retry**.

## Playlist page

A playlist opens from a card, a tile or a menu. It shows the playlist's cover, or a mosaic of the first four covers of its tracks when the server has none, then the name, the owner (also for a playlist of another user), and the number of tracks with the total length, for example "32 tracks, 2 h 04 min". The row under it has no heart, because playlists cannot be favorites: it has download (grayed out), "…" (pin) and the grayed out shuffle and play. Each track shows its small cover, its artists, a small heart when it is a favorite and its length. Tapping a track does nothing yet; its "…" opens the track menu (favorite, go to album, go to artist).

- **Refresh and offline**: same as the album page. A playlist never opened shows "No connection" (or "Server unreachable") and "This playlist is not saved on the device yet.", with **Retry**.

## Settings

The gear of the home opens the settings, one page in three sections: Server, Storage and About. A row of buttons stays at the top: tapping a section's button scrolls to it, the button of the section on screen is lit, and the magnifier at the end opens the settings search.

- **Server**: the server's logo (Navidrome, Subsonic or Gonic; a generic server icon for any other type), its name, its type and version and the username, then the address, the type and version and the user. **Sign out** asks first ("Sign out?"), then erases everything maigo kept for that server (cache, covers, pinned items, favorites waiting to be sent, recent searches, saved credentials) and opens an empty add-server screen.
- **Storage**: the space the covers and the data take on the device, and their total. **Clear cache** asks first, then erases the covers and the pages saved on the device; the server, the pinned items and the favorites waiting to be sent stay. The pages come back as they are opened again.
- **About**: the version and build number, the license of maigo (Apache 2.0), **Open source licenses** (the libraries, fonts, icons and server logos maigo ships, each with its full license text) and **Source code**, which opens the repository in the browser.
- **Search**: the magnifier opens a search over the names of every setting. Each result shows its section under it; tapping one goes back to the page, scrolls to that setting and lights it for a second. Accents and case do not matter ("donnees" finds « Données »).

## Language

maigo is available in English and French and follows the language of your device. On Android 13 and later you can also set it per app in Android settings, under Languages.

## If maigo can't open its data

maigo encrypts its local data with a key kept in Android Keystore. If it cannot open that data at startup, it says why: the key is gone, the data is damaged, the device storage is full, or another error. It never creates a new key over existing data.

1. Tap **Try again**.
2. If it fails again, **Reset maigo** appears. After you confirm, it erases the saved servers and maigo settings from this device, then opens the add-server screen. The music on your servers is not affected.

When the storage is full, maigo shows "Storage full" and never offers a reset: free up some space, then tap **Try again**.

## Planned features

The sections below describe features that are not in maigo yet.

### Online and Offline modes (planned)

- **Online mode**: streams tracks not yet stored locally, refreshes metadata from the server (via pull-to-refresh or the refresh action), and flushes queued favorites and scrobbles.
- **Offline mode**: disables all network calls immediately. Uncached tracks and Internet Radio stations appear dimmed so playable local content is obvious at a glance.

### Downloads vs Cache (planned)

- **Downloads**: albums, playlists, or tracks you explicitly download remain available offline until you remove them. You can choose original quality or server-side transcoding independently from streaming quality.
- **Cache**: recently streamed tracks and cover artwork are cached automatically up to a configurable size limit and evicted automatically (LRU) without touching explicit downloads.

### Private listening mode (planned)

Enable **Private session** when you want playback to stay local: maigo skips `Now Playing` updates, skips scrobbling, and does not record tracks in local listening history.
