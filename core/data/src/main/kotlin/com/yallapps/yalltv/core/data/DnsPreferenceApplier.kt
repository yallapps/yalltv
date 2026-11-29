package com.yallapps.yalltv.core.data

import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.network.DnsMode
import com.yallapps.yalltv.core.network.SwitchableDns
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the app's [SwitchableDns] on the resolver chosen in Settings. */
@Singleton
class DnsPreferenceApplier @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val preferences: UserPreferencesRepository,
    private val dns: SwitchableDns,
) {
    fun start() {
        scope.launch {
            preferences.preferences.map { it.dns }.distinctUntilChanged().collect { provider ->
                dns.mode = DnsMode.entries.firstOrNull { it.name == provider.name } ?: DnsMode.SYSTEM
            }
        }
    }
}
