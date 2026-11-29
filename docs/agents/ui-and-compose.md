# UI & Jetpack Compose

## Design Process: Mockup First, Page by Page
- Never plan or code a new or changed screen without an HTML mockup validated by the owner (`~/.cache/maigo/scratchpad/mockups/`, never in the repository). The mockup covers every state of the screen: empty, loading, error, success, dialogs.
- There is no upfront visual design: the design system is built page by page. Each validated mockup fixes the tokens (colors, typography, shapes, spacing) and components it introduces, and they are recorded in « Design Rules » below as soon as the mockup is validated.
- Later screens reuse the recorded tokens and components; a deviation needs its own validated mockup.

## Design System (`:core:designsystem`)
- Owns `MaigoTheme` (colors, typography, shapes, spacing), Lucide icons, and the stateless components listed in « Design Rules ».
- Depends only on `:core:model` — never `:core:data`, `:core:database`, or `:core:network`.
- Token files live in `theme/` (`MaigoColors`, `MaigoTypography`, `MaigoShapes`, `MaigoSpacing`, `MaigoSizes`); read them through `MaigoTheme.colors` / `.typography` / `.shapes` / `.spacing` / `.sizes`. Raw colors and dimensions never appear outside them.
- `MaigoFieldRow` takes a `TextFieldState` (the value-based `BasicTextField` is deprecated); password rows use `BasicSecureTextField` through `isPassword` / `passwordVisible`. The optional `autofill: ContentType?` is set with `Modifier.semantics { contentType = it }` on the editable field (null by default: no type, password managers ignore the row). Add-server uses `ContentType.Username` and `ContentType.Password`; address and server name stay unmarked (the API has no URL type). After a successful connection the ViewModel sets the one-shot `connected` flag (like `saved`), and `AddServerRoute` calls `LocalAutofillManager.current?.commit()` then sends `ConnectedConsumed`, so the password manager offers to save once per connection. Font and icon licenses (OFL, ISC) ship in `src/main/assets/licenses/`.

## Design Rules
Sources: the validated add-server mockup, the startup failure mockup and the home mockup with its connectivity variant B (2026-11-28). Values are in `dp` / `sp`. Extend this section with each new validated mockup; never contradict it without one.

### Principles
- **Dark only.** One dark scheme, no light theme, no dynamic color (Material You). System bars use `background`.
- **Flat.** No shadow, elevation, tonal tint (`surfaceTint` transparent), halo, glow, or blur anywhere, and no gradient. Depth comes only from surface color steps. The only exceptions, each validated in the home mockup: the cover placeholder (`MaigoCover`), the favorites tile gradient, the skeleton shimmer, and the light upward shadow of `MaigoBottomBar` (owner correction).
- **Soft and rounded.** Large radii, pill-shaped buttons and tabs, related fields grouped in one card.
- **Quiet chrome.** One primary action per screen, at the bottom. Secondary information is short, muted, and placed where it does not compete with the title.
- The brand icon (`docs/assets/icon.svg`, `ic_maigo` in `:core:designsystem`) is a compass with a faceted 5-point star, tilted 10.5°. It is shown as is: no background tile, no tint, no effect. Launcher: `ic_launcher_foreground` (logo inside the 66dp safe zone of the 108dp canvas) on `background`, plus `ic_launcher_monochrome` for themed icons.

### Typography
- Two families (SIL OFL), bundled as variable fonts in `:core:designsystem/src/main/res/font/`. Never use downloadable fonts (they require Google Play Services).
  - **Sora** for titles (screen, page and dialog titles): weight 700 at 22sp and above, 600 below.
  - **Outfit** for everything else (body, labels, tabs, buttons, notes): weights 400, 500, 700.

