package party.maigo.music.feature.server

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.core.designsystem.component.MaigoAlert
import party.maigo.music.core.designsystem.component.MaigoDialog
import party.maigo.music.core.designsystem.component.MaigoFieldError
import party.maigo.music.core.designsystem.component.MaigoFieldGroup
import party.maigo.music.core.designsystem.component.MaigoFieldRow
import party.maigo.music.core.designsystem.component.MaigoInlineStatus
import party.maigo.music.core.designsystem.component.MaigoNote
import party.maigo.music.core.designsystem.component.MaigoPasswordVisibilityButton
import party.maigo.music.core.designsystem.component.MaigoPrimaryButton
import party.maigo.music.core.designsystem.component.MaigoTabs
import party.maigo.music.core.designsystem.component.MaigoTopBar
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

@Composable
fun AddServerScreen(
    state: AddServerUiState,
    addressState: TextFieldState,
    usernameState: TextFieldState,
    passwordState: TextFieldState,
    nameState: TextFieldState,
    onAction: (AddServerAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = MaigoTheme.spacing
    val sizes = MaigoTheme.sizes
    BackHandler(enabled = state.step == AddServerStep.Naming) { onAction(AddServerAction.Back) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // Connect and Save start work that ends in a dialog or a new step: close the keyboard first so the form
    // (imePadding) does not move under the next tap.
    val submit: (AddServerAction) -> Unit = { action ->
        focusManager.clearFocus()
        keyboard?.hide()
        onAction(action)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = sizes.screenHorizontalPadding)
            .padding(bottom = sizes.screenBottomPadding)
    ) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (state.step) {
                AddServerStep.Credentials -> CredentialsContent(
                    state = state,
                    addressState = addressState,
                    usernameState = usernameState,
                    passwordState = passwordState,
                    onAction = onAction
                )
                AddServerStep.Naming -> NamingContent(state = state, nameState = nameState, onAction = onAction)
            }
        }
        when (state.step) {
            AddServerStep.Credentials -> {
                MaigoNote(stringResource(R.string.add_server_compatibility))
                Spacer(Modifier.height(spacing.s12))
                MaigoPrimaryButton(
                    text = stringResource(
                        if (state.isBusy) R.string.add_server_connecting else R.string.add_server_connect
                    ),
                    onClick = { submit(AddServerAction.Connect) },
                    enabled = state.canSubmit || state.isBusy,
                    busy = state.isBusy,
                    modifier = Modifier.testTag(AddServerTags.CONNECT)
                )
            }
            AddServerStep.Naming -> MaigoPrimaryButton(
                text = stringResource(if (state.isBusy) R.string.add_server_saving else R.string.add_server_save),
                onClick = { submit(AddServerAction.Save) },
                enabled = state.canSubmit || state.isBusy,
                busy = state.isBusy,
                modifier = Modifier.testTag(AddServerTags.SAVE)
            )
        }
    }

    if (state.showCleartextDialog) {
        MaigoDialog(
            title = stringResource(R.string.add_server_cleartext_title),
            body = stringResource(R.string.add_server_cleartext_body),
            confirmText = stringResource(R.string.add_server_cleartext_continue),
            onConfirm = { onAction(AddServerAction.ConfirmCleartext) },
            dismissText = stringResource(R.string.add_server_cleartext_cancel),
            onDismiss = { onAction(AddServerAction.DismissCleartext) },
            modifier = Modifier.testTag(AddServerTags.CLEARTEXT_DIALOG),
            icon = MaigoIcons.LockOpen,
            confirmModifier = Modifier.testTag(AddServerTags.CLEARTEXT_CONFIRM),
            dismissModifier = Modifier.testTag(AddServerTags.CLEARTEXT_CANCEL)
        )
    }
}

