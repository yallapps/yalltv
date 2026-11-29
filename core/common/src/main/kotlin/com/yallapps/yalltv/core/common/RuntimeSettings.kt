package com.yallapps.yalltv.core.common

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences read synchronously where a suspend call is not possible (player creation, capability checks). Kept in
 * step with the stored preferences by the data layer; defaults apply until they are read.
 */
@Singleton
class RuntimeSettings @Inject constructor() {
    /** Memory-saving mode: no channel previews, smaller playback buffers. */
    @Volatile
    var memorySaver: Boolean = false
}
