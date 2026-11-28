# UI & Jetpack Compose

## Design Process: Mockup First, Page by Page
- Never plan or code a new or changed screen without an HTML mockup validated by the owner (`~/.cache/maigo/scratchpad/mockups/`, never in the repository). The mockup covers every state of the screen: empty, loading, error, success, dialogs.
- There is no upfront visual design: the design system is built page by page. Each validated mockup fixes the tokens (colors, typography, shapes, spacing) and components it introduces, and they are recorded in this document in the same commit as the code that implements them.
- Later screens reuse the recorded tokens and components; a deviation needs its own validated mockup.

## Design System (`:core:designsystem`)
- Owns Material 3 theme, typography, shapes (`10–12dp` rounded covers), spacing tokens, and stateless reusable primitives.
- Depends only on `:core:model` — never `:core:data`, `:core:database`, or `:core:network`.

## UDF Feature Contract
- Every feature splits into `<Feature>Route` (injects `ViewModel` via `hiltViewModel()`, collects `uiState.collectAsStateWithLifecycle()`) and stateless `<Feature>Screen(state, onAction)`.
- `ViewModel` exposes a single immutable `StateFlow<UiState>` using `SharingStarted.WhileSubscribed(5_000)`.
- Navigation uses type-safe `@Serializable` routes wired in `:app`'s `NavHost`.

## 120 Hz Performance Rules
- Annotate UI state and models with `@Immutable`; use `ImmutableList` for lists.
- Every `LazyColumn`, `LazyRow`, and `LazyVerticalGrid` must provide stable `key` and `contentType`.
- Pre-compute cover dominant colors on a `64x64` thumbnail off the main thread and store the ARGB `Int` in Room; never compute palettes during composition or scroll.
- In Offline Mode, configure Coil 3 requests with `networkCachePolicy = CachePolicy.DISABLED`.
