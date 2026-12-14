package com.example.data.firebase

import android.content.Context
import com.example.data.model.AttachmentItem
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ChatConversation(
    val id: String,
    val participants: List<String>,
    val participantNames: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val updatedAtMillis: Long = 0L
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val attachments: List<AttachmentItem> = emptyList(),
    val sharedPostId: Int? = null,
    val deletedFor: List<String> = emptyList(),
    val isDeleted: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    val createdAtMillis: Long = 0L,
    val editedAtMillis: Long? = null
)

data class NicheTopicRoom(
    val slug: String,
    val title: String,
    val subtitle: String
)

object DefaultTopicRooms {
    val all = listOf(
        NicheTopicRoom("android-craft", "#android-craft", "Jetpack Compose, Kotlin & mobile architecture"),
        NicheTopicRoom("fastapi-builders", "#fastapi-builders", "FastAPI, Postgres, async Python & deployments"),
        NicheTopicRoom("design-systems", "#design-systems", "Editorial UI, typography & Material 3 craft"),
        NicheTopicRoom("indie-ship", "#indie-ship", "Weekly demos, feedback & launch stories"),
        NicheTopicRoom("open-source", "#open-source", "Maintainers, PRs & collaborations")
    )
}

sealed class FirebaseBridgeStatus {
    data object NotConfiguredOnDevice : FirebaseBridgeStatus()
    data object ServerDisabled : FirebaseBridgeStatus()
    data class Ready(val uid: String) : FirebaseBridgeStatus()
    data class Error(val message: String) : FirebaseBridgeStatus()
}

/**
 * Safely wraps FirebaseAuth, Cloud Firestore, and FCM so the app builds and runs
 * cleanly even before google-services.json is placed in app/.
 */
class FirebaseChatManager(private val context: Context) {

    fun isFirebaseAvailable(): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    fun currentUid(): String? {
        if (!isFirebaseAvailable()) return null
        return runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
    }

    suspend fun signInWithCustomToken(customToken: String): Result<String> {
        if (!isFirebaseAvailable()) {
            return Result.failure(IllegalStateException("Firebase is not configured on this build (add app/google-services.json)."))
        }
        return runCatching {
            val authResult = FirebaseAuth.getInstance().signInWithCustomToken(customToken).awaitTask()
            authResult.user?.uid ?: throw IllegalStateException("Firebase custom-token sign-in returned no UID")
        }
    }

    fun signOutFirebase() {
        if (!isFirebaseAvailable()) return
        runCatching { FirebaseAuth.getInstance().signOut() }
    }

    suspend fun fetchFcmToken(): String? {
        if (!isFirebaseAvailable()) return null
        return runCatching {
            FirebaseMessaging.getInstance().token.awaitTask()
        }.getOrNull()
    }

    fun buildConversationId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    fun observeConversations(currentUid: String): Flow<List<ChatConversation>> {
        if (!isFirebaseAvailable() || currentUid.isBlank()) return flowOf(emptyList())
        return callbackFlow {
            val db = FirebaseFirestore.getInstance()
            val registration: ListenerRegistration = db.collection("conversations")
                .whereArrayContains("participants", currentUid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    val list = snapshot?.documents.orEmpty().map { doc ->
                        val participants = (doc.get("participants") as? List<*>)
                            ?.mapNotNull { it?.toString() }
                            .orEmpty()
                        val rawNames = doc.get("participantNames") as? Map<*, *>
                        val names = rawNames?.entries?.associate {
                            it.key.toString() to (it.value?.toString().orEmpty())
                        }.orEmpty()
                        val updatedAt = when (val rawTs = doc.get("updatedAt")) {
                            is Timestamp -> rawTs.toDate().time
                            is Number -> rawTs.toLong()
                            else -> 0L
                        }
                        ChatConversation(
                            id = doc.id,
                            participants = participants,
                            participantNames = names,
                            lastMessage = doc.getString("lastMessage").orEmpty(),
                            updatedAtMillis = updatedAt
                        )
                    }.sortedByDescending { it.updatedAtMillis }
                    trySend(list)
                }
            awaitClose { registration.remove() }
        }
    }

    fun observeConversationMessages(convId: String, currentUid: String): Flow<List<ChatMessage>> {
        if (!isFirebaseAvailable() || convId.isBlank()) return flowOf(emptyList())
        return observeMessagesCollection(
            collectionPath = "conversations/$convId/messages",
            currentUid = currentUid
        )
    }

    fun observeRoomMessages(roomSlug: String, currentUid: String): Flow<List<ChatMessage>> {
        if (!isFirebaseAvailable() || roomSlug.isBlank()) return flowOf(emptyList())
        return observeMessagesCollection(
            collectionPath = "rooms/$roomSlug/messages",
            currentUid = currentUid
        )
    }

