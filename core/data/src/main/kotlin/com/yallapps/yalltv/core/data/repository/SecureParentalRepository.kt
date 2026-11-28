package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.database.dao.ParentalCategoryRow
import com.yallapps.yalltv.core.database.dao.ParentalDao
import com.yallapps.yalltv.core.security.SecureStore
import com.yallapps.yalltv.domain.model.ContentType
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The PIN is stored as salt + PBKDF2 hash inside the Keystore-encrypted [SecureStore]; the clear PIN
 * is never stored or logged. Wrong PINs are throttled ([PinRules.MAX_ATTEMPTS], then a lockout).
 */
@Singleton
class SecureParentalRepository @Inject constructor(
    private val parentalDao: ParentalDao,
    private val secureStore: SecureStore,
    private val clock: Clock,
) : ParentalRepository {

    private val pinSet = MutableStateFlow<Boolean?>(null)
    private val unlockedUntil = MutableStateFlow(0L)
    private val unlockedState = MutableStateFlow(false)
    private val mutex = Mutex()
    private var failures = 0
    private var lockedOutUntil = 0L

    override val unlocked: StateFlow<Boolean> get() = unlockedState

    override fun observeSettings(): Flow<ParentalSettings> = combine(pinSetFlow(), parentalDao.observeHideAdult()) { set, hide ->
        ParentalSettings(pinSet = set, hideAdult = hide)
    }

    override fun observeCategories(): Flow<List<ParentalCategory>> =
        parentalDao.observeCategories().map { rows -> rows.mapNotNull(ParentalCategoryRow::toDomain) }

    override suspend fun verify(pin: String): PinCheck = mutex.withLock {
        val now = clock.nowEpochMillis()
        if (now < lockedOutUntil) return PinCheck.LockedOut(lockedOutUntil)
        val stored = secureStore.get(KEY_PIN) ?: return PinCheck.Accepted.also { unlockFor(now) }
        if (PinRules.isValid(pin) && matches(pin, stored)) {
            failures = 0
            unlockFor(now)
            return PinCheck.Accepted
        }
        failures++
        if (failures >= PinRules.MAX_ATTEMPTS) {
            failures = 0
            lockedOutUntil = now + PinRules.LOCKOUT_MILLIS
            return PinCheck.LockedOut(lockedOutUntil)
        }
        PinCheck.Rejected(PinRules.MAX_ATTEMPTS - failures)
    }

    override fun lockSession() {
        unlockedUntil.value = 0
        refreshUnlocked()
    }

    override suspend fun setPin(newPin: String): PinError? {
        if (!PinRules.isValid(newPin)) return PinError.INVALID_FORMAT
        if (hasPin() && !isUnlocked()) return PinError.LOCKED_OUT
        secureStore.put(KEY_PIN, hash(newPin, newSalt()))
        pinSet.value = true
        unlockFor(clock.nowEpochMillis())
        return null
    }

    override suspend fun removePin(): PinError? {
        if (!hasPin()) return PinError.NOT_SET
        if (!isUnlocked()) return PinError.LOCKED_OUT
        secureStore.remove(KEY_PIN)
        pinSet.value = false
        refreshUnlocked()
        return null
    }

    override suspend fun setHideAdult(hide: Boolean): PinError? {
        if (hasPin() && !isUnlocked()) return PinError.LOCKED_OUT
        parentalDao.setHideAdult(hide)
        return null
    }

    override suspend fun setCategoryLocked(categoryId: Long, locked: Boolean): PinError? {
        if (hasPin() && !isUnlocked()) return PinError.LOCKED_OUT
        if (locked) parentalDao.lock(categoryId) else parentalDao.unlock(categoryId)
        return null
    }

    override suspend fun accessFor(categoryId: Long?): ParentalAccess {
        if (categoryId == null || !parentalDao.isRestricted(categoryId)) return ParentalAccess.ALLOWED
        return when {
            hasPin() -> if (isUnlocked()) ParentalAccess.ALLOWED else ParentalAccess.PIN_REQUIRED
            parentalDao.isKidActive() -> ParentalAccess.BLOCKED
            else -> ParentalAccess.ALLOWED // nothing protects restricted content without a PIN
        }
    }

    private fun pinSetFlow(): Flow<Boolean> = pinSet.map { it ?: hasPin() }

    private suspend fun hasPin(): Boolean = pinSet.value ?: (secureStore.get(KEY_PIN) != null).also { pinSet.value = it }

    private suspend fun isUnlocked(): Boolean {
        refreshUnlocked(hasPin())
        return unlockedState.value
    }

    private fun unlockFor(now: Long) {
        unlockedUntil.value = now + PinRules.UNLOCK_MILLIS
        refreshUnlocked()
    }

    private fun refreshUnlocked(pinExists: Boolean? = pinSet.value) {
        unlockedState.update { pinExists == false || clock.nowEpochMillis() < unlockedUntil.value }
    }

    private companion object {
        const val KEY_PIN = "parental.pin"
        const val ITERATIONS = 10_000
        const val KEY_BITS = 256

        // PBKDF2WithHmacSHA1 is available on every supported API level (SHA256 needs API 26).
        fun hash(pin: String, salt: ByteArray): String {
            val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
            val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
            spec.clearPassword()
            return salt.toHex() + ":" + derived.toHex()
        }

        fun matches(pin: String, stored: String): Boolean {
            val salt = runCatching { stored.substringBefore(':').hexToBytes() }.getOrNull() ?: return false
            return MessageDigest.isEqual(hash(pin, salt).toByteArray(), stored.toByteArray())
        }

        fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    }
}

private fun ParentalCategoryRow.toDomain(): ParentalCategory? {
    val type = when (contentType) {
        "LIVE" -> ContentType.LIVE
        "MOVIE" -> ContentType.MOVIE
        "SERIES" -> ContentType.EPISODE
        else -> return null
    }
    return ParentalCategory(id, sourceName, type, name, looksAdult = isAdult, locked = isLocked)
}

private fun ByteArray.toHex(): String = joinToString("") { ((it.toInt() and 0xff) + 0x100).toString(16).substring(1) }

private fun String.hexToBytes(): ByteArray {
    require(length % 2 == 0)
    return ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
