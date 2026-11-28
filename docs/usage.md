# Usage

## Connecting a server

1. On first launch, Maigo opens the add-server screen. Enter your Navidrome (or OpenSubsonic) server address, username, and password, then tap **Connect**.
2. An address that starts with `http://` is not encrypted: Maigo asks you to confirm before it connects. For `https://`, the server certificate must come from an authority built into Android: authorities you install yourself are not trusted.
3. Once connected, name the server and tap **Save**. Maigo opens the home screen with the server address, username, and version.
4. All credentials are stored encrypted via Android Keystore.

## If Maigo can't open your data

Maigo encrypts its local data with a key kept in Android Keystore. If it cannot open that data at startup, it says why: the key is gone, the data is damaged, the device storage is full, or another error. It never creates a new key over existing data.

1. Tap **Try again**.
2. If it fails again, **Reset Maigo** appears. After you confirm, it erases the saved servers and Maigo settings from this device, then opens the add-server screen. The music on your servers is not affected.

When the storage is full, Maigo shows "Storage full" and never offers a reset: free up some space, then tap **Try again**.

## Online and Offline modes

- **Online mode**: streams tracks not yet stored locally, refreshes metadata from the server (via pull-to-refresh or the refresh action), and flushes queued favorites and scrobbles.
- **Offline mode**: disables all network calls immediately. Uncached tracks and Internet Radio stations appear dimmed so playable local content is obvious at a glance.

## Downloads vs Cache

- **Downloads**: albums, playlists, or tracks you explicitly download remain available offline until you remove them. You can choose original quality or server-side transcoding independently from streaming quality.
- **Cache**: recently streamed tracks and cover artwork are cached automatically up to a configurable size limit and evicted automatically (LRU) without touching explicit downloads.

## Private listening mode

Enable **Private session** when you want playback to stay local: Maigo skips `Now Playing` updates, skips scrobbling, and does not record tracks in local listening history.
