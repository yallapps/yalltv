package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.EpgDao
import com.yallapps.yalltv.core.database.dao.GuideChannelRow
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.EpgMappingEntity
import com.yallapps.yalltv.domain.model.GuideChannel
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.repository.GuideMappingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineGuideMappingRepository @Inject constructor(
    private val liveDao: LiveDao,
    private val epgDao: EpgDao,
    private val sourceDao: SourceDao,
    private val transaction: TransactionRunner,
) : GuideMappingRepository {

    override fun observeGuideChannels(channelId: Long, query: String, limit: Int): Flow<List<GuideChannel>> =
        flow { emit(liveDao.channelEntity(channelId)) }.flatMapLatest { channel ->
            if (channel == null) return@flatMapLatest flowOf(emptyList())
            val normalized = SearchText.normalize(query).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            epgDao.observeGuideChannels(channel.sourceId, "%$normalized%", limit).map { rows -> rows.map(GuideChannelRow::toDomain) }
        }

    override fun observeMapping(channelId: Long): Flow<String?> = flow { emit(liveDao.channelEntity(channelId)) }.flatMapLatest { channel ->
        if (channel == null) flowOf(null) else epgDao.observeMapping(channel.sourceId, channel.stableKey)
    }

    override suspend fun setMapping(channelId: Long, epgChannelId: String?) = transaction {
        val channel = liveDao.channelEntity(channelId) ?: return@transaction
        val source = sourceDao.get(channel.sourceId) ?: return@transaction
        if (epgChannelId == null) {
            epgDao.deleteMapping(channel.sourceId, channel.stableKey)
        } else {
            epgDao.upsertMapping(EpgMappingEntity(channel.sourceId, channel.stableKey, epgChannelId))
        }
        // Re-run matching so the change shows immediately (and automatic matching returns when cleared).
        epgDao.matchChannels(source.id, source.epgGeneration, source.activeGeneration)
    }
}

private fun GuideChannelRow.toDomain() = GuideChannel(id = id, name = name)
