package party.maigo.music.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.component.MaigoAlbumCard
import party.maigo.music.core.designsystem.component.MaigoArtistCard
import party.maigo.music.core.designsystem.component.MaigoCover
import party.maigo.music.core.designsystem.component.MaigoDecadeCard
import party.maigo.music.core.designsystem.component.MaigoSectionHeader
import party.maigo.music.core.designsystem.component.rememberStartAnchoredLazyListState
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val TYPE_TILE_ROW = "tile-row"
private const val TYPE_ALBUM_ROW = "album-row"
private const val TYPE_ALBUM = "album"
private const val TYPE_ARTIST_ROW = "artist-row"
private const val TYPE_ARTIST = "artist"
private const val TYPE_DECADE_ROW = "decade-row"
private const val TYPE_DECADE = "decade"

/** The sections of a loaded home, in the order of the mockup: tiles of tracks, albums, artists, decades, genre rows. */
internal fun LazyListScope.loadedItems(content: HomeUiContent.Loaded, targets: HomeTargets) {
    // Tiles sit two per list item (chunked by the mapper), keyed by their first tile.
    items(content.tileRows, key = { it.first().key }, contentType = { TYPE_TILE_ROW }) { row ->
        TileRow(row, targets)
    }
    albumRow("recent", R.string.home_section_recent, content.recent, targets)
    albumRow("latest", R.string.home_section_latest, content.latest, targets)
    albumRow("newest", R.string.home_section_newest, content.newest, targets)
    albumRow("random", R.string.home_section_random, content.random, targets, HomeTags.RANDOM_SECTION)
    artistRow(content.artists, targets)
    decadeRow(content.decades, targets)
    content.genreRows.forEach { row -> genreRow(row, targets) }
}

private fun LazyListScope.albumRow(
    id: String,
    title: Int,
    albums: ImmutableList<HomeAlbumUi>,
    targets: HomeTargets,
    tag: String? = null
) {
    if (albums.isEmpty()) return
    item(key = "$id-header", contentType = TYPE_HEADER) {
        SectionHeader(stringResource(title), tag)
    }
    item(key = "$id-row", contentType = TYPE_ALBUM_ROW) { AlbumRow(albums, targets) }
}

private fun LazyListScope.genreRow(row: HomeGenreRowUi, targets: HomeTargets) {
    if (row.albums.isEmpty()) return
    item(key = "genre-${row.name}-header", contentType = TYPE_HEADER) {
        Row(
            modifier = Modifier.padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MaigoSectionHeader(row.name, Modifier.weight(1f))
            SeeAll { targets.onOpenLibrary(row.name, null) }
        }
    }
    item(key = "genre-${row.name}-row", contentType = TYPE_ALBUM_ROW) { AlbumRow(row.albums, targets) }
}

private fun LazyListScope.artistRow(artists: ImmutableList<HomeArtistUi>, targets: HomeTargets) {
    if (artists.isEmpty()) return
    item(key = "artists-header", contentType = TYPE_HEADER) {
        SectionHeader(stringResource(R.string.home_section_artists), HomeTags.ARTISTS_SECTION)
    }
    item(key = "artists-row", contentType = TYPE_ARTIST_ROW) {
        LazyRow(
            state = rememberStartAnchoredLazyListState(artists.firstOrNull()?.key),
            contentPadding = PaddingValues(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.albumRowGap)
        ) {
            items(artists, key = { it.key }, contentType = { TYPE_ARTIST }) { artist ->
                MaigoArtistCard(
                    name = artist.name,
                    cover = {
                        MaigoCover(
                            model = artist.cover,
                            placeholder = artist.placeholder,
                            shape = CircleShape,
                            size = MaigoTheme.sizes.artistCard
                        )
                    },
                    modifier = Modifier.testTag(artist.key),
                    onClick = { targets.onOpenArtist(artist.menu.id) },
                    onLongClick = { targets.longPress(artist.menu) },
                    onLongClickLabel = targets.menuLabel
                )
            }
        }
    }
}

private fun LazyListScope.decadeRow(decades: ImmutableList<HomeDecadeUi>, targets: HomeTargets) {
    if (decades.isEmpty()) return
    item(key = "decades-header", contentType = TYPE_HEADER) {
        SectionHeader(stringResource(R.string.home_section_decades), null)
    }
    item(key = "decades-row", contentType = TYPE_DECADE_ROW) {
        LazyRow(
            state = rememberStartAnchoredLazyListState(decades.firstOrNull()?.key),
            contentPadding = PaddingValues(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.albumRowGap)
        ) {
            items(decades, key = { it.key }, contentType = { TYPE_DECADE }) { decade ->
                MaigoDecadeCard(
                    title = stringResource(R.string.home_decade, decade.year),
                    placeholder = decade.placeholder,
                    modifier = Modifier.testTag(decade.key),
                    onClick = { targets.onOpenLibrary(null, decade.decade) }
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, tag: String?) {
    MaigoSectionHeader(
        title = title,
        modifier = Modifier
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
    )
}

/** « Tout voir »: 13sp `primary`, 48dp touch area, lowered to sit on the line of the section title. */
@Composable
private fun SeeAll(onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    Text(
        text = stringResource(R.string.home_see_all),
        style = MaigoTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaigoTheme.colors.primary,
        maxLines = 1,
        modifier = Modifier
            .offset(y = (sizes.sectionTop - sizes.sectionBottom) / 2)
            .minimumInteractiveComponentSize()
            .clip(MaigoTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
    )
}

@Composable
private fun AlbumRow(albums: ImmutableList<HomeAlbumUi>, targets: HomeTargets) {
    LazyRow(
        state = rememberStartAnchoredLazyListState(albums.firstOrNull()?.key),
        contentPadding = PaddingValues(horizontal = MaigoTheme.sizes.screenHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(MaigoTheme.sizes.albumRowGap)
    ) {
        items(albums, key = { it.key }, contentType = { TYPE_ALBUM }) { album -> AlbumCard(album, targets) }
    }
}

@Composable
private fun AlbumCard(album: HomeAlbumUi, targets: HomeTargets) {
    MaigoAlbumCard(
        title = album.title,
        subtitle = album.subtitle,
        modifier = Modifier.testTag(album.key),
        onClick = { targets.onOpenAlbum(album.menu.id) },
        onLongClick = { targets.longPress(album.menu) },
        onLongClickLabel = targets.menuLabel
    ) {
        MaigoCover(
            model = album.cover,
            placeholder = album.placeholder,
            shape = RectangleShape,
            size = MaigoTheme.sizes.albumCover
        )
    }
}
