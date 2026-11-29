package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val SKELETON_ROWS = 6
private val TitleBarWidth = 180.dp
private val MetaBarWidth = 120.dp
private val TrackTitleWidth = 160.dp
private val TrackSubtitleWidth = 100.dp

/**
 * Loading state of a detail page (mockups 2.1 and 3.1): art block of the header's shape and size, title and meta
 * bars, the action row's circle and six track lines of [MaigoSkeleton] blocks. Described as « Loading » (polite
 * live region), like the home skeleton.
 */
@Composable
fun MaigoDetailSkeleton(kind: MaigoDetailSkeletonKind, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    val loadingLabel = stringResource(R.string.maigo_loading)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.screenHorizontalPadding, vertical = sizes.detailTop)
            .semantics {
                contentDescription = loadingLabel
                liveRegion = LiveRegionMode.Polite
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val (artSize, shape) = when (kind) {
            MaigoDetailSkeletonKind.Album -> sizes.detailAlbumCover to MaigoTheme.shapes.line
            MaigoDetailSkeletonKind.Artist -> sizes.detailArtistCover to CircleShape
            MaigoDetailSkeletonKind.Playlist -> sizes.detailMosaic to MaigoTheme.shapes.line
        }
        MaigoSkeleton(Modifier.testTag(DETAIL_ART_TAG).size(artSize), shape)
        MaigoSkeleton(
            Modifier.padding(top = sizes.detailTitleTop).width(TitleBarWidth).height(sizes.skeletonTextHeight * 2),
            MaigoTheme.shapes.tile
        )
        MaigoSkeleton(
            Modifier.padding(top = sizes.detailTitleTop).width(MetaBarWidth).height(sizes.skeletonTextHeight),
            MaigoTheme.shapes.tile
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = MaigoTheme.spacing.s16),
            horizontalArrangement = Arrangement.End
        ) {
            MaigoSkeleton(Modifier.size(sizes.touchTarget), CircleShape)
        }
        repeat(SKELETON_ROWS) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = sizes.trackMinHeight),
                horizontalArrangement = Arrangement.spacedBy(sizes.trackGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MaigoSkeleton(Modifier.size(sizes.trackCover), RectangleShape)
                Column(verticalArrangement = Arrangement.spacedBy(MaigoTheme.spacing.s4)) {
                    MaigoSkeleton(
                        Modifier.width(TrackTitleWidth).height(sizes.skeletonTextHeight),
                        MaigoTheme.shapes.tile
                    )
                    MaigoSkeleton(
                        Modifier.width(TrackSubtitleWidth).height(sizes.skeletonTextHeight),
                        MaigoTheme.shapes.tile
                    )
                }
            }
        }
    }
}
