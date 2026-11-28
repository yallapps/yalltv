package com.yallapps.yalltv.domain.usecase

import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Privacy control: removes every source, stored credential and preference from this device.
 * Credentials are wiped first so a failure later never leaves secrets behind.
 */
class ClearLocalDataUseCase @Inject constructor(
    private val credentialRepository: CredentialRepository,
    private val sourceRepository: SourceRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke() {
        credentialRepository.clear()
        sourceRepository.deleteAll()
        userPreferencesRepository.clear()
    }
}
