package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** Top bar for sub-steps: a back arrow only. The screen title stays in the content. */
@Composable
fun MaigoTopBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MaigoIconButton(
            imageVector = MaigoIcons.ArrowLeft,
            contentDescription = stringResource(R.string.maigo_back),
            onClick = onBack,
            modifier = Modifier.offset(x = -MaigoTheme.spacing.s12),
            iconSize = MaigoTheme.sizes.topBarIcon,
            tint = MaigoTheme.colors.text
        )
    }
}