| Role | Font | Size | Weight | Color |
|---|---|---|---|---|
| Screen title, top-level page (`displaySmall`) | Sora | 26sp | 700 | `text` |
| Screen title, setup and form screens (`headlineSmall`) | Sora | 22sp | 700 | `text` |
| Dialog title (`titleLarge`) | Sora | 19sp | 600 | `text` |
| Section header, empty-state title (`titleMedium`) | Sora | 17sp | 700 | `text` |
| Home greeting (`MaigoGreetingTitle`) | Sora | 26sp stepping down to 20sp | 700 | `text`, name in `primary` |
| Primary button | Outfit | 15sp | 700 | `onPrimary` |
| Body, field value, list row (`bodyLarge`) | Outfit | 14sp | 400 | `text` |
| Tab, dialog button (`labelLarge`) | Outfit | 13–14sp | 500 / 700 | `textSecondary` / `text` |
| Alert, dialog body, inline status (`bodyMedium`) | Outfit | 13sp | 400 | per component |
| Filter chip (`chip`) | Outfit | 12.5sp | 400 (500 selected) | `text` / `onPrimary` |
| Quick tile title (`tileTitle`) | Outfit | 13sp | 700 | `text` |
| Album card title (`cardTitle`) | Outfit | 13sp | 500 | `text` |
| Connectivity banner (`banner`) | Outfit | 12sp | 500 | `textSecondary` / `success` |
| Secondary note, field error (`bodySmall`) | Outfit | 12sp | 400 | `textSecondary` / `error` |
| Field label inside a row (`labelSmall`) | Outfit | 11sp | 500 | `label` |

- Titles: letter spacing −0.2sp. Body line height ≈ 1.4–1.5×.
- Text containers never have fixed heights: everything must survive 200% font scale.

