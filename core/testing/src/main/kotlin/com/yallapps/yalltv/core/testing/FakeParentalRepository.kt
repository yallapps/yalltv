package com.yallapps.yalltv.core.testing

import com.yallapps.yalltv.domain.model.ParentalCategory
import com.yallapps.yalltv.domain.model.ParentalSettings
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.PinError
import com.yallapps.yalltv.domain.model.PinRules
import com.yallapps.yalltv.domain.repository.ParentalAccess
import com.yallapps.yalltv.domain.repository.ParentalRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** In-memory parental controls; [restricted] lists restricted category ids. */
class FakeParentalRepository(private var pin: String? = null) : ParentalRepository {
    val hideAdult = MutableStateFlow(false)
    val categories = MutableStateFlow<List<ParentalCategory>>(emptyList())
    val restricted = mutableSetOf<Long>()
    var kidActive = false
    private val pinSet = MutableStateFlow(pin != null)
    private val unlockedState = MutableStateFlow(pin == null)

    override val unlocked: StateFlow<Boolean> get() = unlockedState

    override fun observeSettings(): Flow<ParentalSettings> = combine(pinSet, hideAdult) { set, hide -> ParentalSettings(set, hide) }
    override fun observeCategories(): Flow<List<ParentalCategory>> = categories

    override suspend fun verify(pin: String): PinCheck {
        if (this.pin == null || pin == this.pin) {
            unlockedState.value = true
            return PinCheck.Accepted
        }
        return PinCheck.Rejected(attemptsLeft = PinRules.MAX_ATTEMPTS - 1)
    }

    override fun lockSession() {
        unlockedState.value = pin == null
    }

    override suspend fun setPin(newPin: String): PinError? {
        if (!PinRules.isValid(newPin)) return PinError.INVALID_FORMAT
        if (pin != null && !unlockedState.value) return PinError.LOCKED_OUT
        pin = newPin
        pinSet.value = true
        unlockedState.value = true
        return null
    }

    override suspend fun removePin(): PinError? {
        if (pin == null) return PinError.NOT_SET
        if (!unlockedState.value) return PinError.LOCKED_OUT
        pin = null
        pinSet.value = false
        unlockedState.value = true
        return null
    }

    override suspend fun setHideAdult(hide: Boolean): PinError? {
        if (pin != null && !unlockedState.value) return PinError.LOCKED_OUT
        hideAdult.value = hide
        return null
    }

    override suspend fun setCategoryLocked(categoryId: Long, locked: Boolean): PinError? {
        if (pin != null && !unlockedState.value) return PinError.LOCKED_OUT
        categories.update { list -> list.map { if (it.id == categoryId) it.copy(locked = locked) else it } }
        if (locked) restricted += categoryId else restricted -= categoryId
        return null
    }

    override suspend fun accessFor(categoryId: Long?): ParentalAccess = when {
        categoryId == null || categoryId !in restricted -> ParentalAccess.ALLOWED
        pin != null -> if (unlockedState.value) ParentalAccess.ALLOWED else ParentalAccess.PIN_REQUIRED
        kidActive -> ParentalAccess.BLOCKED
        else -> ParentalAccess.ALLOWED
    }
}
