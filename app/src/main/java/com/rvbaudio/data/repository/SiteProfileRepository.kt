package com.rvbaudio.data.repository

import com.rvbaudio.core.database.dao.SiteProfileDao
import com.rvbaudio.core.database.entity.SiteProfileEntity
import com.rvbaudio.domain.model.SiteHealthStatus
import com.rvbaudio.domain.model.SiteProfileRules
import com.rvbaudio.domain.model.SiteProfileSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class SiteProfileRepository(
    private val siteProfileDao: SiteProfileDao,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun observeAll(): Flow<List<SiteProfileEntity>> = siteProfileDao.observeAll()

    suspend fun getByDomain(domain: String): SiteProfileEntity? = withContext(Dispatchers.IO) {
        val normalized = domain.lowercase().removePrefix("www.").trim()
        if (normalized.isEmpty()) null else siteProfileDao.getByDomain(normalized)
    }

    suspend fun getById(id: String): SiteProfileEntity? = withContext(Dispatchers.IO) {
        siteProfileDao.getById(id)
    }

    fun parseRules(entity: SiteProfileEntity): SiteProfileRules? = runCatching {
        json.decodeFromString<SiteProfileRules>(entity.rulesJson)
    }.getOrNull()

    suspend fun saveProfile(
        domain: String,
        displayName: String,
        rules: SiteProfileRules,
        sourceType: String = SiteProfileSourceType.USER_CREATED,
    ): SiteProfileEntity = withContext(Dispatchers.IO) {
        val normalizedDomain = domain.lowercase().removePrefix("www.").trim()
        val now = System.currentTimeMillis()
        val existing = siteProfileDao.getByDomain(normalizedDomain)
        val normalizedRules = rules.copy(domain = normalizedDomain)
        val rulesJson = json.encodeToString(normalizedRules)

        val entity = if (existing != null) {
            existing.copy(
                displayName = displayName.trim().ifEmpty { normalizedDomain },
                rulesJson = rulesJson,
                sourceType = sourceType,
                healthStatus = SiteHealthStatus.HEALTHY,
                consecutiveFailures = 0,
                version = existing.version + 1,
                updatedAt = now,
            )
        } else {
            SiteProfileEntity(
                id = UUID.randomUUID().toString(),
                domain = normalizedDomain,
                displayName = displayName.trim().ifEmpty { normalizedDomain },
                rulesJson = rulesJson,
                sourceType = sourceType,
                healthStatus = SiteHealthStatus.HEALTHY,
                consecutiveFailures = 0,
                version = 1,
                createdAt = now,
                updatedAt = now,
            )
        }
        siteProfileDao.upsert(entity)
        entity
    }

    suspend fun recordSuccess(profileId: String) = withContext(Dispatchers.IO) {
        val existing = siteProfileDao.getById(profileId) ?: return@withContext
        if (existing.consecutiveFailures > 0 || existing.healthStatus != SiteHealthStatus.HEALTHY) {
            siteProfileDao.upsert(
                existing.copy(
                    consecutiveFailures = 0,
                    healthStatus = SiteHealthStatus.HEALTHY,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun recordFailure(profileId: String) = withContext(Dispatchers.IO) {
        val existing = siteProfileDao.getById(profileId) ?: return@withContext
        val failures = existing.consecutiveFailures + 1
        val health = when {
            failures >= 6 -> SiteHealthStatus.BROKEN
            failures >= 3 -> SiteHealthStatus.NEEDS_REVIEW
            else -> existing.healthStatus
        }
        siteProfileDao.upsert(
            existing.copy(
                consecutiveFailures = failures,
                healthStatus = health,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteProfile(id: String) = withContext(Dispatchers.IO) {
        siteProfileDao.deleteById(id)
    }
}
