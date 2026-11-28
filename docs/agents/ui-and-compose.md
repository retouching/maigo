# UI & Jetpack Compose

## Design Process: Mockup First, Page by Page
- Never plan or code a new or changed screen without an HTML mockup validated by the owner (`~/.cache/maigo/scratchpad/mockups/`, never in the repository). The mockup covers every state of the screen: empty, loading, error, success, dialogs.
- There is no upfront visual design: the design system is built page by page. Each validated mockup fixes the tokens (colors, typography, shapes, spacing) and components it introduces, and they are recorded in « Design Rules » below as soon as the mockup is validated.
- Later screens reuse the recorded tokens and components; a deviation needs its own validated mockup.

## Design System (`:core:designsystem`)
- Owns `MaigoTheme` (colors, typography, shapes, spacing), Lucide icons, and the stateless components listed in « Design Rules ».
- Depends only on `:core:model` — never `:core:data`, `:core:database`, or `:core:network`.
- Token files live in `theme/` (`MaigoColors`, `MaigoTypography`, `MaigoShapes`, `MaigoSpacing`, `MaigoSizes`); read them through `MaigoTheme.colors` / `.typography` / `.shapes` / `.spacing` / `.sizes`. Raw colors and dimensions never appear outside them.
- `MaigoFieldRow` takes a `TextFieldState` (the value-based `BasicTextField` is deprecated); password rows use `BasicSecureTextField` through `isPassword` / `passwordVisible`. Font and icon licenses (OFL, ISC) ship in `src/main/assets/licenses/`.

## Design Rules
Source: the validated add-server mockup (2026-11-28). Values are in `dp` / `sp`. Extend this section with each new validated mockup; never contradict it without one.

### Principles
- **Dark only.** One dark scheme, no light theme, no dynamic color (Material You). System bars use `background`.
- **Flat.** No shadow, elevation, tonal tint (`surfaceTint` transparent), gradient, halo, glow, or blur anywhere. Depth comes only from surface color steps.
- **Soft and rounded.** Large radii, pill-shaped buttons and tabs, related fields grouped in one card.
- **Quiet chrome.** One primary action per screen, at the bottom. Secondary information is short, muted, and placed where it does not compete with the title.
- The brand icon (`docs/assets/icon.svg`, vector drawable in `:core:designsystem`) is shown as is: no background tile, no tint, no effect.

### Typography
- Two families (SIL OFL), bundled as variable fonts in `:core:designsystem/src/main/res/font/`. Never use downloadable fonts (they require Google Play Services).
  - **Sora** for titles (screen, page and dialog titles): weight 700 at 22sp and above, 600 below.
  - **Outfit** for everything else (body, labels, tabs, buttons, notes): weights 400, 500, 700.

| Role | Font | Size | Weight | Color |
|---|---|---|---|---|
| Screen title, top-level page (`displaySmall`) | Sora | 26sp | 700 | `text` |
| Screen title, setup and form screens (`headlineSmall`) | Sora | 22sp | 700 | `text` |
| Dialog title (`titleLarge`) | Sora | 19sp | 600 | `text` |
| Primary button | Outfit | 15sp | 700 | `onPrimary` |
| Body, field value, list row (`bodyLarge`) | Outfit | 14sp | 400 | `text` |
| Tab, dialog button (`labelLarge`) | Outfit | 13–14sp | 500 / 700 | `textSecondary` / `text` |
| Alert, dialog body, inline status (`bodyMedium`) | Outfit | 13sp | 400 | per component |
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
| `error` | `#FF8F8A` | error text, invalid field label, alert text and icon |
| `errorSurface` | `#3A1E27` | error alert background |
| `warning` | `#F5C77A` | warning icon (unencrypted connection dialog) |
| `success` | `#6FD3A0` | inline success icon |
| `scrim` | `#05090F` at 72% | behind dialogs |

- The raw logo blue `#267FB6` lives only in the icon; UI accents use `primary`.
- Never use a raw color outside `MaigoColors`. New hues (offline, live, quality badges) are added here with the mockup that introduces them.

### Shapes
| Element | Radius |
|---|---|
| Buttons, tabs, tab track | full (pill) |
| Dialogs | 28dp |
| Grouped field card, list card | 22dp |
| Alerts, popovers | 16dp |

### Sizes & Spacing
- Spacing scale (`MaigoSpacing`): 4, 8, 12, 14, 16, 18, 22, 24dp.
- Screen horizontal padding 18dp; bottom padding 22dp above the system navigation bar.
- Brand icon: 64dp on setup screens (22dp above, 14dp below), 110dp on the splash.
- Title → tabs 16dp; tabs → content 18dp; alert → card 16dp.
- Card row: 12dp vertical / 18dp horizontal padding, label → value 3dp.
- Primary button: 50dp high, full width. Dialog buttons: 44dp high.
- Tab: 7dp × 16dp padding inside a 4dp track padding; touch area extended to 48dp with `minimumInteractiveComponentSize()`.
- Icons (Lucide, 2dp stroke): 20dp in rows (eye toggle), 22dp in top bars, 16dp in alerts and inline status, 26dp at the top of dialogs. Icon buttons keep a 48dp touch area.
- Every interactive element has a touch target of at least 48dp.

