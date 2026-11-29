package com.yallapps.yalltv.core.data

import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.RuntimeSettings
import com.yallapps.yalltv.core.network.DnsMode
import com.yallapps.yalltv.core.network.SwitchableDns
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the app's [SwitchableDns] and [RuntimeSettings] in step with the stored preferences. */
@Singleton
class DnsPreferenceApplier @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val preferences: UserPreferencesRepository,
    private val dns: SwitchableDns,
    private val runtime: RuntimeSettings,
) {
    fun start() {
        scope.launch {
            preferences.preferences.map { it.dns }.distinctUntilChanged().collect { provider ->
                dns.mode = DnsMode.entries.firstOrNull { it.name == provider.name } ?: DnsMode.SYSTEM
            }
        }
        scope.launch {
            preferences.preferences.map { it.memorySaver }.distinctUntilChanged().collect { runtime.memorySaver = it }
        }
    }
}