### Colors (`MaigoColors`)
| Token | Hex | Use |
|---|---|---|
| `background` | `#101824` | screen canvas, splash, system bars (the icon's navy) |
| `surface` | `#182335` | grouped field cards, list cards, dialogs, tab track, disabled button |
| `surfaceHigh` | `#1F2C42` | selected tab, popovers |
| `divider` | `#22304A` | 1dp separators between rows inside a card |
| `text` | `#E8EEF6` | primary text and icons |
| `textSecondary` | `#8FA3BA` | secondary text, notes, unselected tabs, inactive icons, row keys |
| `label` | `#9DB8D6` | field labels inside rows |
| `placeholder` | `#5F738C` | placeholders, disabled button text |
| `primary` | `#5FB0EA` | primary button, focused label, caret, links, progress indicator |
| `onPrimary` | `#0B1420` | text and spinner on `primary` |
| `error` | `#FF8F8A` | error text, invalid field label, alert text and icon, destructive button and destructive text button text |
| `errorSurface` | `#3A1E27` | error alert background, destructive button background |
| `warning` | `#F5C77A` | warning icon (unencrypted connection dialog) |
| `success` | `#6FD3A0` | inline success icon, back-online banner text and icon |
| `successSurface` | `#213A3A` | back-online banner background (`success` at 18% over `background`) |
| `favoritesGradientEnd` | `#3388BB` | end of the favorites tile gradient (`primary` to this), nowhere else |
| `scrim` | `#05090F` at 72% | behind dialogs |

- The logo (v2, validated 2026-11-28) uses `#3388BB` for the outer ring, star tips and shaded facets, plus `text` (light ring and facets), `primary` (inner ring, grooves, hub dot), `background` (disc) and `surface` (hub). `#3388BB` lives in the icon and, as the `favoritesGradientEnd` token, in the favorites tile gradient only (the one exception); UI accents use `primary`.
- Never use a raw color outside `MaigoColors`. New hues (offline, live, quality badges) are added here with the mockup that introduces them.

### Shapes
| Element | Radius |
|---|---|
| Buttons, tabs, tab track | full (pill) |
| Dialogs | 28dp |
| Grouped field card, list card | 22dp |
| Alerts, popovers | 16dp |
| Quick tiles (`tile`) | 8dp |
| Inline error line, album covers, bottom bar tab ripple (`line`) | 12dp |

### Sizes & Spacing
- Spacing scale (`MaigoSpacing`): 4, 8, 12, 14, 16, 18, 22, 24dp.
- Screen horizontal padding 18dp; bottom padding 22dp above the system navigation bar.
- Brand icon: 64dp on setup screens (22dp above, 14dp below), 110dp on the splash.
- Title → tabs 16dp; tabs → content 18dp; alert → card 16dp.
- Card row: 12dp vertical / 18dp horizontal padding, label → value 3dp.
- Primary button: 50dp high, full width. Dialog buttons: 44dp high.
- Tab: 7dp × 16dp padding inside a 4dp track padding; touch area extended to 48dp with `minimumInteractiveComponentSize()`.
- Icons (Lucide, 2dp stroke; `MaigoIcons` also holds the paths of the navigation mockup: search, library, settings, shuffle, play, download, more, pin, user, clock, sliders, sort, grid, list, chevron, external link, server, drive, info, image, database, music, play next, queue, log out, trash, code, scale, file, filled heart; `Play`, `MoreHorizontal` and `HeartFilled` are filled, `ListPlus` is the « play next » shape and `ListEnd` the « add to queue » one): 20dp in rows (eye toggle), 22dp in top bars, 16dp in alerts and inline status, 26dp at the top of dialogs. Icon buttons keep a 48dp touch area.
- Every interactive element has a touch target of at least 48dp.
- Home spacing (owner corrections, 2026-11-29): greeting title → chips 16dp and chips → content 16dp, both measured to the 30dp pill (`chipRowOuterPadding` 7dp plus the 9dp the 48dp touch area adds on each side). The empty-state icon keeps its 90dp above (`emptyStateTop`) below that. The pull-to-refresh indicator overlays the top of the list, over the chips: validated by the owner, do not move it to match the mockup.
- Home measures: chip 30dp high / 12dp side padding / 6dp gap; quick tile 48dp high, 2 columns, 8dp gap; album card cover 128dp, 12dp between cards; section header 22dp above / 10dp below; inline error bar 40dp; banner 26dp with a 16dp icon; empty-state icon 40dp (90dp above it on the home); skeleton text bar 12dp; pull indicator 40dp circle with a 22dp spinner; bottom bar icon 22dp. The full table lives in `MaigoSizes`.

### Components
- **`MaigoFieldGroup` / `MaigoFieldRow`**: related fields stacked in one `surface` card, 1dp `divider` between rows, label (11sp `label`) above the value inside the row. Focused row: label turns `primary`, `primary` caret. Optional trailing icon button (password visibility, `contentDescription` "Show password" / "Afficher le mot de passe").
- **`MaigoTabs`**: pill track in `surface`, selected tab in `surfaceHigh` with `text`, others `textSecondary`. Centered under the title. Shown even with a single tab when more options are planned (server type: Subsonic now, Jellyfin later). No subtitle inside a tab (it gets truncated).
- **`MaigoButton`**: `Primary` (`MaigoPrimaryButton`, filled `primary`, pill, 50dp), `Destructive` (`MaigoDestructiveButton`, filled `errorSurface` with `error` text, same sizes, disabled and busy behavior), `Text` (`MaigoTextButton`, no background, `primary` text, used for « Cancel » in dialogs) and destructive text (`MaigoTextButton(destructive = true)`, `error` text). Disabled filled buttons: `surface` background, `placeholder` text. Busy: spinner (16dp, 2dp stroke, in the text color) + verb label (« Connecting » / « Connexion »), 70% opacity, fields locked.
- **`MaigoAlert`**: full-width block above the content it concerns, `errorSurface` background, `error` text, 16dp alert-circle icon, 16dp radius, 12dp × 14dp padding. For errors not tied to a field (network, certificate, server version, local storage).
- **`MaigoCover`**: square cover (`model`, `CoverPlaceholder`, `shape`, `size`), Coil `AsyncImage` requested at the displayed size in px, `contentDescription = null` (the text beside it names the item). The placeholder gradient (`CoverPlaceholder(start, end)`, a stable hue per key from `coverPlaceholderFor(key)`) is drawn under the image: it shows until the image has loaded, on error and without a model. The image fades in over 150ms (`crossfade`, `COVER_FADE_MILLIS`) when it replaces the gradient; Coil skips the fade for a memory-cache hit, and there is no fade when the system « Remove animations » setting is on (`LocalAnimationsEnabled`). `coverPlaceholderFor` is the only source of these colors; call it in a mapper, never during composition.
- **Field errors**: invalid rows get an `error` label; the message (12sp `error`) sits 8dp under the card, indented 18dp. Editing a field clears its error.
- **`MaigoDialog`**: `surface`, 28dp radius, 24dp × 22dp padding, optional centered 26dp icon, centered title and body, actions stacked full width: primary button on top, text button below. Used for confirmations that need an explicit choice (unencrypted HTTP connection, destructive actions). `destructive = true` puts a 44dp `MaigoDestructiveButton` on top instead of the primary button; « Cancel » stays a `primary` text button. The reset dialog has no icon.
- **Inline success**: centered 13sp `textSecondary` line with a 15dp `success` check-circle, right under the title. Never a success banner.
- **Secondary note**: 12sp `textSecondary`, centered, pushed to the bottom just above the primary button (12dp gap). Never a floating line between the header and the content.
- **Key/value card** (read-only info): `surface` card, rows with key in `textSecondary` on the left and value in `text` on the right, 1dp dividers.
- **Top bar for sub-steps**: back arrow icon button only, no title in the bar; the screen title stays in the content.
- **Destructive actions** (pattern): never offered first. A destructive action appears only after a retry has failed, as a destructive text button 4dp under the primary button (plus the 48dp touch area), and it always opens a `MaigoDialog` with `destructive = true` before running. Example: « Reset maigo » on the startup failure screen.

- **`MaigoGreetingTitle(greeting, name)`**: `BasicText` with `TextAutoSize.StepBased(20sp..26sp)`, one line, « … » at the minimum size. The `AnnotatedString` (name in `primary`) is built in a `remember(greeting, name)`. `lineHeight` is unspecified so it follows the resolved size. Announced as a heading.
- **`MaigoFilterChip(text, selected, onClick)`**: pill, 30dp high, 12dp side padding, 12.5sp. Selected: `primary` / `onPrimary` 500; otherwise `surface` / `text`. `Role.RadioButton` selectable, placed in `MaigoFilterChipRow` (a `selectableGroup` row, 6dp gap). The 48dp touch area is added by `minimumInteractiveComponentSize()`, so a chip row is 48dp high (6dp visible gap between chips, 30dp pill centered).
- **`MaigoQuickTile(title, onClick, cover)`** / **`MaigoFavoritesTile(title, onClick)`**: `surface`, 48dp high, 8dp radius; the `cover` slot is the 48dp square (pass a `RectangleShape` `MaigoCover`: the tile rounds its corners); title 13sp 700, 8dp each side, one line « … ». The favorites tile's cover is a `primary` to `favoritesGradientEnd` 135° gradient with a 22dp `onPrimary` Lucide heart. Grid: 2 columns, 8dp gap (task-side layout). `onClick` is optional: without it the tile (and `MaigoAlbumCard`, `MaigoFilterChip`, `MaigoBottomBarItem`) has no click action and no ripple (chips and tabs still announce their selected state), for items whose screen does not exist yet.
- **`MaigoAlbumCard(title, subtitle, onClick, cover)`**: 128dp wide; the `cover` slot is clipped to 12dp and alone shows the press ripple; the text area stays square (pass a 128dp `RectangleShape` `MaigoCover`); title 13sp 500 8dp under it, subtitle 12sp `textSecondary`, one line each. Rows: 12dp between cards.
- **`MaigoSectionHeader(title)`**: Sora 17sp 700, 22dp above, 10dp below, announced as a heading.
- **`MaigoSkeleton(modifier, shape)`**: block painted `surface` to `surfaceHigh` to `surface`, the light band sweeping in 1.3s (`LinearEasing`; one brush three times the block width built in `drawWithCache`, only translated per frame, no recomposition and no per-frame allocation). Still (band centered) when the system animator duration scale is 0 (`LocalAnimationsEnabled`). Size comes from the caller.
- **`MaigoInlineError(text, actionLabel, onAction, onDismiss)`**: `errorSurface` bar, 40dp high, 12dp radius, message 13sp `error` (`liveRegion = Polite`, on the message only so the two actions stay separate nodes), action 13sp 700 `text`, 8dp gaps, 16dp close cross in a 28dp box 6dp from the end (inside a 48dp touch area), `textSecondary`, with the « Close » / « Fermer » description from `:core:designsystem` resources. Both actions have a 48dp touch area: the layout is 48dp high (the bar is drawn 40dp, centered, and grows with the text at large font scales; the message is never cut), so callers use 4dp less vertical margin than the mockup.
- **`MaigoConnectivityBanner(state, noConnectionText, serverUnreachableText, backOnlineText, serverBackOnlineText)`** with `MaigoConnectivityState { Hidden, NoConnection, ServerUnreachable, BackOnline, ServerBackOnline }`: full-width strip, 26dp high, 12sp 500, 16dp icon 6dp before the text, centered. `NoConnection` (`MaigoIcons.WifiOff`, crossed wifi) and `ServerUnreachable` (`MaigoIcons.ServerOff`, crossed server, from the validated mockup `2026-11-29-reseau-ou-serveur.html`): `surfaceHigh` / `textSecondary`; `BackOnline` and `ServerBackOnline` (check): `successSurface` / `success`. Expands and collapses in height (`AnimatedVisibility`, instant when animations are off), keeps the last state's texts while collapsing, `liveRegion = Polite`. Sits at the very top of the screen.
- **`MaigoEmptyState(icon, title, body?, actionLabel?, onAction?)`**: centered column, 40dp `textSecondary` icon, Sora 17sp title, 14sp `textSecondary` body capped at 240dp, optional primary pill (40dp high, 20dp side padding, 14sp 700, 48dp touch area) shown only when both `actionLabel` and `onAction` are given. 8dp between elements.
- **`MaigoErrorNotification(text, actionLabel, onAction, onDismiss)`** / **`MaigoNotificationHost(visible, text, actionLabel, onAction, onDismiss)`** (mockup figures 1.3 and 2.6): `errorSurface` block, 16dp radius, flat, 48dp high at least (grows with the text), 10dp margin each side. 16dp alert icon, message 13sp `error` (`liveRegion = Polite`), action 13sp 700 `text`, 14dp cross `textSecondary` in a 28dp box (48dp touch area, « Close »). No time or progress bar. The host is placed as a sibling over the content in a `Box` (never in a `Column`: it would take room), under the status bar and the connectivity banner (the caller sets its padding). While it slides out it keeps the last non-blank text. It slides in from the top (-70dp to 0 with a fade, 350ms, decelerating; instant when `LocalAnimationsEnabled` is false) and calls `onDismiss` after 6s, or after `LocalAccessibilityManager.calculateRecommendedTimeoutMillis(6000, icons, text, controls)` when longer; the timer restarts when the text changes. The caller owns `visible`.
- **`MaigoBottomBar(items)`** with `MaigoBottomBarItem(label, icon, selected, onClick)`: `background`, 1dp `divider` top border, light shadow cast upward (10dp gradient of `scrim` at 28%, the only shadow in the app, drawn above the bar's bounds: the host must not clip it), extends under the system navigation bar. Tab: 22dp icon over an 11sp label, 3dp apart; active `text`, others `textSecondary`; `Role.Tab`. One tab sits 36dp from the start (validated mockup), several share the width in equal parts (four tabs in the app: house, search, library, heart).
- **`MaigoActionRow(onShuffleClick, onPlayClick, favoriteState, onFavoriteClick, downloadEnabled, onDownloadClick, onMoreClick, meta, playEnabled)`** (mockup 2.2, v2 feedback): placed full width (it adds the 18dp margin minus the 12dp inside each icon button, so icons line up with the text). It has no vertical margin: the caller puts 14dp above and 6dp below it (mockup `.acts`; tasks 17, 18 and 21). Left: heart (`MaigoFavoriteState`: `None` outline `text`, `Favorite` filled `primary`, `Pending` filled `textSecondary` + 13dp clock badge; hidden when `favoriteState` is null), download (disabled until downloads exist), « … » (hidden when `onMoreClick` is null); or, for favorites, download then `meta` (12sp `textSecondary`) with no heart and no « … ». Right: shuffle (icon only) and play as a filled 48dp `primary` circle. Every icon is 24dp in a 48dp button without background, on the play circle's axis. Disabled (`playEnabled` false, or download): `placeholder` icons, `surfaceHigh` circle, announced as disabled, no click. Descriptions: « Add to favorites » / « Remove from favorites » / « Favorite waiting to be sent », « Download », « More actions », « Shuffle », « Play ».
- **`MaigoTrackRow(title, artists, durationText, onMoreClick, number, leadingCover, favoriteState, onClick)`** (mockups 2.2 and 4.1): 52dp at least; leading 20dp number (13sp `textSecondary`, tabular digits `tnum`) or a 40dp `leadingCover`; title 14sp, `artists` 12sp hidden when null; 14dp heart (`primary`, or gray with an 11dp badge and 9dp clock hanging 5dp right and 4dp below while pending; announced), duration 12sp tabular; « … » 18dp icon in a real 48dp button laid out in the row (4dp after the duration, its icon centre 8dp inside the 18dp screen margin, 26dp from the screen edge); the row is placed full width and adds its own 18dp start and 2dp end padding, so the whole 48dp is hittable. The text part is one merged node (`track-row-content`); « … » stays separate. Clickable only when `onClick` is given (not yet: playback comes later), else no click action and no ripple. Callers pre-format `durationText` in the mapper.
- **`MaigoDiscHeader(number)`** (2.3): disc icon + « Disc N » 13sp 500 `textSecondary`, 24dp above, 4dp below, a heading. **`MaigoListFooter(text)`**: 12sp `textSecondary` centered (« 12 titres, 52 min »). Info lines use commas (« 2024, 12 titres, 52 min »), never `·`.
- **`MaigoDetailHeader(title, art, meta, subtitle, onSubtitleClick)`** with `MaigoDetailArt` (`Album` 200dp cover, `Artist` 160dp circle with the `User` silhouette (56dp, `text` at 75%) on the gradient when `cover.model` is null, `Playlist` 176dp mosaic of 4 covers at 12dp radius, missing cells repeat the first cover or the fallback gradient) and `MaigoDetailCoverItem(model, placeholder)`. Title Sora 22sp 700 centered (heading), subtitle 14sp 500: `primary` link when `onSubtitleClick` is set (album artist; the 48dp touch area comes from `clickable` itself, never `minimumInteractiveComponentSize`, so the 4dp gaps stay), `text` otherwise (playlist owner); both one line with `…`; meta 12sp `textSecondary`. Artist images come only from `getCoverArt` with the artist's `coverArt`, else gradient + silhouette. **`MaigoDetailSkeleton(kind)`** (`Album`, `Artist`, `Playlist`): same art size, title and meta bars, action circle and six track lines of `MaigoSkeleton`, described « Loading ». The art blocks carry the test tag `detail-art` (`DETAIL_ART_TAG`); track rows and badges carry `TRACK_ROW_TAG`, `TRACK_ROW_CONTENT_TAG`, `TRACK_BADGE_TAG`, `ACTION_BADGE_TAG` (internal constants).

### Screens
- **Startup failure** (`StartupFailureScreen`, `:app`): setup layout. 64dp brand icon (22dp above, 14dp below), `headlineSmall` title centered, 16dp, body in `bodyLarge` `textSecondary` centered with 8dp side inset (mockup 6px), then « Try again » as the primary button at the bottom (busy label « Trying again »). Title and body depend on the cause (lost key, damaged data, other error, full storage). The first failure shows the first sentence only. After a failed retry the body adds a factual sentence about what a reset erases and the destructive text button « Reset maigo » appears under the primary button, disabled while busy. Full storage (« Storage full ») never offers the reset.
- **Connectivity banner host** (`MaigoApp`, `:app`): in the `NeedsServer` and `Ready` states a `Column` applies the status bar inset once (`windowInsetsPadding(WindowInsets.statusBars)`, which consumes it), then `MaigoConnectivityBanner`, then the navigation. The banner sits under the status bar; screens below that also use `statusBarsPadding()` (the home) get no second inset, shown or collapsed. The host adds no clip, so the bottom bar shadow is intact. `ConnectivityBannerViewModel` drives it: `Hidden` online at start, then `NoConnection` or `ServerUnreachable`; coming back shows the green step that names the state that ended (`BackOnline` « Back online » or `ServerBackOnline` « Server reachable again ») for 3 s, never without a shown grey state; going straight from one grey state to the other switches the text and icon without a green step.

- **Home** (`HomeScreen` in `:feature:home`, route `HomeDestination`): `MaigoGreetingTitle` fixed at the top (« Bonjour » 5:00 to 17:59, « Bonsoir » otherwise, shown only once the account name is known, the empty title keeps its height, computed with `Clock.nowEpochMillis()` and `Clock.zone()`, the greeting flips at the next 5:00 / 18:00 of that zone), then one `LazyColumn` inside a `PullToRefreshBox` so a pull works in every state, then `MaigoBottomBar` with the single « Home » tab. The list holds, in order: the inline error line, the filter chips, the quick tiles (Favorites, playlists, then albums, 8 at most, chunked 2 per item), then the rows « Recent », « Most played » and « New albums » (`LazyRow`, 20 cards at most). The mapper chunks the tiles into rows of two (`tileRows`), so composition does not. Every lazy item has a `key` (`tile-favorites`, `tile-playlist-<id>`, `tile-album-<id>`, `recent-<id>`, `frequent-<id>`, `newest-<id>`) and a `contentType`. The pull indicator is custom (flat `surfaceHigh` disc, `primary` spinner) because the Material one casts a shadow. Chips, tiles and cards are inert for now (no click action, no ripple) since their screens do not exist. The ten states of the validated mockups (states 1 to 8 in `2026-11-28-accueil.html`, 5b in `2026-11-29-reseau-ou-serveur.html`, 9 in `2026-11-28-accueil-echec-chargement.html`):
  1. `Loading`: empty cache while the first refresh runs; skeleton tiles and rows, list described as « Loading », polite live region.
  2. `Loaded`: tiles and rows from the cache.
  3. `Loaded` while a pull refreshes: the indicator only (`isRefreshing` is set by a pull alone; the silent refresh on open and a retry show nothing).
  4. `Loaded` with the error line.
  5. `NoConnectionEmpty`: empty cache and the refresh failed with `NetworkUnavailable`, or with any network error while the connection state is `NoConnection`; `MaigoEmptyState` (wifi-off), « No connection », « Nothing is saved on the device yet. », Retry.
  5b. `ServerUnreachableEmpty`: empty cache and the refresh failed with `Unreachable` or `Timeout` while a connection exists; `MaigoEmptyState` (server-off), « Server unreachable », « The server is not responding and nothing is saved on the device yet. », Retry.
  6. `EmptyLibrary`: the server answered and has no music; « Empty library », « No music on the server yet. », no action.
  7. Banner `NoConnection` or `ServerUnreachable`.
  8. Banner `BackOnline` or `ServerBackOnline` (3 s).
  9. `LoadFailed`: empty cache and any other failure than the network and rejected credentials (server error...); `MaigoEmptyState` with the alert icon, « Loading failed » (`home_load_failed`), no body, Retry. The error line keeps « Refresh failed » (`home_refresh_error`).
- **Rejected credentials (sign-out flow)**: a refresh that fails with `DomainError.Unauthorized` (Subsonic error 40 only; error 50 maps to `DomainError.Forbidden` on catalog calls and error 41 to `ServerError(41)`, neither signs out: with a cache the error line shows, with an empty cache `LoadFailed`), whether the home has a cache or not and whatever started it (open, pull, retry, return to the app, reconnection), makes `HomeViewModel` read the address and username from `ServerRepository.credentials`, call `ServerRepository.signOut(serverId)`, then send one `HomeEvent.SignedOut(address, username)` through a buffered channel. The content stays `Loading` meanwhile (never a flash of `LoadFailed`). `signOut` succeeds as soon as the server row is deleted (leftovers are logged and purged at the next start), and the event is sent then; a sign-out whose row could not be deleted sends no event and the failure shows like any other error, the next rejection tries again. `HomeRoute` collects the event and calls `onSignedOut`; `MaigoNavHost` is the only place that navigates: `AddServerDestination(address, username, credentialsRejected = true)` with the home popped (`popUpTo<HomeDestination> { inclusive = true }`, so Back closes the app). The same moment `StartupViewModel` goes from `Ready` to `NeedsServer` (the server row is gone), but `MaigoApp` keeps one branch for both and `MaigoNavHost` reads `startAtHome` once, so that change navigates nowhere: the event is the single trigger. The add-server screen takes the destination as an assisted `AddServerViewModel` argument (no `SavedStateHandle`): the address and username fields are prefilled, the password stays empty, and the screen starts with the credentials error (`add_server_error_credentials`, shown on the fields). The address and username are not stored by maigo beyond the navigation state (arguments, saved instance state) and the view model, and never logged (`HomeEvent.SignedOut` and `AddServerDestination` print no field).
- **Inline error line pattern**: a refresh failure with content on screen shows `MaigoInlineError` under the title, as the first item of the list so it scrolls away with the content, whether a track plays or not. Never a bar at the bottom (that space belongs to the mini-player and the navigation bar). It shows only while the failure happened with the banner online, the line was not closed, the banner is online now and the content is `Loaded`; it hides when the banner shows offline. The action retries with `force`, the cross closes it until the next failure.
- **Connectivity banner pattern**: the banner is the only signal of the network state, at the very top, under the status bar, in the host (`MaigoApp`), never inside a screen. It follows `ConnectivityStatus.state` (core/data): `NoConnection` when Android reports no validated network (it wins), `ServerUnreachable` when the last server call failed for a network reason, `Online` otherwise. Each grey state has its own text and icon; the green step names the state that ended and lasts 3 s; one grey state switches directly to the other. The home hides its refresh error line while the state is not `Online`, and its empty state splits into no connection and server unreachable. The home refreshes when the network returns (`ConnectivityStatus.online` false to true), when the app is reopened and on pull.
- **Covers and Coil 3**: covers use `MaigoCover` with a `CoverArt(serverId, coverArtId)` model. The signed `getCoverArt` URL holds the user name, token and salt, so it never becomes a cache key: the memory and disk keys are `<serverId>/<coverArtId>/<sizePx>` (see architecture.md). In Offline Mode (planned) requests will use `networkCachePolicy = CachePolicy.DISABLED`; the disk cache (`cacheDir/covers`, 200 MB) keeps the covers already seen.
- **Time**: UI code never calls `ZoneId.systemDefault()` or `LocalTime.now()`; it reads `Clock.nowEpochMillis()` and `Clock.zone()` (`SystemClock` returns the system zone, `FakeClock(zoneId)` is settable, UTC by default).

### Deliberate roundings and behaviors
- Mockup gaps of 10px and 6px (alert icon → text, inline status icon → text, dialog title → body) snap to 8dp; dialog body → buttons is 22dp (mockup 20px); dialog buttons are 4dp apart plus the 48dp touch area of each.
- Buttons and tabs have a minimum height (50dp, 44dp, pill) so labels survive large font scales; the 48dp touch area is added around them.
- Pressed feedback is the Material ripple, bounded to the pill or circle shape, on buttons, tabs and icon buttons.
- The password eye button follows the row: disabled when the row is locked.
- Dialog content scrolls vertically when it does not fit.

### Loading
- **Cold start**: system splash (Android 12+ API, `core-splashscreen` below; activity theme `Theme.Maigo.Starting`, icon `ic_splash` at 110dp): `background` + brand icon, nothing else. The splash is kept only until the first Compose composition. Then an identical in-app screen (`MaigoStartupLoader`, while `StartupState.Loading`) takes over and, only if startup exceeds 400ms, shows an indeterminate bar 32dp under the icon (120dp × 4dp, 2dp radius, no gap, track `surface`, indicator `primary`). The bar never flashes on a normal start.
- **Action in progress**: spinner inside the button, never a full-screen loader.
- In-shell content loading uses `MaigoSkeleton` blocks (the home `Loading` state). A pull to refresh shows only the pull indicator, never a full-screen spinner over existing content.

### Copy
- All visible strings in resources: English in `values/`, French in `values-fr/`. No hardcoded text in Compose.
- Plain words from the listener's side (no "API", "token", "endpoint"), active voice, sentence case.
- Errors say what failed, without apology and without telling the listener what to do. Actions live in buttons, never in sentences.
- Neutral voice: no direct address. French never uses « tu » or « vous » (nor « ton », « votre »…); English avoids « you » and « your ». Write « les données de maigo », « l'appareil », or a noun phrase instead.
- No instruction sentences in body text (« Réessayez », « Vérifiez l'adresse », « Tirer vers le bas pour actualiser », « Give this server a name »). State the fact; the button carries the action (« Réessayer »). Button labels, titles and field labels keep their infinitive or verb form (« Ajouter un serveur », « Réessayer »).
- No em dash (`—`) and no decorative separator (`·`, `•`) in UI copy. No "Coming soon", no invented numbers, no dev or debug mention.
- Every element must earn its place: show exceptions, not normal states.
- Copy follows the owner's "no AI slop" rules.
- The app name is written "maigo", always lowercase, even at the start of a sentence or in a title. Code identifiers (`MaigoTheme`, `Theme.Maigo`) keep their casing.

### Accessibility
- Localized `contentDescription` on every actionable icon; `null` on decorative ones (logo next to a title, alert icon next to its text).
- Errors and alerts are announced (`liveRegion = Polite`).
- Visible focus for keyboard and D-pad: 2dp `primary` outline on the focused control.
- Disabled content keeps its layout and drops to 50% opacity (locked fields) or the disabled button colors.
- Respect the system "Remove animations" setting: skip non-essential motion (`LocalAnimationsEnabled` in `:core:designsystem`, provided once by `MaigoTheme` from one `ContentObserver` on the animator duration scale, so no component observes the setting itself, which would be a binder call per cover during a scroll: skeleton shimmer static, cover fade off, banner height change instant).

## UDF Feature Contract
- Every feature splits into `<Feature>Route` (injects `ViewModel` via `hiltViewModel()`, collects `uiState.collectAsStateWithLifecycle()`) and stateless `<Feature>Screen(state, onAction)`.
- `ViewModel` exposes a single immutable `StateFlow<UiState>` using `SharingStarted.WhileSubscribed(5_000)`.
- Navigation uses type-safe `@Serializable` routes wired in `:app`'s `NavHost`.

## 120 Hz Performance Rules
- Annotate UI state and models with `@Immutable`; use `ImmutableList` for lists.
- Every `LazyColumn`, `LazyRow`, and `LazyVerticalGrid` must provide stable `key` and `contentType`.
- Pre-compute cover dominant colors on a `64x64` thumbnail off the main thread and store the ARGB `Int` in Room; never compute palettes during composition or scroll.
- In Offline Mode (planned), configure Coil 3 requests with `networkCachePolicy = CachePolicy.DISABLED`.
