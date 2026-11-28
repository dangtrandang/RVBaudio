package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.SiteProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteProfileDao {

    @Upsert
    suspend fun upsert(profile: SiteProfileEntity)

    @Query("SELECT * FROM site_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SiteProfileEntity?

    @Query("SELECT * FROM site_profiles WHERE domain = :domain LIMIT 1")
    suspend fun getByDomain(domain: String): SiteProfileEntity?

    @Query("SELECT * FROM site_profiles ORDER BY displayName ASC")
    fun observeAll(): Flow<List<SiteProfileEntity>>

    @Query("SELECT * FROM site_profiles ORDER BY displayName ASC")
    suspend fun getAll(): List<SiteProfileEntity>

    @Query("DELETE FROM site_profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}
