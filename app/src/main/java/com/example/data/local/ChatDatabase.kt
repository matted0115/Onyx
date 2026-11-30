package com.example.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Immutable
@Entity(tableName = "chat_threads")
data class ChatThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val modelId: String,
    val lastPreview: String = "",
    val isPinned: Boolean = false,
    val isGenerating: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["threadId", "timestamp"])]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String, // "user" or "model"
    val content: String,
    val thoughtProcess: String = "",
    val attachmentsJson: String = "[]",
    val modelId: String = "",
    val thinkingLevel: String = "",
    val mediaResolution: String = "",
    val status: String = "COMPLETED",
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_threads ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllThreads(): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_threads WHERE id = :threadId LIMIT 1")
    suspend fun getThreadById(threadId: String): ChatThreadEntity?

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    fun observeMessages(threadId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC")
    suspend fun getMessagesOnce(threadId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): ChatMessageEntity?

    /**
     * CRITICAL: Uses OnConflictStrategy.IGNORE (never REPLACE!) because chat_messages has
     * ForeignKey(onDelete = CASCADE) on chat_threads. Using REPLACE in SQLite executes
     * DELETE + INSERT on the parent row, which cascades and wipes all prior messages!
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertThreadIfAbsent(thread: ChatThreadEntity): Long

    @Query(
        "UPDATE chat_threads SET title = :title, modelId = :modelId, isGenerating = :isGenerating, " +
            "updatedAt = :updatedAt, lastPreview = :lastPreview WHERE id = :threadId"
    )
    suspend fun updateThreadForSend(
        threadId: String,
        title: String,
        modelId: String,
        isGenerating: Boolean,
        updatedAt: Long,
        lastPreview: String
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET content = :content WHERE id = :messageId")
    suspend fun updateMessageContent(messageId: String, content: String)

    @Query(
        "UPDATE chat_messages SET content = :content, thoughtProcess = :thoughtProcess, " +
            "status = :status, errorMessage = :errorMessage, durationMs = :durationMs " +
            "WHERE id = :messageId"
    )
    suspend fun updateMessageProgress(
        messageId: String,
        content: String,
        thoughtProcess: String,
        status: String,
        errorMessage: String?,
        durationMs: Long
    )

    @Query(
        "UPDATE chat_messages SET modelId = :modelId, thinkingLevel = :thinkingLevel, " +
            "mediaResolution = :mediaResolution WHERE id = :messageId"
    )
    suspend fun updateMessageConfig(
        messageId: String,
        modelId: String,
        thinkingLevel: String,
        mediaResolution: String
    )

    @Query("UPDATE chat_messages SET attachmentsJson = :attachmentsJson WHERE id = :messageId")
    suspend fun updateMessageAttachments(
        messageId: String,
        attachmentsJson: String
    )

    @Query(
        "UPDATE chat_messages SET threadId = :targetThreadId, timestamp = :newTimestamp " +
            "WHERE id = :messageId"
    )
    suspend fun moveMessageToThread(
        messageId: String,
        targetThreadId: String,
        newTimestamp: Long
    )

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId AND timestamp > :afterTimestamp")
    suspend fun deleteMessagesAfter(threadId: String, afterTimestamp: Long)

    @Query(
        "UPDATE chat_threads SET isGenerating = :isGenerating, updatedAt = :updatedAt, " +
            "lastPreview = CASE WHEN :preview IS NOT NULL THEN :preview ELSE lastPreview END " +
            "WHERE id = :threadId"
    )
    suspend fun updateThreadGenerationState(
        threadId: String,
        isGenerating: Boolean,
        updatedAt: Long,
        preview: String?
    )

    @Query("UPDATE chat_threads SET title = :title, updatedAt = :updatedAt WHERE id = :threadId")
    suspend fun renameThread(threadId: String, title: String, updatedAt: Long)

    @Query("UPDATE chat_threads SET isPinned = :isPinned WHERE id = :threadId")
    suspend fun setThreadPinned(threadId: String, isPinned: Boolean)

    @Query("DELETE FROM chat_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: String)

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Query("UPDATE chat_threads SET isGenerating = 0 WHERE isGenerating = 1")
    suspend fun clearStaleGeneratingFlags()

    @Query(
        "UPDATE chat_messages SET status = 'CANCELLED', " +
            "errorMessage = 'Interrupted when the app process stopped.' " +
            "WHERE status = 'GENERATING'"
    )
    suspend fun clearStaleGeneratingMessages()
}

@Database(
    entities = [ChatThreadEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: ChatDatabase? = null

        fun getInstance(context: Context): ChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChatDatabase::class.java,
                    "onyx_chat.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
