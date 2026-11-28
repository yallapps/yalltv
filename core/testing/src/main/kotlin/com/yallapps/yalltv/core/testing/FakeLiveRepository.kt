package com.yallapps.yalltv.core.testing

import androidx.paging.PagingData
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.SearchResults
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.repository.LiveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory live catalogue for ViewModel tests. */
class FakeLiveRepository(
    channels: List<LiveChannel> = emptyList(),
    categories: List<LiveCategory> = emptyList(),
) : LiveRepository {
    val channels = MutableStateFlow(channels)
    val categories = MutableStateFlow(categories)
    val recentIds = MutableStateFlow<List<Long>>(emptyList())

    override fun observeCategories(): Flow<List<LiveCategory>> = categories
    override fun pagedChannels(filter: ChannelFilter): Flow<PagingData<LiveChannel>> = flowOf(PagingData.from(filtered(filter)))
    override suspend fun channelIds(filter: ChannelFilter): List<Long> = filtered(filter).map { it.id }
    override suspend fun channel(channelId: Long): LiveChannel? = channels.value.firstOrNull { it.id == channelId }
    override fun observeChannel(channelId: Long): Flow<LiveChannel?> = channels.map { list -> list.firstOrNull { it.id == channelId } }
    override fun observeRecent(limit: Int): Flow<List<LiveChannel>> =
        recentIds.map { ids -> ids.mapNotNull { id -> channels.value.firstOrNull { it.id == id } }.take(limit) }

    override fun search(query: String, limit: Int): Flow<SearchResults> {
        val q = SearchText.normalize(query)
        return channels.map { list ->
            SearchResults(
                query = query,
                channels = list.filter { SearchText.normalize(it.name).contains(q) }.take(limit),
                categories = categories.value.filter { SearchText.normalize(it.name).contains(q) },
            )
        }
    }

    override suspend fun setFavorite(channelId: Long, favorite: Boolean) =
        channels.update { list -> list.map { if (it.id == channelId) it.copy(isFavorite = favorite) else it } }

    override suspend fun markWatched(channelId: Long) = recentIds.update { listOf(channelId) + (it - channelId) }

    private fun filtered(filter: ChannelFilter): List<LiveChannel> = when (filter) {
        ChannelFilter.All -> channels.value
        ChannelFilter.Favorites -> channels.value.filter { it.isFavorite }
        ChannelFilter.Recent -> recentIds.value.mapNotNull { id -> channels.value.firstOrNull { it.id == id } }
        is ChannelFilter.Category -> channels.value.filter { it.categoryId == filter.categoryId }
    }
}

fun syntheticChannel(id: Long, name: String = "Channel $id", categoryId: Long? = null, favorite: Boolean = false) = LiveChannel(
    id = id,
    sourceId = 1,
    categoryId = categoryId,
    name = name,
    logoUrl = null,
    number = id.toInt(),
    tvgId = null,
    isFavorite = favorite,
)
