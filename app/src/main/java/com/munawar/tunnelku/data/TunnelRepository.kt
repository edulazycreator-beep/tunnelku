package com.munawar.tunnelku.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** Akses tunggal ke tabel tunnel (Room). */
class TunnelRepository(context: Context) {

    private val dao: TunnelDao = AppDatabase.get(context).tunnelDao()

    val tunnels: Flow<List<TunnelEntity>> = dao.observeAll()

    suspend fun add(name: String, configText: String, makeActive: Boolean): Long {
        if (makeActive) dao.clearActive()
        val id = dao.insert(TunnelEntity(name = name, configText = configText, isActive = makeActive))
        return id
    }

    suspend fun setActive(id: Long) {
        dao.clearActive()
        dao.markActive(id)
    }

    suspend fun rename(id: Long, name: String) = dao.rename(id, name)

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun getActive(): TunnelEntity? = dao.getActive()

    suspend fun getById(id: Long): TunnelEntity? = dao.getById(id)
}
