package com.yallapps.yalltv.feature.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.AdaptiveToggleRow
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ParentalPinDialog
import com.yallapps.yalltv.core.designsystem.component.ProfileAvatar
import com.yallapps.yalltv.core.designsystem.component.ProfileColors
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.mobile.YallConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.mobile.YallTextField
import com.yallapps.yalltv.core.designsystem.component.profileDisplayName
import com.yallapps.yalltv.core.designsystem.component.tv.TvConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileError
import kotlinx.serialization.Serializable

/** "Who's watching?" — shown at start when several profiles exist, and from Home/Settings. */
@Serializable
data object ProfilePickerRoute

@Serializable
data object ManageProfilesRoute

@Serializable
data object ParentalRoute

@Serializable
data object PersonalizationRoute

/** [profileId] null = new profile. */
@Serializable
data class EditProfileRoute(val profileId: Long? = null)

fun NavGraphBuilder.profileScreens(
    formFactor: FormFactor,
    onProfileChosen: () -> Unit,
    onManage: () -> Unit,
    onEdit: (profileId: Long?) -> Unit,
    onEditDone: () -> Unit,
) {
    val isTv = formFactor == FormFactor.TV
    composable<ProfilePickerRoute> {
        val viewModel: ProfilesViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(state.selected) { if (state.selected != null) onProfileChosen() }
        ProfilePickerScreen(state, isTv, onSelect = viewModel::select, onManage = onManage)
        PendingPin(state, isTv, viewModel)
    }
    composable<ManageProfilesRoute> {
        val viewModel: ProfilesViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        ManageProfilesScreen(state, isTv, onEdit = onEdit, onUnlock = viewModel::unlockManagement)
        PendingPin(state, isTv, viewModel)
    }
    composable<PersonalizationRoute> {
        val viewModel: PersonalizationViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        PersonalizationScreen(state, isTv, viewModel)
    }
    composable<ParentalRoute> {
        val viewModel: ParentalViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        ParentalScreen(state, isTv, viewModel)
    }
    composable<EditProfileRoute> {
        val viewModel: EditProfileViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(state.done) { if (state.done) onEditDone() }
        EditProfileScreen(state, isTv, viewModel)
    }
}

private fun Modifier.screenPadding(isTv: Boolean): Modifier = if (isTv) tvSafePadding() else padding(YallSpacing.md)

@Composable
internal fun ProfilePickerScreen(state: ProfilesUiState, isTv: Boolean, onSelect: (Long) -> Unit, onManage: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).screenPadding(isTv),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(if (isTv) YallSpacing.xxl else YallSpacing.lg))
        Text(stringResource(R.string.profiles_who), style = YallTheme.typography.display, color = YallTheme.colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(YallSpacing.xl))
        if (state.loading) {
            LoadingIndicator()
            return@Column
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.lg, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(YallSpacing.lg)) {
            state.profiles.forEachIndexed { index, profile ->
                val active = profile.id == state.activeId
                ProfileTile(
                    profile = profile,
                    active = active,
                    isTv = isTv,
                    onClick = { onSelect(profile.id) },
                    modifier = Modifier
                        .testTag("profile_${profile.id}")
                        .then(if (active || (index == 0 && state.profiles.none { it.id == state.activeId })) Modifier.focusRequester(focus) else Modifier),
                )
            }
        }
        Spacer(Modifier.height(YallSpacing.xl))
        AdaptiveButton(stringResource(R.string.profiles_manage), onManage, isTv, style = ActionStyle.Secondary, icon = YallIcons.Settings)
    }
    LaunchedEffect(state.loading) { if (!state.loading) runCatching { focus.requestFocus() } }
}

@Composable
private fun ProfileTile(profile: Profile, active: Boolean, isTv: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(YallSpacing.md).width(if (isTv) 140.dp else 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(
                profile.name,
                profile.colorIndex,
                size = if (isTv) 96.dp else 72.dp,
                modifier = if (active) Modifier.border(3.dp, YallTheme.colors.accent, CircleShape) else Modifier,
            )
            Spacer(Modifier.height(YallSpacing.sm))
            Text(profileDisplayName(profile.name), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (profile.isKid) Text(stringResource(R.string.profiles_kid_badge), style = YallTheme.typography.caption, color = YallTheme.colors.accent)
        }
    }
    if (isTv) {
        TvFocusCard(onClick = onClick, shape = YallShapes.large, modifier = modifier) { content() }
    } else {
        Box(modifier.clickable(onClick = onClick)) { content() }
    }
}

