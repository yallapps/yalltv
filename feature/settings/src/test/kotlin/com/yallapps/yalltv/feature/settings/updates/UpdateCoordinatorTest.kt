package com.yallapps.yalltv.feature.settings.updates

import com.yallapps.yalltv.domain.model.AppUpdate
import com.yallapps.yalltv.domain.model.UpdateCheckResult
import com.yallapps.yalltv.domain.model.UpdateDownloadResult
import com.yallapps.yalltv.domain.repository.UpdateInstaller
import com.yallapps.yalltv.domain.repository.UpdateRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateCoordinatorTest {

    private class FakeRepository(private val result: UpdateCheckResult) : UpdateRepository {
        var dismissed = 0
        override val autoCheck = MutableStateFlow(true)
        override suspend fun setAutoCheck(enabled: Boolean) {
            autoCheck.value = enabled
        }
        override suspend fun isAutoCheckDue() = true
        override suspend fun check() = result
        override suspend fun download(update: AppUpdate, onProgress: (Float) -> Unit) = UpdateDownloadResult.Failed
        override suspend fun dismissedVersionCode() = dismissed
        override suspend fun dismiss(versionCode: Int) {
            dismissed = versionCode
        }
    }

    private object NoInstaller : UpdateInstaller {
        override fun canInstall() = false
        override fun openInstallPermissionSettings() = false
        override fun install(path: String) = false
    }

    private fun update(required: Boolean) = AppUpdate(
        versionName = "0.7.0",
        versionCode = 70099,
        notes = "",
        apkUrl = "https://github.com/yallapps/yalltv/releases/download/v0.7.0/yalltv-0.7.0.apk",
        sha256 = "0".repeat(64),
        minSupportedVersionCode = if (required) 70099 else 0,
        required = required,
    )

    private fun TestScope.coordinator(repository: UpdateRepository) = UpdateCoordinator(repository, NoInstaller, this)

    @Test
    fun `an optional update postponed with Later is not offered again`() = runTest {
        val repository = FakeRepository(UpdateCheckResult.Available(update(required = false))).apply { dismissed = 70099 }
        val coordinator = coordinator(repository)
        coordinator.checkOnStartup()
        advanceUntilIdle()
        assertNull(coordinator.prompt.value)
    }

    @Test
    fun `a required update is offered even after Later`() = runTest {
        val repository = FakeRepository(UpdateCheckResult.Available(update(required = true))).apply { dismissed = 70099 }
        val coordinator = coordinator(repository)
        coordinator.checkOnStartup()
        advanceUntilIdle()
        assertEquals(70099, coordinator.prompt.value?.versionCode)
    }

    @Test
    fun `Later postpones an optional update but cannot dismiss a required one`() = runTest {
        val optional = FakeRepository(UpdateCheckResult.Available(update(required = false)))
        coordinator(optional).run {
            checkOnStartup()
            advanceUntilIdle()
            dismissPrompt()
            advanceUntilIdle()
            assertNull(prompt.value)
        }
        assertEquals(70099, optional.dismissed)

        val required = FakeRepository(UpdateCheckResult.Available(update(required = true)))
        coordinator(required).run {
            checkOnStartup()
            advanceUntilIdle()
            dismissPrompt()
            advanceUntilIdle()
            assertEquals(70099, prompt.value?.versionCode)
        }
        assertEquals(0, required.dismissed)
    }
}
