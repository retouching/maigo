package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.CoverPlaceholder
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val MOSAIC_CELLS = 4
private const val MOSAIC_COLUMNS = 2
private const val SILHOUETTE_ALPHA = 0.75f

/** One image of a detail header: the Coil [model] (null when there is no cover) over its gradient [placeholder]. */
@Immutable
data class MaigoDetailCoverItem(val model: Any?, val placeholder: CoverPlaceholder)

/** What the header shows above the title. */
@Immutable
sealed interface MaigoDetailArt {
    /** Album: 200dp square cover. */
    data class Album(val cover: MaigoDetailCoverItem) : MaigoDetailArt

    /** Artist: 160dp circle; without an image the `User` silhouette shows on the gradient. */
    data class Artist(val cover: MaigoDetailCoverItem) : MaigoDetailArt

    /** Playlist with a cover of its own from the server: one 176dp square image, in place of the mosaic. */
    data class PlaylistCover(val cover: MaigoDetailCoverItem) : MaigoDetailArt

    /** Playlist: 176dp mosaic of 4 covers (missing ones repeat the first, or the [fallback] gradient). */
    data class Playlist(val covers: ImmutableList<MaigoDetailCoverItem>, val fallback: CoverPlaceholder) :
        MaigoDetailArt
}

/**
 * Header of the album, artist and playlist pages (validated mockups 2.1 to 4.1, class `.hero`): the [art] centered
 * 4dp under the top, the [title] (Sora 22sp 700, centered, 14dp above, announced as a heading), an optional
 * [subtitle] (14sp 500) and the [meta] line (12sp `textSecondary`, « 2024, 12 titres, 52 min »). The subtitle is a
 * `primary` link when [onSubtitleClick] is given (the artist of an album; its 48dp touch area comes from `clickable`
 * and does not change the layout, so the gaps stay 4dp), plain `text` otherwise (a playlist's
 * owner). Covers use [MaigoCover], so they fade in over their gradient.
 */
@Composable
fun MaigoDetailHeader(
    title: String,
    art: MaigoDetailArt,
    meta: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSubtitleClick: (() -> Unit)? = null
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val typography = MaigoTheme.typography
    val subtitleStyle = remember(typography) {
        typography.bodyLarge.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
    Column(
        modifier = modifier.fillMaxWidth().padding(top = sizes.detailTop),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DetailArt(art)
        Text(
            text = title,
            style = MaigoTheme.typography.headlineSmall,
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = sizes.detailTitleTop, bottom = sizes.detailTextGap)
                .semantics { heading() }
        )
        if (subtitle != null) {
            if (onSubtitleClick == null) {
                Text(
                    text = subtitle,
                    style = subtitleStyle,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val interactionSource = remember { MutableInteractionSource() }
                Text(
                    text = subtitle,
                    style = subtitleStyle,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            role = Role.Button,
                            onClick = onSubtitleClick
                        )
                )
            }
        }
        Text(
            text = meta,
            style = MaigoTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = sizes.detailTextGap)
        )
    }
}

@Composable
private fun DetailArt(art: MaigoDetailArt) {
    val sizes = MaigoTheme.sizes
    when (art) {
        is MaigoDetailArt.Album -> MaigoCover(
            model = art.cover.model,
            placeholder = art.cover.placeholder,
            shape = MaigoTheme.shapes.line,
            size = sizes.detailAlbumCover,
            modifier = Modifier.testTag(DETAIL_ART_TAG)
        )

        is MaigoDetailArt.Artist -> Box(
            modifier = Modifier.testTag(DETAIL_ART_TAG).size(sizes.detailArtistCover),
            contentAlignment = Alignment.Center
        ) {
            val gradient = remember(art.cover.placeholder) {
                Brush.linearGradient(listOf(art.cover.placeholder.start, art.cover.placeholder.end))
            }
            if (art.cover.model == null) {
                Box(Modifier.size(sizes.detailArtistCover).clip(CircleShape).background(gradient)) {
                    Icon(
                        imageVector = MaigoIcons.User,
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.Center).size(sizes.detailArtistIcon),
                        tint = MaigoTheme.colors.text.copy(alpha = SILHOUETTE_ALPHA)
                    )
                }
            } else {
                MaigoCover(art.cover.model, art.cover.placeholder, CircleShape, sizes.detailArtistCover)
            }
        }

        is MaigoDetailArt.PlaylistCover -> MaigoCover(
            model = art.cover.model,
            placeholder = art.cover.placeholder,
            shape = MaigoTheme.shapes.line,
            size = sizes.detailMosaic,
            modifier = Modifier.testTag(DETAIL_ART_TAG)
        )

        is MaigoDetailArt.Playlist -> Mosaic(art)
    }
}

@Composable
private fun Mosaic(art: MaigoDetailArt.Playlist) {
    val sizes = MaigoTheme.sizes
    val cell = sizes.detailMosaic / MOSAIC_COLUMNS
    val cells = remember(art) {
        List(MOSAIC_CELLS) { index ->
            art.covers.getOrNull(index) ?: art.covers.firstOrNull() ?: MaigoDetailCoverItem(null, art.fallback)
        }
    }
    Column(
        modifier = Modifier
            .testTag(DETAIL_ART_TAG)
            .size(sizes.detailMosaic)
            .clip(MaigoTheme.shapes.line)
    ) {
        for (rowStart in 0 until MOSAIC_CELLS step MOSAIC_COLUMNS) {
            Row {
                for (index in rowStart until rowStart + MOSAIC_COLUMNS) {
                    MaigoCover(cells[index].model, cells[index].placeholder, RectangleShape, cell)
                }
            }
        }
    }
}

internal const val DETAIL_ART_TAG = "detail-art"
