package com.yallapps.yalltv.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.SourceEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SourceDaoTest {

    private lateinit var database: YallTvDatabase
    private lateinit var dao: SourceDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, YallTvDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.sourceDao()
    }

    @After
    fun tearDown() = database.close()

    private fun entity(name: String, createdAt: Long) = SourceEntity(
        name = name,
        type = "M3U_URL",
        location = "https://example.invalid/$name.m3u",
        credentialRef = null,
        createdAtEpochMillis = createdAt,
    )

    @Test
    fun insertedSourcesAreObservedInCreationOrder() = runTest {
        dao.insert(entity("second", createdAt = 20))
        dao.insert(entity("first", createdAt = 10))

        dao.observeAll().test {
            assertEquals(listOf("first", "second"), awaitItem().map { it.name })
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, dao.count())
    }

    @Test
    fun deleteByIdAndDeleteAll() = runTest {
        val id = dao.insert(entity("a", 1))
        dao.insert(entity("b", 2))

        dao.deleteById(id)
        assertEquals(1, dao.count())

        dao.deleteAll()
        assertEquals(0, dao.count())
    }
}
