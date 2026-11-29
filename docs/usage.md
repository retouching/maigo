# Usage

## Connecting a server

1. On first launch, maigo opens the add-server screen. Enter your Navidrome (or OpenSubsonic) server address, username, and password, then tap **Connect**.
2. An address that starts with `http://` is not encrypted: maigo asks you to confirm before it connects. For `https://`, the server certificate must come from an authority built into Android: authorities you install yourself are not trusted. If your server redirects `http://` to `https://` on the same host and path (a reverse proxy does this), maigo follows that redirect once and saves the `https://` address, so later requests are encrypted. Any other redirect is refused with a message asking you to enter the new address directly.
3. Once connected, name the server and tap **Save**. maigo opens the home screen.
4. The address, username, and password are stored encrypted via Android Keystore.
5. Password managers can fill the username and password, and offer to save them once the connection succeeds. The saved entry is tied to maigo, not to the server address.

## Home

The home screen greets the user by name: "Good morning" from 5:00, "Good afternoon" from 12:00 and "Good evening" from 18:00 (in French, « Bonjour » until 17:59, then « Bonsoir »). The gear at the top right opens the settings. Under the title, the chips All, Albums, Playlists and Artists filter what the home shows. It shows quick tiles (favorites, recent playlists and albums), then the rows Recent, Most played, New albums, Random, Artists, By decade (The 2020s, 2010s, 2000s and 1990s) and one row for each of the two main genres, with covers loaded from the server. A row with nothing in it is not shown. A new account with no favorite and no playlist gets category tiles instead of the quick tiles: Random, which scrolls to the Random row, then the main genres. Every tile and card opens its page: an album, an artist, a playlist, the favorites, or the library filtered on a genre or a decade (the genre tiles and "See all" open that genre). A long press on an album, an artist or a playlist opens its menu.

- **Refresh**: the home refreshes by itself when it is opened or when maigo comes back to the foreground, and the data is more than 15 minutes old. Pulling down refreshes it at any time. If a refresh fails, a notification slides in from the top, over the content, with **Retry** and a close button; it closes by itself after 6 seconds.
- **Offline**: a grey banner shows at the top: "Offline" while the device has no connection, or "Server unreachable" when the connection works but the server does not answer. When the connection comes back, the home refreshes if its data is more than 15 minutes old, and a green banner, "Back online" or "Server reachable again", shows for 3 seconds. The home stays visible: tiles, albums, playlists and the covers seen before. When nothing was ever loaded, the screen reads "No connection" (or "Server unreachable" when only the server does not answer) with a **Retry** button.
- **Other failures**: with nothing saved yet, a server error shows "Loading failed" and **Retry**. A server without music shows "Empty library".
- **Rejected credentials**: when the server refuses the saved username or password, maigo forgets that server (its saved data, covers and credentials) and opens the add-server screen with the address and username filled in, and "Incorrect username or password." shown. Only the password is typed again.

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
