package com.yallapps.yalltv.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The phone remote sent a search: the navigation graph opens Search, which reads the text from the remote. */
object PendingRemoteSearch {
    private val requests = MutableStateFlow(0)
    val value: StateFlow<Int> = requests

    fun request() {
        requests.value++
    }
}
