package party.maigo.music.startup

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import party.maigo.music.R
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoDialog
import party.maigo.music.core.designsystem.component.MaigoPrimaryButton
import party.maigo.music.core.designsystem.component.MaigoTextButton
import party.maigo.music.core.designsystem.theme.MaigoTheme

/**
 * The local data cannot be opened, with a title and text per cause. The first failure only offers « Try again ».
 * Once a retry has failed too, the text explains the reset and a destructive text button offers it, always
 * confirmed by a dialog. A full disk never offers the reset: its text asks to free space.
 */
@Composable
fun StartupFailureScreen(
    state: StartupState.Failed,
    onRetry: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = MaigoTheme.spacing
    val sizes = MaigoTheme.sizes
    var confirmingReset by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
            .systemBarsPadding()
            .padding(horizontal = sizes.screenHorizontalPadding)
            .padding(bottom = sizes.screenBottomPadding)
            .testTag(StartupTags.FAILURE)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(spacing.s22))
            Image(
                painter = painterResource(DesignR.drawable.ic_maigo),
                contentDescription = null,
                modifier = Modifier.size(sizes.brandIcon)
            )
            Spacer(Modifier.height(spacing.s14))
            Text(
                text = stringResource(state.cause.titleRes()),
                style = MaigoTheme.typography.headlineSmall,
                color = MaigoTheme.colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(spacing.s16))
            Text(
                text = stringResource(state.cause.bodyRes(retried = state.canReset)),
                style = MaigoTheme.typography.bodyLarge,
                color = MaigoTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = spacing.s8)
            )
        }
        MaigoPrimaryButton(
            text = stringResource(if (state.busy) R.string.startup_retrying else R.string.startup_retry),
            onClick = onRetry,
            busy = state.busy,
            modifier = Modifier.testTag(StartupTags.RETRY)
        )
        if (state.canReset) {
            Spacer(Modifier.height(spacing.s4))
            MaigoTextButton(
                text = stringResource(R.string.startup_reset),
                onClick = { confirmingReset = true },
                enabled = !state.busy,
                destructive = true,
                modifier = Modifier.testTag(StartupTags.RESET)
            )
        }
    }

    if (confirmingReset && state.canReset && !state.busy) {
        MaigoDialog(
            title = stringResource(R.string.startup_reset_dialog_title),
            body = stringResource(R.string.startup_reset_dialog_body),
            confirmText = stringResource(R.string.startup_reset_confirm),
            onConfirm = {
                confirmingReset = false
                onReset()
            },
            dismissText = stringResource(R.string.startup_reset_cancel),
            onDismiss = { confirmingReset = false },
            modifier = Modifier.testTag(StartupTags.RESET_DIALOG),
            destructive = true
        )
    }
}

@StringRes
private fun StartupFailure.titleRes(): Int =
    if (this == StartupFailure.Full) R.string.startup_full_title else R.string.startup_failed_title

@StringRes
private fun StartupFailure.bodyRes(retried: Boolean): Int = when (this) {
    StartupFailure.KeyLost -> if (retried) R.string.startup_key_lost_body_retried else R.string.startup_key_lost_body
    StartupFailure.Corrupted ->
        if (retried) R.string.startup_corrupted_body_retried else R.string.startup_corrupted_body
    StartupFailure.Other -> if (retried) R.string.startup_other_body_retried else R.string.startup_other_body
    StartupFailure.Full -> R.string.startup_full_body
}