### Components
- **`MaigoFieldGroup` / `MaigoFieldRow`**: related fields stacked in one `surface` card, 1dp `divider` between rows, label (11sp `label`) above the value inside the row. Focused row: label turns `primary`, `primary` caret. Optional trailing icon button (password visibility, `contentDescription` "Show password" / "Afficher le mot de passe").
- **`MaigoTabs`**: pill track in `surface`, selected tab in `surfaceHigh` with `text`, others `textSecondary`. Centered under the title. Shown even with a single tab when more options are planned (server type: Subsonic now, Jellyfin later). No subtitle inside a tab (it gets truncated).
- **`MaigoButton`**: `Primary` (filled `primary`, pill, 50dp), `Text` (no background, `primary` text, used for « Cancel » in dialogs). Disabled primary: `surface` background, `placeholder` text. Busy: spinner (16dp, 2dp stroke, `onPrimary`) + verb label (« Connecting » / « Connexion »), 70% opacity, fields locked.
- **`MaigoAlert`**: full-width block above the content it concerns, `errorSurface` background, `error` text, 16dp alert-circle icon, 16dp radius, 12dp × 14dp padding. For errors not tied to a field (network, certificate, server version, local storage).
- **Field errors**: invalid rows get an `error` label; the message (12sp `error`) sits 8dp under the card, indented 18dp. Editing a field clears its error.
- **`MaigoDialog`**: `surface`, 28dp radius, 24dp × 22dp padding, optional centered 26dp icon, centered title and body, actions stacked full width: primary button on top, text button below. Used for confirmations that need an explicit choice (unencrypted HTTP connection, destructive actions).
- **Inline success**: centered 13sp `textSecondary` line with a 15dp `success` check-circle, right under the title. Never a success banner.
- **Secondary note**: 12sp `textSecondary`, centered, pushed to the bottom just above the primary button (12dp gap). Never a floating line between the header and the content.
- **Key/value card** (read-only info): `surface` card, rows with key in `textSecondary` on the left and value in `text` on the right, 1dp dividers.
- **Top bar for sub-steps**: back arrow icon button only, no title in the bar; the screen title stays in the content.

### Deliberate roundings and behaviors
- Mockup gaps of 10px and 6px (alert icon → text, inline status icon → text, dialog title → body) snap to 8dp; dialog body → buttons is 22dp (mockup 20px); dialog buttons are 4dp apart plus the 48dp touch area of each.
- Buttons and tabs have a minimum height (50dp, 44dp, pill) so labels survive large font scales; the 48dp touch area is added around them.
- Pressed feedback is the Material ripple, bounded to the pill or circle shape, on buttons, tabs and icon buttons.
- The password eye button follows the row: disabled when the row is locked.
- Dialog content scrolls vertically when it does not fit.

### Deliberate roundings and behaviors
- Mockup gaps of 10px and 6px (alert icon → text, inline status icon → text, dialog title → body) snap to 8dp; dialog body → buttons is 22dp (mockup 20px); dialog buttons are 4dp apart plus the 48dp touch area of each.
- Buttons and tabs have a minimum height (50dp, 44dp, pill) so labels survive large font scales; the 48dp touch area is added around them.
- Pressed feedback is the Material ripple, bounded to the pill or circle shape, on buttons, tabs and icon buttons.
- The password eye button follows the row: disabled when the row is locked.
- Dialog content scrolls vertically when it does not fit.

### Loading
- **Cold start**: system splash (Android 12+ API, `core-splashscreen` below): `background` + brand icon, nothing else. Then an identical in-app screen takes over and, only if startup exceeds 400ms, shows an indeterminate bar 32dp under the icon (120dp × 4dp, 2dp radius, no gap, track `surface`, indicator `primary`). The bar never flashes on a normal start.
- **Action in progress**: spinner inside the button, never a full-screen loader.
- Later in-shell content loading uses skeletons in `surface` (defined with the first list mockup).

### Copy
- All visible strings in resources: English in `values/`, French in `values-fr/`. No hardcoded text in Compose.
- Plain words from the listener's side (no "API", "token", "endpoint"), active voice, sentence case.
- Errors say what failed and what to check, without apology.
- No em dash (`—`) and no decorative separator (`·`, `•`) in UI copy. No "Coming soon", no invented numbers, no dev or debug mention.
- Every element must earn its place: show exceptions, not normal states.
- Copy follows the owner's "no AI slop" rules.

### Accessibility
- Localized `contentDescription` on every actionable icon; `null` on decorative ones (logo next to a title, alert icon next to its text).
- Errors and alerts are announced (`liveRegion = Polite`).
- Visible focus for keyboard and D-pad: 2dp `primary` outline on the focused control.
- Disabled content keeps its layout and drops to 50% opacity (locked fields) or the disabled button colors.
- Respect the system "Remove animations" setting: skip non-essential motion.

## UDF Feature Contract
- Every feature splits into `<Feature>Route` (injects `ViewModel` via `hiltViewModel()`, collects `uiState.collectAsStateWithLifecycle()`) and stateless `<Feature>Screen(state, onAction)`.
- `ViewModel` exposes a single immutable `StateFlow<UiState>` using `SharingStarted.WhileSubscribed(5_000)`.
- Navigation uses type-safe `@Serializable` routes wired in `:app`'s `NavHost`.

## 120 Hz Performance Rules
- Annotate UI state and models with `@Immutable`; use `ImmutableList` for lists.
- Every `LazyColumn`, `LazyRow`, and `LazyVerticalGrid` must provide stable `key` and `contentType`.
- Pre-compute cover dominant colors on a `64x64` thumbnail off the main thread and store the ARGB `Int` in Room; never compute palettes during composition or scroll.
- In Offline Mode, configure Coil 3 requests with `networkCachePolicy = CachePolicy.DISABLED`.
