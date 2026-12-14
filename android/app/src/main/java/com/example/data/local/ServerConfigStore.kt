package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SessionConfig
import com.example.data.model.ThemePreference
import com.example.data.model.UserMeDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.blogInDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "blogin_server_config"
)

class ServerConfigStore(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val FCM_DEVICE_TOKEN = stringPreferencesKey("fcm_device_token")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val USER_ID = intPreferencesKey("user_id")
        val USERNAME = stringPreferencesKey("username")
        val NAME = stringPreferencesKey("name")
        val EMAIL = stringPreferencesKey("email")
        val HEADLINE = stringPreferencesKey("headline")
        val BIO = stringPreferencesKey("bio")
        val LOCATION = stringPreferencesKey("location")
        val OPEN_TO = stringPreferencesKey("open_to")
        val WEBSITE_URL = stringPreferencesKey("website_url")
        val GITHUB_URL = stringPreferencesKey("github_url")
        val LINKEDIN_URL = stringPreferencesKey("linkedin_url")
        val SKILLS_CSV = stringPreferencesKey("skills_csv")
        val PREFERRED_HASHTAGS_CSV = stringPreferencesKey("preferred_hashtags_csv")
        val PROFILE_PIC = stringPreferencesKey("profile_pic")
        val IS_PRIVATE = booleanPreferencesKey("is_private")
        val IS_VERIFIED = booleanPreferencesKey("is_verified")
        val IS_SERVER_ADMIN = booleanPreferencesKey("is_server_admin")
        val FOLLOWERS_COUNT = intPreferencesKey("followers_count")
        val FOLLOWING_COUNT = intPreferencesKey("following_count")
        val POSTS_COUNT = intPreferencesKey("posts_count")
        val PROFILE_COMPLETENESS = intPreferencesKey("profile_completeness")
        val JOINED_AT = stringPreferencesKey("joined_at")
    }

    val sessionFlow: Flow<SessionConfig> = context.blogInDataStore.data.map { prefs ->
        SessionConfig(
            baseUrl = prefs[Keys.BASE_URL]?.takeIf { it.isNotBlank() } ?: SessionConfig.DEFAULT_BASE_URL,
            accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty(),
            fcmDeviceToken = prefs[Keys.FCM_DEVICE_TOKEN].orEmpty(),
            themePreference = ThemePreference.fromWire(prefs[Keys.THEME_PREFERENCE]),
            currentUserId = prefs[Keys.USER_ID] ?: -1,
            currentUsername = prefs[Keys.USERNAME].orEmpty(),
            currentName = prefs[Keys.NAME].orEmpty(),
            currentEmail = prefs[Keys.EMAIL].orEmpty(),
            currentHeadline = prefs[Keys.HEADLINE].orEmpty(),
            currentBio = prefs[Keys.BIO].orEmpty(),
            currentLocation = prefs[Keys.LOCATION].orEmpty(),
            currentOpenTo = prefs[Keys.OPEN_TO].orEmpty(),
            currentWebsiteUrl = prefs[Keys.WEBSITE_URL].orEmpty(),
            currentGithubUrl = prefs[Keys.GITHUB_URL].orEmpty(),
            currentLinkedinUrl = prefs[Keys.LINKEDIN_URL].orEmpty(),
            currentSkills = decodeCsv(prefs[Keys.SKILLS_CSV]),
            currentPreferredHashtags = decodeCsv(prefs[Keys.PREFERRED_HASHTAGS_CSV]),
            currentProfilePic = prefs[Keys.PROFILE_PIC],
            currentIsPrivate = prefs[Keys.IS_PRIVATE] ?: false,
            currentIsVerified = prefs[Keys.IS_VERIFIED] ?: false,
            isServerAdmin = prefs[Keys.IS_SERVER_ADMIN] ?: false,
            followersCount = prefs[Keys.FOLLOWERS_COUNT] ?: 0,
            followingCount = prefs[Keys.FOLLOWING_COUNT] ?: 0,
            postsCount = prefs[Keys.POSTS_COUNT] ?: 0,
            profileCompleteness = prefs[Keys.PROFILE_COMPLETENESS] ?: 0,
            joinedAt = prefs[Keys.JOINED_AT]
        )
    }

    suspend fun saveBaseUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        if (normalized.isBlank()) return
        context.blogInDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = normalized
        }
    }

    suspend fun saveTokens(accessToken: String, refreshToken: String? = null) {
        context.blogInDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken.trim()
            if (!refreshToken.isNullOrBlank()) {
                prefs[Keys.REFRESH_TOKEN] = refreshToken.trim()
            }
        }
    }

    suspend fun saveFcmDeviceToken(token: String) {
        context.blogInDataStore.edit { prefs ->
            prefs[Keys.FCM_DEVICE_TOKEN] = token.trim()
        }
    }

    suspend fun saveThemePreference(preference: ThemePreference) {
        context.blogInDataStore.edit { prefs ->
            prefs[Keys.THEME_PREFERENCE] = preference.wireValue
        }
    }

    suspend fun saveUserProfile(user: UserMeDto) {
        context.blogInDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = user.id
            prefs[Keys.USERNAME] = user.username
            prefs[Keys.NAME] = user.name?.takeIf { it.isNotBlank() } ?: user.username
            user.email?.let { prefs[Keys.EMAIL] = it }
            prefs[Keys.HEADLINE] = user.headline.orEmpty()
            prefs[Keys.BIO] = user.bio.orEmpty()
            prefs[Keys.LOCATION] = user.location.orEmpty()
            prefs[Keys.OPEN_TO] = user.openTo.orEmpty()
            prefs[Keys.WEBSITE_URL] = user.websiteUrl.orEmpty()
            prefs[Keys.GITHUB_URL] = user.githubUrl.orEmpty()
            prefs[Keys.LINKEDIN_URL] = user.linkedinUrl.orEmpty()
            prefs[Keys.SKILLS_CSV] = encodeCsv(user.skills.orEmpty())
            prefs[Keys.PREFERRED_HASHTAGS_CSV] = encodeCsv(user.preferredHashtags.orEmpty())
            if (user.profilePic != null) {
                prefs[Keys.PROFILE_PIC] = user.profilePic
            } else {
                prefs.remove(Keys.PROFILE_PIC)
            }
            prefs[Keys.IS_PRIVATE] = user.isPrivate ?: false
            prefs[Keys.IS_VERIFIED] = user.isVerified ?: false
            prefs[Keys.IS_SERVER_ADMIN] = user.isServerAdmin ?: false
            prefs[Keys.FOLLOWERS_COUNT] = user.followersCount ?: 0
            prefs[Keys.FOLLOWING_COUNT] = user.followingCount ?: 0
            prefs[Keys.POSTS_COUNT] = user.postsCount ?: 0
            prefs[Keys.PROFILE_COMPLETENESS] = user.profileCompleteness ?: 0
            user.joinedAt?.let { prefs[Keys.JOINED_AT] = it }
        }
    }

    suspend fun clearSession(keepBaseUrl: Boolean = true) {
        context.blogInDataStore.edit { prefs ->
            val savedUrl = prefs[Keys.BASE_URL]
            val fcmToken = prefs[Keys.FCM_DEVICE_TOKEN]
            val savedTheme = prefs[Keys.THEME_PREFERENCE]
            prefs.clear()
            if (keepBaseUrl && !savedUrl.isNullOrBlank()) {
                prefs[Keys.BASE_URL] = savedUrl
            }
            if (!fcmToken.isNullOrBlank()) {
                prefs[Keys.FCM_DEVICE_TOKEN] = fcmToken
            }
            if (!savedTheme.isNullOrBlank()) {
                prefs[Keys.THEME_PREFERENCE] = savedTheme
            }
        }
    }

    private fun encodeCsv(items: List<String>): String =
        items.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\u001F")

    private fun decodeCsv(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList()
        else raw.split("\u001F").map { it.trim() }.filter { it.isNotBlank() }
}
