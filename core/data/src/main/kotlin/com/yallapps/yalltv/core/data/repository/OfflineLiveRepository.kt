package com.yallapps.yalltv.core.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.entity.CategoryRow
import com.yallapps.yalltv.core.database.entity.ChannelRow
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.SearchResults
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.repository.LiveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class OfflineLiveRepository @Inject constructor(
    private val liveDao: LiveDao,
    private val clock: Clock,
) : LiveRepository {

    override fun observeCategories(): Flow<List<LiveCategory>> =
        liveDao.observeCategories().map { rows -> rows.map { it.toDomain() } }

    override fun pagedChannels(filter: ChannelFilter): Flow<PagingData<LiveChannel>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE, enablePlaceholders = false)) {
            when (filter) {
                ChannelFilter.All -> liveDao.pagingChannels(categoryId = null)
                is ChannelFilter.Category -> liveDao.pagingChannels(filter.categoryId)
                ChannelFilter.Favorites -> liveDao.pagingFavorites()
                ChannelFilter.Recent -> liveDao.pagingRecent(RECENT_LIMIT)
            }
        }.flow.map { data -> data.map { it.toDomain() } }

    override suspend fun channelIds(filter: ChannelFilter): List<Long> = when (filter) {
        ChannelFilter.All -> liveDao.channelIds(null)
        is ChannelFilter.Category -> liveDao.channelIds(filter.categoryId)
        ChannelFilter.Favorites -> liveDao.favoriteIds()
        ChannelFilter.Recent -> liveDao.recentIds(RECENT_LIMIT)
    }

    override suspend fun channel(channelId: Long): LiveChannel? = liveDao.channelRow(channelId)?.toDomain()

    override fun observeChannel(channelId: Long): Flow<LiveChannel?> = liveDao.observeChannel(channelId).map { it?.toDomain() }

    override fun observeRecent(limit: Int): Flow<List<LiveChannel>> = liveDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    override fun search(query: String, limit: Int): Flow<SearchResults> {
        val normalized = SearchText.normalize(query)
        if (normalized.length < MIN_QUERY_LENGTH) return flowOf(SearchResults(query, emptyList(), emptyList()))
        val escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return combine(
            liveDao.searchChannels("%$escaped%", "$escaped%", limit),
            liveDao.observeCategories(),
        ) { channels, categories ->
            SearchResults(
                query = query,
                channels = channels.map { it.toDomain() },
                categories = categories.filter { SearchText.normalize(it.name).contains(normalized) }.map { it.toDomain() },
            )
        }
    }

    override suspend fun setFavorite(channelId: Long, favorite: Boolean) {
        val channel = liveDao.channelEntity(channelId) ?: return
        if (favorite) {
            liveDao.addFavorite(channel.sourceId, channel.stableKey, clock.nowEpochMillis())
        } else {
            liveDao.removeFavorite(channel.sourceId, channel.stableKey)
        }
    }

    override suspend fun markWatched(channelId: Long) {
        val channel = liveDao.channelEntity(channelId) ?: return
        liveDao.upsertRecent(channel.sourceId, channel.stableKey, clock.nowEpochMillis())
        liveDao.trimRecent(keep = RECENT_KEEP)
    }

    private companion object {
        const val PAGE_SIZE = 60
        const val RECENT_LIMIT = 50
        const val RECENT_KEEP = 100
        const val MIN_QUERY_LENGTH = 2
    }
}

internal fun ChannelRow.toDomain() = LiveChannel(
    id = id,
    sourceId = sourceId,
    categoryId = categoryId,
    name = name,
    logoUrl = logoUrl,
    number = number,
    tvgId = tvgId,
    isFavorite = isFavorite,
    catchupDays = catchupDays,
)

internal fun CategoryRow.toDomain() = LiveCategory(id = id, sourceId = sourceId, name = name, channelCount = channelCount, locked = isLocked)