    private fun observeMessagesCollection(collectionPath: String, currentUid: String): Flow<List<ChatMessage>> =
        callbackFlow {
            val db = FirebaseFirestore.getInstance()
            val registration = db.collection(collectionPath)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(100)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    val messages = snapshot?.documents.orEmpty().mapNotNull { doc ->
                        val deletedFor = (doc.get("deletedFor") as? List<*>)
                            ?.mapNotNull { it?.toString() }
                            .orEmpty()
                        if (currentUid.isNotBlank() && currentUid in deletedFor) {
                            return@mapNotNull null
                        }
                        val rawAttachments = (doc.get("attachments") as? List<*>)
                            ?.mapNotNull { entry ->
                                val map = entry as? Map<*, *> ?: return@mapNotNull null
                                val url = map["url"]?.toString() ?: return@mapNotNull null
                                AttachmentItem(
                                    url = url,
                                    type = map["type"]?.toString() ?: "image",
                                    name = map["name"]?.toString(),
                                    mimeType = map["mime_type"]?.toString() ?: map["mimeType"]?.toString(),
                                    size = (map["size"] as? Number)?.toInt()
                                )
                            }.orEmpty()

                        val createdAt = when (val ts = doc.get("createdAt")) {
                            is Timestamp -> ts.toDate().time
                            is Number -> ts.toLong()
                            else -> System.currentTimeMillis()
                        }
                        val editedAt = when (val ts = doc.get("editedAt")) {
                            is Timestamp -> ts.toDate().time
                            is Number -> ts.toLong()
                            else -> null
                        }
                        val rawReactions = (doc.get("reactions") as? Map<*, *>)
                            ?.entries
                            ?.mapNotNull { entry ->
                                val key = entry.key?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                val value = entry.value?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                key to value
                            }
                            ?.toMap()
                            .orEmpty()

                        ChatMessage(
                            id = doc.id,
                            senderId = doc.getString("senderId").orEmpty(),
                            senderName = doc.getString("senderName").orEmpty(),
                            text = doc.getString("text").orEmpty(),
                            attachments = rawAttachments,
                            sharedPostId = (doc.get("sharedPostId") as? Number)?.toInt(),
                            deletedFor = deletedFor,
                            isDeleted = doc.getBoolean("isDeleted") ?: false,
                            reactions = rawReactions,
                            createdAtMillis = createdAt,
                            editedAtMillis = editedAt
                        )
                    }
                    trySend(messages)
                }
            awaitClose { registration.remove() }
        }

    suspend fun sendDirectMessage(
        convId: String,
        senderUid: String,
        senderName: String,
        recipientUid: String,
        recipientName: String,
        text: String,
        attachments: List<AttachmentItem> = emptyList(),
        sharedPostId: Int? = null
    ): Result<String> {
        if (!isFirebaseAvailable()) {
            return Result.failure(IllegalStateException("Firebase is not configured yet."))
        }
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val convRef = db.collection("conversations").document(convId)
            val msgRef = convRef.collection("messages").document()

            val preview = when {
                text.isNotBlank() -> text.trim()
                attachments.isNotEmpty() -> "Sent ${attachments.size} attachment(s)"
                sharedPostId != null -> "Shared a post"
                else -> ""
            }

            val payload = hashMapOf<String, Any?>(
                "senderId" to senderUid,
                "senderName" to senderName,
                "text" to text.trim(),
                "attachments" to attachments.map {
                    mapOf(
                        "url" to it.url,
                        "type" to it.type,
                        "name" to it.name,
                        "mime_type" to it.mimeType,
                        "size" to it.size
                    )
                },
                "sharedPostId" to sharedPostId,
                "deletedFor" to emptyList<String>(),
                "isDeleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "editedAt" to null
            )

            val convPayload = hashMapOf<String, Any>(
                "participants" to listOf(senderUid, recipientUid).distinct(),
                "participantNames" to mapOf(senderUid to senderName, recipientUid to recipientName),
                "lastMessage" to preview,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            convRef.set(convPayload, SetOptions.merge()).awaitTask()
            msgRef.set(payload).awaitTask()
            msgRef.id
        }
    }

    suspend fun sendRoomMessage(
        roomSlug: String,
        senderUid: String,
        senderName: String,
        text: String,
        attachments: List<AttachmentItem> = emptyList(),
        sharedPostId: Int? = null
    ): Result<String> {
        if (!isFirebaseAvailable()) {
            return Result.failure(IllegalStateException("Firebase is not configured yet."))
        }
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val msgRef = db.collection("rooms").document(roomSlug).collection("messages").document()
            val payload = hashMapOf<String, Any?>(
                "senderId" to senderUid,
                "senderName" to senderName,
                "text" to text.trim(),
                "attachments" to attachments.map {
                    mapOf(
                        "url" to it.url,
                        "type" to it.type,
                        "name" to it.name,
                        "mime_type" to it.mimeType,
                        "size" to it.size
                    )
                },
                "sharedPostId" to sharedPostId,
                "deletedFor" to emptyList<String>(),
                "isDeleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "editedAt" to null
            )
            msgRef.set(payload).awaitTask()
            msgRef.id
        }
    }

    suspend fun deleteMessageForMe(
        convId: String?,
        roomSlug: String?,
        messageId: String,
        currentUid: String
    ): Result<Unit> {
        if (!isFirebaseAvailable()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val ref = when {
                !convId.isNullOrBlank() -> db.collection("conversations").document(convId).collection("messages").document(messageId)
                !roomSlug.isNullOrBlank() -> db.collection("rooms").document(roomSlug).collection("messages").document(messageId)
                else -> throw IllegalArgumentException("Missing conversation or room id")
            }
            ref.update("deletedFor", FieldValue.arrayUnion(currentUid)).awaitTask()
            Unit
        }
    }

    suspend fun deleteMessageForEveryone(
        convId: String?,
        roomSlug: String?,
        messageId: String
    ): Result<Unit> {
        if (!isFirebaseAvailable()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val ref = when {
                !convId.isNullOrBlank() -> db.collection("conversations").document(convId).collection("messages").document(messageId)
                !roomSlug.isNullOrBlank() -> db.collection("rooms").document(roomSlug).collection("messages").document(messageId)
                else -> throw IllegalArgumentException("Missing conversation or room id")
            }
            ref.update(
                mapOf(
                    "isDeleted" to true,
                    "text" to "",
                    "attachments" to emptyList<Any>(),
                    "editedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()

            if (!convId.isNullOrBlank()) {
                runCatching {
                    db.collection("conversations").document(convId).set(
                        mapOf(
                            "lastMessage" to "This message was deleted",
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).awaitTask()
                }
            }
            Unit
        }
    }

    suspend fun deleteMessageAttachment(
        convId: String?,
        roomSlug: String?,
        message: ChatMessage,
        attachmentUrl: String
    ): Result<Int> {
        if (!isFirebaseAvailable()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val ref = when {
                !convId.isNullOrBlank() -> db.collection("conversations").document(convId).collection("messages").document(message.id)
                !roomSlug.isNullOrBlank() -> db.collection("rooms").document(roomSlug).collection("messages").document(message.id)
                else -> throw IllegalArgumentException("Missing conversation or room id")
            }

            val remaining = message.attachments.filterNot { it.url == attachmentUrl }
            val remainingMaps = remaining.map {
                mapOf(
                    "url" to it.url,
                    "type" to it.type,
                    "name" to it.name,
                    "mime_type" to it.mimeType,
                    "size" to it.size
                )
            }

            if (remaining.isEmpty() && message.text.isBlank() && message.sharedPostId == null) {
                ref.update(
                    mapOf(
                        "isDeleted" to true,
                        "attachments" to emptyList<Any>(),
                        "text" to "",
                        "editedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()

                if (!convId.isNullOrBlank()) {
                    runCatching {
                        db.collection("conversations").document(convId).set(
                            mapOf(
                                "lastMessage" to "This message was deleted",
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).awaitTask()
                    }
                }
            } else {
                ref.update(
                    mapOf(
                        "attachments" to remainingMaps,
                        "editedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()

                if (!convId.isNullOrBlank() && message.text.isBlank()) {
                    val preview = when {
                        remaining.isNotEmpty() -> "Sent ${remaining.size} attachment(s)"
                        message.sharedPostId != null -> "Shared a post"
                        else -> "This message was deleted"
                    }
                    runCatching {
                        db.collection("conversations").document(convId).set(
                            mapOf(
                                "lastMessage" to preview,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).awaitTask()
                    }
                }
            }
            remaining.size
        }
    }

    suspend fun toggleMessageReaction(
        convId: String?,
        roomSlug: String?,
        messageId: String,
        currentUid: String,
        chosenEmoji: String,
        existingMyEmoji: String?
    ): Result<String?> {
        if (!isFirebaseAvailable()) return Result.failure(IllegalStateException("Firebase unavailable"))
        if (currentUid.isBlank()) return Result.failure(IllegalStateException("User not authenticated with Firebase"))
        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val ref = when {
                !convId.isNullOrBlank() -> db.collection("conversations").document(convId).collection("messages").document(messageId)
                !roomSlug.isNullOrBlank() -> db.collection("rooms").document(roomSlug).collection("messages").document(messageId)
                else -> throw IllegalArgumentException("Missing conversation or room id")
            }
            if (existingMyEmoji == chosenEmoji) {
                ref.update("reactions.$currentUid", FieldValue.delete()).awaitTask()
                null
            } else {
                ref.update("reactions.$currentUid", chosenEmoji).awaitTask()
                chosenEmoji
            }
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            @Suppress("UNCHECKED_CAST")
            cont.resume(task.result as T)
        } else {
            cont.resumeWithException(task.exception ?: IllegalStateException("Firebase task failed"))
        }
    }
}
