package com.yallapps.yalltv.core.database

import androidx.room.withTransaction
import javax.inject.Inject

/** Lets the data layer group DAO calls atomically without depending on Room APIs directly. */
class TransactionRunner @Inject constructor(private val database: YallTvDatabase) {
    suspend operator fun <R> invoke(block: suspend () -> R): R = database.withTransaction(block)
}
