package com.yallapps.yalltv.core.datastore

import com.yallapps.yalltv.core.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesDataSourceTest {

    @Test
    fun `defaults, update and clear`() = runTest {
        val dataSource = UserPreferencesDataSource(InMemoryPreferencesDataStore())

        assertFalse(dataSource.preferences.first().reduceMotion)

        dataSource.setReduceMotion(true)
        assertTrue(dataSource.preferences.first().reduceMotion)

        dataSource.clear()
        assertFalse(dataSource.preferences.first().reduceMotion)
    }
}
