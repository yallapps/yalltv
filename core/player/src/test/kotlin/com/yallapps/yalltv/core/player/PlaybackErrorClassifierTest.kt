package com.yallapps.yalltv.core.player

import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class PlaybackErrorClassifierTest {

    private fun error(code: Int, cause: Throwable? = null) = PlaybackException("synthetic", cause, code)

    private fun http(status: Int) = error(
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        HttpDataSource.InvalidResponseCodeException(
            status, null, null, emptyMap(), DataSpec(Uri.parse("https://example.invalid/s.m3u8")), ByteArray(0),
        ),
    )

    @Test
    fun httpStatusesMapToProviderProblems() {
        assertEquals(PlaybackErrorKind.ACCESS_DENIED, PlaybackErrorClassifier.classify(http(403)))
        assertEquals(PlaybackErrorKind.ACCESS_DENIED, PlaybackErrorClassifier.classify(http(401)))
        assertEquals(PlaybackErrorKind.NOT_FOUND, PlaybackErrorClassifier.classify(http(404)))
        assertEquals(PlaybackErrorKind.SERVER, PlaybackErrorClassifier.classify(http(502)))
    }

    @Test
    fun networkErrorsAreRetryable() {
        val kind = PlaybackErrorClassifier.classify(error(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertEquals(PlaybackErrorKind.NETWORK, kind)
        assertTrue(kind.retryable)
    }

    @Test
    fun unsupportedFormatsAreNotRetried() {
        listOf(
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
        ).forEach { code ->
            val kind = PlaybackErrorClassifier.classify(error(code))
            assertEquals(PlaybackErrorKind.UNSUPPORTED_FORMAT, kind)
            assertFalse(kind.retryable)
        }
    }

    @Test
    fun behindLiveWindowIsRecoverable() {
        assertEquals(PlaybackErrorKind.BEHIND_LIVE_WINDOW, PlaybackErrorClassifier.classify(error(PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)))
    }

    @Test
    fun retryBackoffGrowsExponentially() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L), (1..3).map { RetryPolicy.delayMillis(it) })
    }

    @Test
    fun aspectModeCycles() {
        assertEquals(AspectMode.FILL, AspectMode.FIT.next())
        assertEquals(AspectMode.FIT, AspectMode.ZOOM.next())
    }
}
