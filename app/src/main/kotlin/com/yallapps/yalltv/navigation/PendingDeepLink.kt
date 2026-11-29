package com.yallapps.yalltv.navigation

import android.content.Intent
import com.yallapps.yalltv.core.tvhome.DeepLink
import com.yallapps.yalltv.domain.model.ContentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A yalltv://play/... link received by the activity (TV home screen), waiting for the navigation graph. */
object PendingDeepLink {
    private val pending = MutableStateFlow<Pair<ContentType, Long>?>(null)
    val value: StateFlow<Pair<ContentType, Long>?> = pending

    fun offer(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        DeepLink.parsePlay(intent.data)?.let { pending.value = it }
    }

    fun consume() {
        pending.value = null
    }
}