@Composable
private fun CredentialsContent(
    state: AddServerUiState,
    addressState: TextFieldState,
    usernameState: TextFieldState,
    passwordState: TextFieldState,
    onAction: (AddServerAction) -> Unit
) {
    val spacing = MaigoTheme.spacing
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val locked = state.isBusy
    val addressFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { addressFocus.requestFocus() }
    val tabLabel = stringResource(R.string.add_server_tab_subsonic)
    val tabs = remember(tabLabel) { persistentListOf(tabLabel) }
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val credentialsError = errorText.takeIf { state.credentialsInError }
    val addressError = errorText.takeIf { state.addressInError }
    val fieldError = credentialsError ?: addressError

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(spacing.s22))
        Image(
            painter = painterResource(DesignR.drawable.ic_maigo),
            contentDescription = null,
            modifier = Modifier.size(MaigoTheme.sizes.brandIcon)
        )
        Spacer(Modifier.height(spacing.s14))
        ScreenTitle(stringResource(R.string.add_server_title), Modifier.testTag(AddServerTags.TITLE))
        Spacer(Modifier.height(spacing.s16))
        MaigoTabs(
            tabs = tabs,
            selectedIndex = 0,
            onSelect = {}
        )
        Spacer(Modifier.height(spacing.s18))
    }
    state.alertError?.let {
        MaigoAlert(text = stringResource(it.messageRes()), modifier = Modifier.testTag(AddServerTags.ALERT))
        Spacer(Modifier.height(spacing.s16))
    }
    MaigoFieldGroup {
        MaigoFieldRow(
            label = stringResource(R.string.add_server_address),
            state = addressState,
            modifier = Modifier.focusRequester(addressFocus).testTag(AddServerTags.ADDRESS),
            placeholder = stringResource(R.string.add_server_address_placeholder),
            errorMessage = addressError,
            enabled = !locked,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next
            )
        )
        MaigoFieldRow(
            label = stringResource(R.string.add_server_username),
            state = usernameState,
            modifier = Modifier.testTag(AddServerTags.USERNAME),
            placeholder = stringResource(R.string.add_server_username_placeholder),
            errorMessage = credentialsError,
            enabled = !locked,
            autofill = ContentType.Username,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            )
        )
        MaigoFieldRow(
            label = stringResource(R.string.add_server_password),
            state = passwordState,
            modifier = Modifier.testTag(AddServerTags.PASSWORD),
            placeholder = stringResource(R.string.add_server_password_placeholder),
            errorMessage = credentialsError,
            enabled = !locked,
            isPassword = true,
            autofill = ContentType.Password,
            passwordVisible = passwordVisible,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { if (state.canSubmit) onAction(AddServerAction.Connect) },
            trailing = {
                MaigoPasswordVisibilityButton(
                    visible = passwordVisible,
                    onToggle = { passwordVisible = !passwordVisible },
                    enabled = !locked
                )
            }
        )
    }
    fieldError?.let { MaigoFieldError(text = it, modifier = Modifier.testTag(AddServerTags.FIELD_ERROR)) }
}

@Composable
private fun NamingContent(state: AddServerUiState, nameState: TextFieldState, onAction: (AddServerAction) -> Unit) {
    val spacing = MaigoTheme.spacing
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { nameFocus.requestFocus() }
    val nameError = state.error?.takeIf { state.nameInError }?.let { stringResource(it.messageRes()) }
    val connected = state.connectedServer?.let { stringResource(R.string.add_server_connected_to, it) }
        ?: stringResource(R.string.add_server_connected)

    MaigoTopBar(
        onBack = { if (!state.isBusy) onAction(AddServerAction.Back) },
        modifier = Modifier.testTag(AddServerTags.BACK)
    )
    ScreenTitle(stringResource(R.string.add_server_naming_title))
    Spacer(Modifier.height(spacing.s8))
    MaigoInlineStatus(text = connected, modifier = Modifier.testTag(AddServerTags.CONNECTED))
    Spacer(Modifier.height(spacing.s18))
    state.alertError?.let {
        MaigoAlert(text = stringResource(it.messageRes()), modifier = Modifier.testTag(AddServerTags.ALERT))
        Spacer(Modifier.height(spacing.s16))
    }
    MaigoFieldGroup {
        MaigoFieldRow(
            label = stringResource(R.string.add_server_name),
            state = nameState,
            modifier = Modifier.focusRequester(nameFocus).testTag(AddServerTags.NAME),
            errorMessage = nameError,
            enabled = !state.isBusy,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = KeyboardActionHandler { if (state.canSubmit) onAction(AddServerAction.Save) }
        )
    }
    nameError?.let { MaigoFieldError(text = it, modifier = Modifier.testTag(AddServerTags.FIELD_ERROR)) }
}

@Composable
private fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaigoTheme.typography.headlineSmall,
        color = MaigoTheme.colors.text,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().semantics { heading() }
    )
}
