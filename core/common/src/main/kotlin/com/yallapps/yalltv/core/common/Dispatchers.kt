package com.yallapps.yalltv.core.common

import javax.inject.Qualifier

/**
 * Injected coroutine dispatchers. Never hard-code `Dispatchers.IO` in production code:
 * tests swap these for a test dispatcher.
 */
enum class YallDispatcher { Default, IO }

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val dispatcher: YallDispatcher)

/** Application-wide scope that outlives screens (e.g. for work that must finish after navigation). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
