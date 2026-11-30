package com.yallapps.yalltv.feature.sources

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportReport
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.model.SourceType
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AddSourceError.message(): String = stringResource(
    when (this) {
        AddSourceError.NAME_REQUIRED -> R.string.sources_error_name_required
        AddSourceError.INVALID_URL -> R.string.sources_error_invalid_url
        AddSourceError.UNSUPPORTED_URL -> R.string.sources_error_unsupported_url
        AddSourceError.INVALID_SERVER -> R.string.sources_error_invalid_server
        AddSourceError.CREDENTIALS_REQUIRED -> R.string.sources_error_credentials_required
        AddSourceError.AUTHENTICATION_FAILED -> R.string.sources_error_auth_failed
        AddSourceError.ACCOUNT_EXPIRED -> R.string.sources_error_account_expired
        AddSourceError.ACCOUNT_DISABLED -> R.string.sources_error_account_disabled
        AddSourceError.SERVER_UNREACHABLE -> R.string.sources_error_server_unreachable
        AddSourceError.INVALID_SERVER_RESPONSE -> R.string.sources_error_invalid_response
        AddSourceError.INVALID_MAC -> R.string.sources_error_invalid_mac
    },
)

@Composable
internal fun ImportError.message(): String = stringResource(
    when (this) {
        ImportError.NETWORK -> R.string.import_error_network
        ImportError.TIMEOUT -> R.string.import_error_timeout
        ImportError.ACCESS_DENIED -> R.string.import_error_access_denied
        ImportError.NOT_FOUND -> R.string.import_error_not_found
        ImportError.SERVER_ERROR -> R.string.import_error_server
        ImportError.NOT_A_PLAYLIST -> R.string.import_error_not_a_playlist
        ImportError.NOT_A_GUIDE -> R.string.import_error_not_a_guide
        ImportError.EMPTY_PLAYLIST -> R.string.import_error_empty
        ImportError.FILE_UNREADABLE -> R.string.import_error_file
        ImportError.TOO_LARGE -> R.string.import_error_too_large
        ImportError.AUTHENTICATION_FAILED -> R.string.sources_error_auth_failed
        ImportError.ACCOUNT_EXPIRED -> R.string.sources_error_account_expired
        ImportError.ACCOUNT_DISABLED -> R.string.sources_error_account_disabled
        ImportError.INVALID_RESPONSE -> R.string.sources_error_invalid_response
        ImportError.MISSING_CREDENTIALS -> R.string.import_error_missing_credentials
        ImportError.STORAGE -> R.string.import_error_storage
        ImportError.UNKNOWN -> R.string.import_error_unknown
    },
)

@Composable
internal fun SourceType.label(): String = stringResource(
    when (this) {
        SourceType.M3U_URL -> R.string.sources_type_m3u_url
        SourceType.M3U_FILE -> R.string.sources_type_m3u_file
        SourceType.XTREAM -> R.string.sources_type_xtream
        SourceType.STALKER -> R.string.sources_type_stalker
        SourceType.JELLYFIN -> R.string.sources_type_jellyfin
        SourceType.SMB -> R.string.sources_type_smb
    },
)

@Composable
internal fun SourceKind.label(): String = stringResource(
    when (this) {
        SourceKind.M3U_URL -> R.string.sources_type_m3u_url
        SourceKind.M3U_FILE -> R.string.sources_type_m3u_file
        SourceKind.XTREAM -> R.string.sources_type_xtream
        SourceKind.STALKER -> R.string.sources_type_stalker
        SourceKind.JELLYFIN -> R.string.sources_type_jellyfin
        SourceKind.SMB -> R.string.sources_type_smb
    },
)

/** "1 204 channels · 312 movies & episodes · 3 duplicates ignored · 2 invalid entries" */
@Composable
internal fun ImportReport.summary(): String = buildList {
    add(pluralStringResource(R.plurals.import_report_channels, liveChannels, liveChannels))
    if (vodEntries > 0) add(pluralStringResource(R.plurals.import_report_vod, vodEntries, vodEntries))
    if (categories > 0) add(pluralStringResource(R.plurals.import_report_categories, categories, categories))
    if (duplicates > 0) add(pluralStringResource(R.plurals.import_report_duplicates, duplicates, duplicates))
    if (invalidEntries > 0) add(pluralStringResource(R.plurals.import_report_invalid, invalidEntries, invalidEntries))
}.joinToString(" · ")

/** Guide status of a source: downloading, last update, error or absence of guide. */
@Composable
internal fun GuideStatusLine(source: Source, sync: EpgSyncState) {
    val colors = YallTheme.colors
    val (text, color) = when (sync) {
        EpgSyncState.Running -> stringResource(R.string.guide_status_running) to colors.textSecondary
        is EpgSyncState.Succeeded ->
            stringResource(R.string.guide_status_done, sync.programmes, sync.matchedChannels) to colors.success
        is EpgSyncState.Failed -> stringResource(R.string.guide_status_failed, sync.error.message()) to colors.error
        EpgSyncState.NoGuide -> stringResource(R.string.guide_status_none) to colors.textTertiary
        EpgSyncState.Idle -> {
            val error = source.epgError
            val syncedAt = source.epgSyncedAtEpochMillis
            when {
                error != null -> stringResource(R.string.guide_status_failed, error.message()) to colors.error
                syncedAt != null -> stringResource(
                    R.string.guide_status_synced,
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(syncedAt)),
                ) to colors.textSecondary
                else -> stringResource(R.string.guide_status_never) to colors.textTertiary
            }
        }
    }
    Text(text, style = YallTheme.typography.caption, color = color)
}
