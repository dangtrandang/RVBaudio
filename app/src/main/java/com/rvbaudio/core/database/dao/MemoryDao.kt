package com.rvbaudio.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rvbaudio.core.database.entity.ChapterSummaryEntity
import com.rvbaudio.core.database.entity.MemoryCharacterEntity
import com.rvbaudio.core.database.entity.MemoryEventEntity
import com.rvbaudio.core.database.entity.MemoryRelationshipEntity
import com.rvbaudio.core.database.entity.MemoryTermEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {

    // Characters
    @Upsert
    suspend fun upsertCharacter(character: MemoryCharacterEntity)

    @Query("SELECT * FROM memory_characters WHERE novelId = :novelId AND deletedAt IS NULL ORDER BY firstSeenChapterOrder ASC, canonicalName ASC")
    fun observeCharacters(novelId: String): Flow<List<MemoryCharacterEntity>>

    @Query("SELECT * FROM memory_characters WHERE novelId = :novelId AND deletedAt IS NULL AND firstSeenChapterOrder <= :maxChapterOrder ORDER BY firstSeenChapterOrder ASC")
    suspend fun getCharactersUpTo(novelId: String, maxChapterOrder: Int): List<MemoryCharacterEntity>

    @Query("UPDATE memory_characters SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteCharacter(id: String, deletedAt: Long)

    @Query("UPDATE memory_characters SET voiceProfileId = :voiceProfileId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateCharacterVoice(id: String, voiceProfileId: String?, updatedAt: Long)

    // Relationships
    @Upsert
    suspend fun upsertRelationship(relationship: MemoryRelationshipEntity)

    @Query("SELECT * FROM memory_relationships WHERE novelId = :novelId ORDER BY firstSeenChapterOrder ASC")
    fun observeRelationships(novelId: String): Flow<List<MemoryRelationshipEntity>>

    @Query("SELECT * FROM memory_relationships WHERE novelId = :novelId AND firstSeenChapterOrder <= :maxChapterOrder")
    suspend fun getRelationshipsUpTo(novelId: String, maxChapterOrder: Int): List<MemoryRelationshipEntity>

    // Terms
    @Upsert
    suspend fun upsertTerm(term: MemoryTermEntity)

    @Query("SELECT * FROM memory_terms WHERE novelId = :novelId AND deletedAt IS NULL ORDER BY termOriginal ASC")
    fun observeTerms(novelId: String): Flow<List<MemoryTermEntity>>

    @Query("SELECT * FROM memory_terms WHERE novelId = :novelId AND deletedAt IS NULL AND firstSeenChapterOrder <= :maxChapterOrder")
    suspend fun getTermsUpTo(novelId: String, maxChapterOrder: Int): List<MemoryTermEntity>

    @Query("UPDATE memory_terms SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteTerm(id: String, deletedAt: Long)

    // Events
    @Upsert
    suspend fun upsertEvent(event: MemoryEventEntity)

    @Query("SELECT * FROM memory_events WHERE novelId = :novelId ORDER BY firstSeenChapterOrder DESC")
    fun observeEvents(novelId: String): Flow<List<MemoryEventEntity>>

    @Query("SELECT * FROM memory_events WHERE novelId = :novelId AND firstSeenChapterOrder <= :maxChapterOrder AND eventStatus = 'OPEN' ORDER BY firstSeenChapterOrder DESC LIMIT :limit")
    suspend fun getOpenEventsUpTo(novelId: String, maxChapterOrder: Int, limit: Int = 8): List<MemoryEventEntity>

    // Chapter Summaries
    @Upsert
    suspend fun upsertSummary(summary: ChapterSummaryEntity)

    @Query("SELECT * FROM chapter_summaries WHERE novelId = :novelId AND chapterOrder < :beforeChapterOrder ORDER BY chapterOrder DESC LIMIT :limit")
    suspend fun getRecentSummariesBefore(novelId: String, beforeChapterOrder: Int, limit: Int = 5): List<ChapterSummaryEntity>
}
