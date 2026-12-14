package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_posts")
data class CachedPostEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val content: String,
    val postType: String = "insight",
    val visibility: String = "public",
    val rawHashtags: String?,
    val imageUrl: String?,
    val attachmentsJson: String? = null,
    val ratings: Int = 0,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val bookmarksCount: Int = 0,
    val repostsCount: Int = 0,
    val isLiked: Boolean = false,
    val isBookmarked: Boolean = false,
    val publishedAt: String?,
    val shareUrl: String? = null,
    val authorId: Int,
    val authorUsername: String,
    val authorName: String,
    val authorHeadline: String? = null,
    val authorProfilePic: String? = null,
    val authorIsPrivate: Boolean = false,
    val authorIsVerified: Boolean = false,
    val authorOpenTo: String? = null,
    val repostJson: String? = null,
    val syncedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_creators")
data class CachedCreatorEntity(
    @PrimaryKey val id: Int,
    val username: String,
    val name: String,
    val headline: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val openTo: String? = null,
    val profilePic: String? = null,
    val isPrivate: Boolean = false,
    val isVerified: Boolean = false,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val followStatus: String = "none", // "none", "accepted", "pending"
    val connectionStatus: String? = null,
    val isBlocked: Boolean = false,
    val isFollowerOfMe: Boolean = false,
    val syncedAt: Long = System.currentTimeMillis()
)

@Dao
interface CachedPostDao {
    @Query("SELECT * FROM cached_posts ORDER BY id DESC")
    fun observeAllPosts(): Flow<List<CachedPostEntity>>

    @Query("SELECT * FROM cached_posts WHERE id = :postId LIMIT 1")
    suspend fun getPostById(postId: Int): CachedPostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosts(posts: List<CachedPostEntity>)

    @Query("UPDATE cached_posts SET ratings = :likes, likesCount = :likes, isLiked = :isLiked WHERE id = :postId")
    suspend fun updateLikeState(postId: Int, likes: Int, isLiked: Boolean)

    @Query("UPDATE cached_posts SET bookmarksCount = :count, isBookmarked = :isBookmarked WHERE id = :postId")
    suspend fun updateBookmarkState(postId: Int, count: Int, isBookmarked: Boolean)

    @Query("UPDATE cached_posts SET commentsCount = :count WHERE id = :postId")
    suspend fun updateCommentsCount(postId: Int, count: Int)

    @Query("DELETE FROM cached_posts WHERE id = :postId")
    suspend fun deletePostById(postId: Int)

    @Query("DELETE FROM cached_posts")
    suspend fun clearAll()
}

@Dao
interface CachedCreatorDao {
    @Query("SELECT * FROM cached_creators ORDER BY name COLLATE NOCASE ASC")
    fun observeAllCreators(): Flow<List<CachedCreatorEntity>>

    @Query("SELECT * FROM cached_creators WHERE id = :userId LIMIT 1")
    suspend fun getCreatorById(userId: Int): CachedCreatorEntity?

    @Query("SELECT * FROM cached_creators")
    suspend fun getAllCreatorsSnapshot(): List<CachedCreatorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreators(creators: List<CachedCreatorEntity>)

    @Query("UPDATE cached_creators SET followStatus = :followStatus WHERE id = :userId")
    suspend fun updateFollowStatus(userId: Int, followStatus: String)

    @Query("UPDATE cached_creators SET isBlocked = :isBlocked WHERE id = :userId")
    suspend fun updateBlockState(userId: Int, isBlocked: Boolean)

    @Query("DELETE FROM cached_creators")
    suspend fun clearAll()
}

@Database(
    entities = [CachedPostEntity::class, CachedCreatorEntity::class],
    version = 3,
    exportSchema = false
)
abstract class BlogInCacheDatabase : RoomDatabase() {
    abstract fun postDao(): CachedPostDao
    abstract fun creatorDao(): CachedCreatorDao

    companion object {
        @Volatile
        private var instance: BlogInCacheDatabase? = null

        fun getInstance(context: Context): BlogInCacheDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BlogInCacheDatabase::class.java,
                    "blogin_feed_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
