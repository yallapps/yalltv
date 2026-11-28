package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.datastore.UserPreferencesDataSource
import com.yallapps.yalltv.domain.model.UserPreferences
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataSource: UserPreferencesDataSource,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataSource.preferences
        .map { UserPreferences(reduceMotion = it.reduceMotion) }
        .distinctUntilChanged()

    override suspend fun setReduceMotion(enabled: Boolean) = dataSource.setReduceMotion(enabled)

    override suspend fun clear() = dataSource.clear()
}
