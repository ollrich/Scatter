package app.scatterto.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.scatterto.R
import app.scatterto.data.model.AccountInfo
import app.scatterto.data.model.PostLanguages
import app.scatterto.ui.AppViewModelProvider
import app.scatterto.ui.components.BackButton
import app.scatterto.ui.components.LinkText
import app.scatterto.ui.components.NetworkHeader
import app.scatterto.ui.components.PrimaryButton
import app.scatterto.ui.components.RoundIconButton
import app.scatterto.ui.components.ScatterCard
import app.scatterto.ui.theme.BlueskyBlue
import app.scatterto.ui.theme.MastodonViolet
import java.text.NumberFormat

/** Account-Verbindungen (§4.2). Trennen mit Rückfrage, da destruktiv (Token geht verloren). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state = viewModel.uiState
    var confirmDisconnect by remember { mutableStateOf<String?>(null) }

    // Live-Detailinfos laden, sobald sich der Verbindungsstatus (Konten) ändert.
    LaunchedEffect(state.mastodonConnected, state.blueskyConnected) {
        viewModel.loadAccountInfo()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.menu_accounts)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MastodonCard(state, viewModel) { confirmDisconnect = "mastodon" }
            BlueskyCard(state, viewModel) { confirmDisconnect = "bluesky" }
        }
    }

    confirmDisconnect?.let { which ->
        AlertDialog(
            onDismissRequest = { confirmDisconnect = null },
            title = { Text(stringResource(R.string.disconnect_confirm_title)) },
            text = { Text(stringResource(R.string.disconnect_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    if (which == "mastodon") viewModel.disconnectMastodon() else viewModel.disconnectBluesky()
                    confirmDisconnect = null
                }) { Text(stringResource(R.string.disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisconnect = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun MastodonCard(state: SettingsUiState, viewModel: SettingsViewModel, onDisconnect: () -> Unit) {
    SectionCard {
        NetworkHeader("Mastodon", MastodonViolet, state.mastodonAvatarUrl, state.mastodonHandle?.takeIf { state.mastodonConnected })
        if (state.mastodonConnected) {
            AccountDetails(stringResource(R.string.server_instance), state.mastodonInfo, state.accountInfoLoading)
            LanguageDropdown(state.mastodonLanguage, viewModel::onMastodonLanguageChange)
            OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.disconnect)) }
        } else {
            OutlinedTextField(
                value = state.mastodonInstance,
                onValueChange = viewModel::onMastodonInstanceChange,
                label = { Text(stringResource(R.string.masto_instance_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.mastodonToken,
                onValueChange = viewModel::onMastodonTokenChange,
                label = { Text(stringResource(R.string.masto_token_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton(
                onClick = viewModel::connectMastodon,
                enabled = !state.mastodonConnecting,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (state.mastodonConnecting) R.string.connecting else R.string.connect)) }
            state.mastodonError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun BlueskyCard(state: SettingsUiState, viewModel: SettingsViewModel, onDisconnect: () -> Unit) {
    SectionCard {
        NetworkHeader("Bluesky", BlueskyBlue, state.blueskyAvatarUrl, state.blueskyHandle?.takeIf { state.blueskyConnected })
        if (state.blueskyConnected) {
            AccountDetails(stringResource(R.string.server_pds), state.blueskyInfo, state.accountInfoLoading)
            LanguageDropdown(state.blueskyLanguage, viewModel::onBlueskyLanguageChange)
            OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.disconnect)) }
        } else {
            OutlinedTextField(
                value = state.blueskyIdentifier,
                onValueChange = viewModel::onBlueskyIdentifierChange,
                label = { Text(stringResource(R.string.bsky_handle_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.blueskyAppPassword,
                onValueChange = viewModel::onBlueskyPasswordChange,
                label = { Text(stringResource(R.string.bsky_apppw_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.blueskyPds,
                onValueChange = viewModel::onBlueskyPdsChange,
                label = { Text(stringResource(R.string.bsky_pds_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton(
                onClick = viewModel::connectBluesky,
                enabled = !state.blueskyConnecting,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (state.blueskyConnecting) R.string.connecting else R.string.connect)) }
            state.blueskyError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Detailzeilen eines verbundenen Kontos: Server, Follower, Mitglied seit, letztes Posting, Profil. */
@Composable
private fun AccountDetails(serverLabel: String, info: AccountInfo?, loading: Boolean) {
    val uriHandler = LocalUriHandler.current
    // Beobachtbar statt Locale.getDefault(): so formatiert ein Sprachwechsel sofort um.
    val locale = LocalConfiguration.current.locales[0]
    when {
        info != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DetailRow(serverLabel, info.server)
            info.followersCount?.let {
                DetailRow(stringResource(R.string.followers), NumberFormat.getInstance(locale).format(it))
            }
            info.memberSince?.let { DetailRow(stringResource(R.string.member_since), it) }
            info.lastPost?.let { DetailRow(stringResource(R.string.last_post), it) }
            LinkText(stringResource(R.string.open_profile), onClick = { uriHandler.openUri(info.profileUrl) })
        }
        loading -> Text(stringResource(R.string.details_loading), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** Post-Sprache eines verbundenen Kontos (BCP-47) — Dropdown + „?"-Info unter den Kontodetails (§4.2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageDropdown(selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f),
        ) {
            OutlinedTextField(
                value = PostLanguages.displayName(selected, locale),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.post_language_label)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                PostLanguages.TAGS.forEach { tag ->
                    DropdownMenuItem(
                        text = { Text(PostLanguages.displayName(tag, locale)) },
                        onClick = { onSelect(tag); expanded = false },
                    )
                }
            }
        }
        RoundIconButton(
            icon = Icons.Filled.QuestionMark,
            contentDescription = stringResource(R.string.post_language_info_title),
            onClick = { showInfo = true },
        )
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(stringResource(R.string.post_language_info_title)) },
            text = { Text(stringResource(R.string.post_language_info_text)) },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text(stringResource(android.R.string.ok)) }
            },
        )
    }
}

@Composable
internal fun SectionCard(content: @Composable () -> Unit) {
    ScatterCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}
