package com.yallapps.yalltv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import java.util.Locale

/** A selectable audio or subtitle track. */
data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean,
)

@androidx.annotation.OptIn(UnstableApi::class)
enum class AspectMode(val resizeMode: Int) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM(AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    ;

    fun next(): AspectMode = entries[(ordinal + 1) % entries.size]
}

object TrackSupport {

    fun options(tracks: Tracks, trackType: @C.TrackType Int): List<TrackOption> {
        val result = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != trackType) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                result += TrackOption(
                    groupIndex = groupIndex,
                    trackIndex = trackIndex,
                    label = label(group.getTrackFormat(trackIndex), result.size + 1),
                    selected = group.isTrackSelected(trackIndex),
                )
            }
        }
        return result
    }

    fun select(player: Player, tracks: Tracks, option: TrackOption, trackType: @C.TrackType Int) {
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun disable(player: Player, trackType: @C.TrackType Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, true)
            .build()
    }

    fun isDisabled(player: Player, trackType: @C.TrackType Int): Boolean =
        trackType in player.trackSelectionParameters.disabledTrackTypes

    @OptIn(UnstableApi::class)
    internal fun label(format: Format, fallbackIndex: Int): String {
        val language = format.language
            ?.takeUnless { it == C.LANGUAGE_UNDETERMINED || it.isBlank() }
            ?.let { code -> Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifBlank { code } }
            ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        val name = format.label?.takeIf { it.isNotBlank() }
        val channels = format.channelCount.takeIf { it != Format.NO_VALUE && it > 2 }?.let { if (it == 6) "5.1" else "${it}ch" }
        return listOfNotNull(name ?: language, channels).joinToString(" · ").ifBlank { "#$fallbackIndex" }
    }
}
