package com.yallapps.yalltv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.common.SupportLinks
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.QrCode
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data object SupportRoute

fun NavGraphBuilder.supportScreen(formFactor: FormFactor) {
    composable<SupportRoute> {
        val viewModel: SupportViewModel = hiltViewModel()
        SupportScreen(links = viewModel.links, isTv = formFactor == FormFactor.TV)
    }
}

@HiltViewModel
class SupportViewModel @Inject constructor(val links: SupportLinks) : ViewModel()

/** One donation page: its name and HTTPS address. */
internal data class DonationLink(val name: String, val url: String)

internal fun SupportLinks.toList(): List<DonationLink> = buildList {
    if (kofiUrl.isNotBlank()) add(DonationLink("Ko-fi", kofiUrl))
    if (paypalUrl.isNotBlank()) add(DonationLink("PayPal", paypalUrl))
}

/** Address without its scheme, easier to read and type from a TV screen. */
internal fun displayUrl(url: String): String = url.removePrefix("https://").removeSuffix("/")

/**
 * "Support YallTV": the app is free; voluntary donations unlock nothing. On TV each page is a QR
 * code to scan with a phone (many TVs have no browser); on mobile it opens in the browser. Links
 * open outside the app and nothing is sent by YallTV itself.
 */
@Composable
internal fun SupportScreen(links: SupportLinks, isTv: Boolean) {
    val pages = remember(links) { links.toList() }
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(
        Modifier
            .fillMaxSize()
            .then(padding)
            .verticalScroll(rememberScrollState())
            .testTag("support_screen"),
    ) {
        ScreenHeader(title = stringResource(R.string.support_title), subtitle = stringResource(R.string.support_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))
        Paragraph(stringResource(R.string.support_message))
        Spacer(Modifier.height(YallSpacing.lg))
        when {
            pages.isEmpty() -> Paragraph(stringResource(R.string.support_not_configured))
            isTv -> TvDonationPages(pages)
            else -> MobileDonationPages(pages)
        }
        Spacer(Modifier.height(YallSpacing.xl))
        Text(
            stringResource(R.string.feature_settings_about_message),
            style = YallTheme.typography.caption,
            color = YallTheme.colors.textTertiary,
            modifier = Modifier.widthIn(max = 880.dp),
        )
    }
}

@Composable
private fun TvDonationPages(pages: List<DonationLink>) {
    val uriHandler = LocalUriHandler.current
    val first = remember { FocusRequester() }
    Text(stringResource(R.string.support_scan), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
    Spacer(Modifier.height(YallSpacing.sm))
    Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.lg)) {
        pages.forEachIndexed { index, page ->
            // Focusable so the D-pad lands on the screen; selecting tries a browser if the TV has one.
            TvFocusCard(
                onClick = { runCatching { uriHandler.openUri(page.url) } },
                modifier = Modifier
                    .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                    .testTag("support_${page.name.lowercase()}"),
            ) {
                Column(
                    Modifier.background(YallTheme.colors.surfaceElevated).padding(YallSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(page.name, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
                    Spacer(Modifier.height(YallSpacing.sm))
                    QrCode(page.url, contentDescription = stringResource(R.string.support_qr, page.name), size = 180.dp)
                    Spacer(Modifier.height(YallSpacing.sm))
                    Text(displayUrl(page.url), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary, maxLines = 1)
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
private fun MobileDonationPages(pages: List<DonationLink>) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(YallSpacing.sm), modifier = Modifier.fillMaxWidth()) {
        pages.forEach { page ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(YallTheme.colors.surfaceElevated, YallShapes.large)
                    .padding(YallSpacing.md),
            ) {
                AdaptiveButton(
                    text = stringResource(R.string.support_donate_with, page.name),
                    onClick = { runCatching { uriHandler.openUri(page.url) } },
                    isTv = false,
                    modifier = Modifier.testTag("support_${page.name.lowercase()}"),
                )
                Spacer(Modifier.height(YallSpacing.xs))
                Text(displayUrl(page.url), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, modifier = Modifier.widthIn(max = 880.dp))
}