@Composable
internal fun ManageProfilesScreen(state: ProfilesUiState, isTv: Boolean, onEdit: (Long?) -> Unit, onUnlock: () -> Unit) {
    val focus = remember { FocusRequester() }
    if (state.manageLocked) {
        Box(Modifier.fillMaxSize().screenPadding(isTv), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.profiles_locked), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(YallSpacing.md))
                AdaptiveButton(stringResource(R.string.profiles_unlock), onUnlock, isTv, Modifier.focusRequester(focus), icon = YallIcons.Shield)
            }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).screenPadding(isTv)) {
        ScreenHeader(stringResource(R.string.profiles_manage_title), subtitle = stringResource(R.string.profiles_manage_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            state.profiles.forEachIndexed { index, profile ->
                val row: @Composable () -> Unit = {
                    Row(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatar(profile.name, profile.colorIndex, size = 44.dp)
                        Spacer(Modifier.width(YallSpacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(profileDisplayName(profile.name), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
                            if (profile.isKid) Text(stringResource(R.string.profiles_kid_badge), style = YallTheme.typography.caption, color = YallTheme.colors.accent)
                        }
                        Text(stringResource(R.string.profiles_edit), style = YallTheme.typography.label, color = YallTheme.colors.textSecondary)
                    }
                }
                val modifier = Modifier.fillMaxWidth().testTag("edit_profile_${profile.id}").then(if (index == 0) Modifier.focusRequester(focus) else Modifier)
                if (isTv) {
                    TvFocusCard(onClick = { onEdit(profile.id) }, shape = YallShapes.medium, modifier = modifier) { row() }
                } else {
                    Box(modifier.clickable { onEdit(profile.id) }) { row() }
                }
            }
            Spacer(Modifier.height(YallSpacing.sm))
            if (state.canAdd) {
                AdaptiveButton(stringResource(R.string.profiles_add), { onEdit(null) }, isTv, Modifier.testTag("add_profile"), icon = YallIcons.Add)
            } else {
                Text(stringResource(R.string.profiles_limit, Profile.MAX_PROFILES), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
            }
        }
    }
    LaunchedEffect(state.loading) { if (!state.loading) runCatching { focus.requestFocus() } }
}

@Composable
internal fun EditProfileScreen(state: EditProfileUiState, isTv: Boolean, viewModel: EditProfileViewModel) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).screenPadding(isTv)) {
        ScreenHeader(stringResource(if (state.isNew) R.string.profiles_add_title else R.string.profiles_edit_title))
        Spacer(Modifier.height(YallSpacing.lg))
        Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(state.name, state.colorIndex, size = 72.dp)
                Spacer(Modifier.width(YallSpacing.md))
                YallTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = stringResource(R.string.profiles_name),
                    isError = state.error == ProfileError.NAME_REQUIRED || state.error == ProfileError.NAME_TOO_LONG,
                    supportingText = state.error?.let { errorText(it) },
                    modifier = Modifier.weight(1f).testTag("profile_name"),
                )
            }
            SectionLabel(stringResource(R.string.profiles_color))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                ProfileColors.indices.forEach { index ->
                    val selected = index == state.colorIndex
                    val swatch: @Composable () -> Unit = {
                        Box(
                            Modifier
                                .padding(YallSpacing.xxs)
                                .size(36.dp)
                                .then(if (selected) Modifier.border(3.dp, YallTheme.colors.textPrimary, CircleShape) else Modifier)
                                .padding(4.dp),
                        ) { ProfileAvatar(" ", index, size = 28.dp) }
                    }
                    if (isTv) {
                        TvFocusCard(onClick = { viewModel.onColorChange(index) }, shape = CircleShape) { swatch() }
                    } else {
                        Box(Modifier.clickable { viewModel.onColorChange(index) }) { swatch() }
                    }
                }
            }
            AdaptiveToggleRow(
                title = stringResource(R.string.profiles_kid),
                subtitle = stringResource(R.string.profiles_kid_help),
                checked = state.isKid,
                onCheckedChange = viewModel::onKidChange,
                isTv = isTv,
                modifier = Modifier.testTag("profile_kid"),
            )
            Spacer(Modifier.height(YallSpacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.profiles_save), viewModel::save, isTv, Modifier.testTag("profile_save"), enabled = !state.saving)
                if (state.canDelete) {
                    AdaptiveButton(stringResource(R.string.profiles_delete), { confirmDelete = true }, isTv, style = ActionStyle.Destructive, icon = YallIcons.Delete)
                }
            }
        }
    }
    if (confirmDelete) {
        val title = stringResource(R.string.profiles_delete_title, profileDisplayName(state.name))
        val message = stringResource(R.string.profiles_delete_message)
        val confirm = stringResource(R.string.profiles_delete)
        val cancel = stringResource(R.string.profiles_cancel)
        val onConfirm = {
            confirmDelete = false
            viewModel.delete()
        }
        if (isTv) {
            TvConfirmDialog(title, message, confirm, cancel, onConfirm, { confirmDelete = false }, destructive = true)
        } else {
            YallConfirmDialog(title, message, confirm, cancel, onConfirm, { confirmDelete = false }, destructive = true)
        }
    }
}

/** Parental PIN asked when leaving a kids profile or managing profiles from it. */
@Composable
private fun PendingPin(state: ProfilesUiState, isTv: Boolean, viewModel: ProfilesViewModel) {
    val pending = state.pinFor ?: return
    ParentalPinDialog(isTv, viewModel::submitPin, viewModel::cancelPin, pending.attemptsLeft, pending.lockedOut)
}

@Composable
private fun errorText(error: ProfileError): String = stringResource(
    when (error) {
        ProfileError.NAME_REQUIRED -> R.string.profiles_error_name_required
        ProfileError.NAME_TOO_LONG -> R.string.profiles_error_name_too_long
        ProfileError.TOO_MANY_PROFILES -> R.string.profiles_error_too_many
        ProfileError.LAST_PROFILE -> R.string.profiles_error_last
        ProfileError.NOT_FOUND -> R.string.profiles_error_not_found
    },
)
