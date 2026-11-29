package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val ACCOUNT_AVATAR_TAG = "account-avatar"
internal const val ACCOUNT_MARK_TAG = "account-mark"

/**
 * Server header of the settings page (validated mockup 9.x, classes `.acct` and `.av2`): a 56dp `surfaceHigh`
 * circle holding the server's brand [mark], then the [name] (Sora 19sp 700) and a [line] under it (12sp
 * `textSecondary`), 14dp apart and 20dp above the next group. The mark slot is clipped to 32dp at most whatever
 * the content asks, and the logo is drawn as is (no tint, no halo). Without a [mark], a generic server icon stands in.
 */
@Composable
fun MaigoAccountHeader(
    name: String,
    line: String,
    modifier: Modifier = Modifier,
    mark: @Composable () -> Unit = { GenericServerMark() }
) {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = modifier.padding(bottom = sizes.accountBottom),
        horizontalArrangement = Arrangement.spacedBy(sizes.accountGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(sizes.accountAvatar)
                .testTag(ACCOUNT_AVATAR_TAG)
                .clip(CircleShape)
                .background(MaigoTheme.colors.surfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(sizes.brandMarkMax).testTag(ACCOUNT_MARK_TAG).clipToBounds(),
                contentAlignment = Alignment.Center
            ) { mark() }
        }
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = name,
                style = MaigoTheme.typography.accountName.copy(color = MaigoTheme.colors.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = line,
                style = MaigoTheme.typography.bodySmall.copy(color = MaigoTheme.colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = sizes.accountLineTop)
            )
        }
    }
}

@Composable
private fun GenericServerMark() {
    Icon(
        imageVector = MaigoIcons.Server,
        contentDescription = null,
        modifier = Modifier.size(MaigoTheme.sizes.topBarIcon),
        tint = MaigoTheme.colors.textSecondary
    )
}
