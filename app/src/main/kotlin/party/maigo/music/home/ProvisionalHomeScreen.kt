package party.maigo.music.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.R
import party.maigo.music.core.designsystem.component.MaigoKeyValue
import party.maigo.music.core.designsystem.component.MaigoKeyValueCard
import party.maigo.music.core.designsystem.theme.MaigoTheme

@Composable
fun ProvisionalHomeRoute(viewModel: ProvisionalHomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProvisionalHomeScreen(state = state)
}

/** Server name as the page title, then a read-only card with the address host, username and version. */
@Composable
fun ProvisionalHomeScreen(state: ProvisionalHomeUiState, modifier: Modifier = Modifier) {
    val spacing = MaigoTheme.spacing
    val addressLabel = stringResource(R.string.home_address)
    val usernameLabel = stringResource(R.string.home_username)
    val versionLabel = stringResource(R.string.home_version)
    val items = remember(state, addressLabel, usernameLabel, versionLabel) {
        listOfNotNull(
            state.address?.let { MaigoKeyValue(addressLabel, it) },
            state.username?.let { MaigoKeyValue(usernameLabel, it) },
            state.version?.let { MaigoKeyValue(versionLabel, it) }
        ).toImmutableList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaigoTheme.sizes.screenHorizontalPadding)
            .padding(bottom = MaigoTheme.sizes.screenBottomPadding)
    ) {
        Spacer(Modifier.height(spacing.s18))
        if (state.name.isNotEmpty()) {
            Text(
                text = state.name,
                style = MaigoTheme.typography.displaySmall,
                color = MaigoTheme.colors.text,
                modifier = Modifier
                    .padding(horizontal = spacing.s4)
                    .semantics { heading() }
                    .testTag(ProvisionalHomeTags.TITLE)
            )
            Spacer(Modifier.height(spacing.s18))
        }
        if (items.isNotEmpty()) {
            MaigoKeyValueCard(items = items, modifier = Modifier.testTag(ProvisionalHomeTags.DETAILS))
        }
    }
}
