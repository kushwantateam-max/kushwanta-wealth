package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoChatMessageType
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.repository.RoyalLudoChatRepository
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Firebase RTDB repository for separated Lobby Chat & Live In-Game Chat,
 * bounded pagination, chronological deduplication, and moderation reporting.
 * Strictly text & emoji only — zero voice/microphone features.
 */
class FirebaseRoyalLudoChatRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoChatRepository {

    override fun observeMessages(
        roomId: String,
        context: LudoChatContext,
        selfUid: String?,
        limit: Int
    ): Flow<LudoDataState<List<LudoChatMessage>>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (roomId.isBlank() || db == null) {
            trySend(LudoDataState.Ready(emptyList()))
            awaitClose { }
            return@callbackFlow
        }

        val nodeName = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
        val query = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
            .child(roomId)
            .child(nodeName)
            .orderByChild("createdAt")
            .limitToLast(limit.coerceIn(10, 120))

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { parseMessage(it, selfUid) }
                trySend(LudoDataState.Ready(RoyalLudoEngine.mergeAndDeduplicateMessages(emptyList(), list)))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(LudoDataState.Unavailable(error.message))
            }
        }
        query.addValueEventListener(listener)
        awaitClose { query.removeEventListener(listener) }
    }

    override suspend fun loadOlderMessages(
        roomId: String,
        context: LudoChatContext,
        selfUid: String?,
        beforeTimestamp: Long,
        pageSize: Int
    ): LudoOperationResult<List<LudoChatMessage>> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        if (roomId.isBlank() || beforeTimestamp <= 0L) {
            return LudoOperationResult.Success(emptyList())
        }
        val nodeName = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
        return try {
            val snap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
                .child(roomId)
                .child(nodeName)
                .orderByChild("createdAt")
                .endAt((beforeTimestamp - 1L).toDouble())
                .limitToLast(pageSize.coerceIn(10, 80))
                .get()
                .awaitResult()
            val list = snap.children.mapNotNull { parseMessage(it, selfUid) }
            LudoOperationResult.Success(RoyalLudoEngine.mergeAndDeduplicateMessages(emptyList(), list))
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to load older chat messages.")
        }
    }

    override suspend fun sendMessage(
        roomId: String,
        context: LudoChatContext,
        sender: LudoProfile,
        rawText: String,
        type: LudoChatMessageType
    ): LudoOperationResult<Unit> {
        val senderUid = sender.uid
        if (senderUid.isNullOrBlank() || !sender.isAuthenticated) {
            return LudoOperationResult.Error("Sign in to chat.")
        }
        val cleanText = RoyalLudoEngine.validateChatMessageText(rawText)
            ?: return LudoOperationResult.Error("Message cannot be empty.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            // Confirm sender is actually seated in this room
            val memberSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(senderUid)
                .get()
                .awaitResult()
            if (!memberSnap.exists()) {
                return LudoOperationResult.Error("Join this room before sending messages.")
            }

            val nodeName = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
            val chatRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).child(nodeName)
            val messageId = chatRef.push().key ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "messageId" to messageId,
                "senderUid" to senderUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to (sender.playerId.rawCode ?: ""),
                "messageType" to type.name,
                "text" to cleanText,
                "createdAt" to now
            )
            chatRef.child(messageId).setValue(payload).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send chat message.")
        }
    }

    override suspend fun reportMessage(
        roomId: String,
        context: LudoChatContext,
        reporterUid: String,
        message: LudoChatMessage,
        reason: String
    ): LudoOperationResult<Unit> {
        if (reporterUid.isBlank()) {
            return LudoOperationResult.Error("Sign in to report messages.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val reportId = UUID.randomUUID().toString()
            val payload = mapOf(
                "reportId" to reportId,
                "roomId" to roomId,
                "chatContext" to context.name,
                "messageId" to message.id,
                "reportedUid" to message.senderUid,
                "reporterUid" to reporterUid,
                "reason" to reason.trim().ifBlank { "Inappropriate message" }.take(140),
                "messageExcerpt" to message.messageText.take(180),
                "createdAt" to System.currentTimeMillis()
            )
            db.getReference(RoyalLudoRtdbPaths.LUDO_CHAT_REPORTS)
                .child(reportId)
                .setValue(payload)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to submit report.")
        }
    }

    private fun parseMessage(snap: DataSnapshot, selfUid: String?): LudoChatMessage? {
        val msgId = snap.child("messageId").getValue(String::class.java) ?: snap.key ?: return null
        val senderUid = snap.child("senderUid").getValue(String::class.java).orEmpty()
        val text = snap.child("text").getValue(String::class.java) ?: return null
        val createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L
        val timeLabel = if (createdAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(createdAt))
        } else {
            "Now"
        }
        return LudoChatMessage(
            id = msgId,
            senderUid = senderUid,
            senderName = snap.child("senderName").getValue(String::class.java) ?: "Player",
            senderPhotoUrl = snap.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            messageText = text,
            timestampLabel = timeLabel,
            isSelf = !selfUid.isNullOrBlank() && senderUid == selfUid,
            senderPlayerId = snap.child("senderPlayerId").getValue(String::class.java).orEmpty(),
            messageTypeName = snap.child("messageType").getValue(String::class.java) ?: LudoChatMessageType.TEXT.name,
            createdAt = createdAt
        )
    }
}
