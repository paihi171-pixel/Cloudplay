package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.QueueScheduler
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CloudServer
import com.example.data.model.GameCatalogItem
import com.example.data.model.GamingSession
import com.example.data.model.MembershipTier
import com.example.data.model.QueueSystemConfig
import com.example.data.model.QueueTicket
import com.example.data.model.ServerStatus
import com.example.data.model.ServerTier
import com.example.data.model.SessionStatus
import com.example.data.model.TicketStatus
import com.example.data.model.TierConfig
import com.example.data.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val Context.cloudPlayDataStore by preferencesDataStore(name = "cloudplay_recovery_prefs")

sealed interface PlayOutcome {
    data class SessionStarted(val session: GamingSession) : PlayOutcome
    data class Enqueued(val ticket: QueueTicket) : PlayOutcome
}

class CloudPlayRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private val activeTicketKey = stringPreferencesKey("active_ticket_id")

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing CloudPlay.")

    private fun sanitizeGamerTag(raw: String?): String {
        val cleaned = (raw ?: "Player")
            .substringBefore("@")
            .replace(Regex("[^a-zA-Z0-9 _\\-]"), "")
            .trim()
        return when {
            cleaned.length < 2 -> "CloudGamer"
            cleaned.length > 28 -> cleaned.take(28)
            else -> cleaned
        }
    }

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, uid: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.GET, path, userId)
        )
    }

    suspend fun ensureUserProfile(userId: String, displayNameHint: String?): Result<UserProfile> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val profile = existing.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = uid, userId = uid, gamerTag = sanitizeGamerTag(displayNameHint))
                Result.success(profile)
            } else {
                val tag = sanitizeGamerTag(displayNameHint ?: auth.currentUser?.displayName)
                val payload = mapOf(
                    "userId" to uid,
                    "gamerTag" to tag,
                    "membershipTier" to MembershipTier.FREE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = uid, userId = uid, gamerTag = tag)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMembershipTier(userId: String, tier: MembershipTier, gamerTag: String? = null): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>(
                "membershipTier" to tier.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!gamerTag.isNullOrBlank()) {
                updates["gamerTag"] = sanitizeGamerTag(gamerTag)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeIsAdmin(userId: String): Flow<Boolean> = flow {
        val user = auth.currentUser
        val emailAdmin = user?.email == "paihi171@gmail.com" && user.isEmailVerified
        if (emailAdmin) {
            emit(true)
            return@flow
        }
        val path = "admins/$userId"
        emitAll(
            db.collection("admins").document(userId)
                .snapshots()
                .map { it.exists() }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(false)
                }
        )
    }

    fun observeServers(userId: String): Flow<List<CloudServer>> = flow {
        val path = "servers"
        emitAll(
            db.collection("servers")
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudServer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeActiveQueueTickets(userId: String): Flow<List<QueueTicket>> = flow {
        val path = "queue_tickets"
        emitAll(
            db.collection("queue_tickets")
                .whereEqualTo("activeQueue", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(QueueTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeMyQueueTickets(userId: String): Flow<List<QueueTicket>> = flow {
        val path = "queue_tickets"
        emitAll(
            db.collection("queue_tickets")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(QueueTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeAllQueueTicketsForAdmin(userId: String): Flow<List<QueueTicket>> = flow {
        val path = "queue_tickets"
        emitAll(
            db.collection("queue_tickets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(QueueTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeMySessions(userId: String): Flow<List<GamingSession>> = flow {
        val path = "sessions"
        emitAll(
            db.collection("sessions")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GamingSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeAllSessionsForAdmin(userId: String): Flow<List<GamingSession>> = flow {
        val path = "sessions"
        emitAll(
            db.collection("sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(GamingSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeTierConfigs(userId: String): Flow<Map<MembershipTier, TierConfig>> = flow {
        val path = "tier_configs"
        emitAll(
            db.collection("tier_configs")
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TierConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associateBy { it.tierEnum() }
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeSystemConfig(userId: String): Flow<QueueSystemConfig> = flow {
        val path = "system_config"
        emitAll(
            db.collection("system_config")
                .whereEqualTo("publicVisible", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(QueueSystemConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull() ?: QueueSystemConfig(id = "queue_settings")
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    suspend fun getSavedTicketId(): String? {
        return appContext.cloudPlayDataStore.data.map { it[activeTicketKey] }.first()
    }

    suspend fun saveActiveTicketId(ticketId: String?) {
        appContext.cloudPlayDataStore.edit { prefs ->
            if (ticketId.isNullOrBlank()) prefs.remove(activeTicketKey)
            else prefs[activeTicketKey] = ticketId
        }
    }

    suspend fun pressPlay(
        game: GameCatalogItem,
        userProfile: UserProfile,
        servers: List<CloudServer>,
        activeQueueTickets: List<QueueTicket>,
        tierConfigs: Map<MembershipTier, TierConfig>,
        systemConfig: QueueSystemConfig,
    ): Result<PlayOutcome> {
        val path = "queue_tickets"
        return try {
            val uid = requireUserId()
            val tier = userProfile.tierEnum()
            val priorityWeight = QueueScheduler.priorityWeightFor(tier, tierConfigs)
            val maxSessionMinutes = QueueScheduler.maxSessionMinutesFor(tier, tierConfigs)
            val nowMillis = System.currentTimeMillis()
            val allowedTiers = QueueScheduler.allowedServerTiersFor(tier, tierConfigs)

            // Check if anyone ahead in the queue is already waiting for an eligible server
            val nonExpiredWaiting = QueueScheduler.sortActiveWaitingTickets(
                tickets = activeQueueTickets,
                nowMillis = nowMillis,
                agingBoostPerMinute = systemConfig.agingBoostPerMinute
            )
            val hasHigherOrEarlierWaiting = nonExpiredWaiting.any { waiting ->
                waiting.userId != uid &&
                    (QueueScheduler.allowedServerTiersFor(waiting.tierEnum(), tierConfigs) intersect allowedTiers).isNotEmpty()
            }

            val candidateServer = if (!hasHigherOrEarlierWaiting) {
                QueueScheduler.findBestAvailableServer(tier, servers, tierConfigs)
            } else {
                null
            }

            if (candidateServer != null) {
                // Atomic transaction: reserve slot on GPU server & create active session
                val sessionRef = db.collection("sessions").document()
                val outcome = db.runTransaction { tx ->
                    val serverRef = db.collection("servers").document(candidateServer.id)
                    val serverSnap = tx.get(serverRef)
                    val latestServer = serverSnap.toObject(CloudServer::class.java)
                    val canAllocate = latestServer != null &&
                        latestServer.statusEnum() == ServerStatus.ONLINE &&
                        latestServer.activeSessionsCount < latestServer.maxCapacity

                    if (canAllocate) {
                        tx.update(
                            serverRef,
                            mapOf(
                                "activeSessionsCount" to (latestServer.activeSessionsCount + 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val sessionPayload = mapOf(
                            "userId" to uid,
                            "gamerTag" to sanitizeGamerTag(userProfile.gamerTag),
                            "serverId" to latestServer.id,
                            "serverName" to latestServer.name,
                            "gameId" to game.id,
                            "gameTitle" to game.title,
                            "membershipTier" to tier.name,
                            "status" to SessionStatus.ACTIVE.name,
                            "maxDurationMinutes" to maxSessionMinutes,
                            "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        tx.set(sessionRef, sessionPayload)
                        PlayOutcome.SessionStarted(
                            GamingSession(
                                id = sessionRef.id,
                                userId = uid,
                                gamerTag = sanitizeGamerTag(userProfile.gamerTag),
                                serverId = latestServer.id,
                                serverName = latestServer.name,
                                gameId = game.id,
                                gameTitle = game.title,
                                membershipTier = tier.name,
                                status = SessionStatus.ACTIVE.name,
                                maxDurationMinutes = maxSessionMinutes
                            )
                        )
                    } else {
                        null
                    }
                }.await()

                if (outcome != null) {
                    saveActiveTicketId(null)
                    return Result.success(outcome)
                }
            }

            // All eligible servers busy or other players ahead -> enqueue with real priority
            val ticketRef = db.collection("queue_tickets").document()
            val graceSec = systemConfig.gracePeriodSeconds.coerceIn(15L, 600L)
            val gamerTag = sanitizeGamerTag(userProfile.gamerTag)
            val ticketPayload = mapOf(
                "userId" to uid,
                "gamerTag" to gamerTag,
                "gameId" to game.id,
                "gameTitle" to game.title,
                "membershipTier" to tier.name,
                "priorityWeight" to priorityWeight,
                "status" to TicketStatus.WAITING.name,
                "activeQueue" to true,
                "gracePeriodSeconds" to graceSec,
                "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ticketRef.set(ticketPayload).await()
            saveActiveTicketId(ticketRef.id)
            Result.success(
                PlayOutcome.Enqueued(
                    QueueTicket(
                        id = ticketRef.id,
                        userId = uid,
                        gamerTag = gamerTag,
                        gameId = game.id,
                        gameTitle = game.title,
                        membershipTier = tier.name,
                        priorityWeight = priorityWeight,
                        status = TicketStatus.WAITING.name,
                        activeQueue = true,
                        gracePeriodSeconds = graceSec
                    )
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun tryPromoteAndConnect(
        ticket: QueueTicket,
        candidateServer: CloudServer,
        tierConfigs: Map<MembershipTier, TierConfig>,
    ): Result<GamingSession> {
        val path = "queue_tickets/${ticket.id}"
        return try {
            val uid = requireUserId()
            check(ticket.userId == uid)
            val maxMinutes = QueueScheduler.maxSessionMinutesFor(ticket.tierEnum(), tierConfigs)
            val sessionRef = db.collection("sessions").document()
            val serverRef = db.collection("servers").document(candidateServer.id)
            val ticketRef = db.collection("queue_tickets").document(ticket.id)

            val session = db.runTransaction { tx ->
                val serverSnap = tx.get(serverRef)
                val ticketSnap = tx.get(ticketRef)
                val latestServer = serverSnap.toObject(CloudServer::class.java)
                    ?: throw IllegalStateException("Server no longer exists")
                val latestTicket = ticketSnap.toObject(QueueTicket::class.java)
                    ?: throw IllegalStateException("Ticket no longer exists")

                if (latestTicket.statusEnum() != TicketStatus.WAITING &&
                    latestTicket.statusEnum() != TicketStatus.READY
                ) {
                    throw IllegalStateException("Ticket is no longer active")
                }
                if (latestServer.statusEnum() != ServerStatus.ONLINE ||
                    latestServer.activeSessionsCount >= latestServer.maxCapacity
                ) {
                    throw IllegalStateException("Server slot was claimed by another player")
                }

                tx.update(
                    serverRef,
                    mapOf(
                        "activeSessionsCount" to (latestServer.activeSessionsCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val sessionPayload = mapOf(
                    "userId" to uid,
                    "gamerTag" to latestTicket.gamerTag,
                    "serverId" to latestServer.id,
                    "serverName" to latestServer.name,
                    "gameId" to latestTicket.gameId,
                    "gameTitle" to latestTicket.gameTitle,
                    "membershipTier" to latestTicket.membershipTier,
                    "status" to SessionStatus.ACTIVE.name,
                    "maxDurationMinutes" to maxMinutes,
                    "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(sessionRef, sessionPayload)

                tx.update(
                    ticketRef,
                    mapOf(
                        "status" to TicketStatus.CONNECTED.name,
                        "activeQueue" to false,
                        "allocatedServerId" to latestServer.id,
                        "allocatedServerName" to latestServer.name,
                        "sessionId" to sessionRef.id,
                        "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                GamingSession(
                    id = sessionRef.id,
                    userId = uid,
                    gamerTag = latestTicket.gamerTag,
                    serverId = latestServer.id,
                    serverName = latestServer.name,
                    gameId = latestTicket.gameId,
                    gameTitle = latestTicket.gameTitle,
                    membershipTier = latestTicket.membershipTier,
                    status = SessionStatus.ACTIVE.name,
                    maxDurationMinutes = maxMinutes
                )
            }.await()

            saveActiveTicketId(null)
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendQueueHeartbeat(ticketId: String): Result<Unit> {
        val path = "queue_tickets/$ticketId"
        return try {
            requireUserId()
            db.collection("queue_tickets").document(ticketId)
                .update(
                    mapOf(
                        "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendSessionHeartbeat(sessionId: String): Result<Unit> {
        val path = "sessions/$sessionId"
        return try {
            requireUserId()
            db.collection("sessions").document(sessionId)
                .update(
                    mapOf(
                        "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelQueue(ticketId: String): Result<Unit> {
        val path = "queue_tickets/$ticketId"
        return try {
            requireUserId()
            db.collection("queue_tickets").document(ticketId)
                .update(
                    mapOf(
                        "status" to TicketStatus.CANCELLED.name,
                        "activeQueue" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            saveActiveTicketId(null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun expireDisconnectedTicket(ticketId: String): Result<Unit> {
        val path = "queue_tickets/$ticketId"
        return try {
            requireUserId()
            db.collection("queue_tickets").document(ticketId)
                .update(
                    mapOf(
                        "status" to TicketStatus.EXPIRED.name,
                        "activeQueue" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Do not crash if another client already expired it or grace window slightly skewed
            Result.failure(e)
        }
    }

    suspend fun endSession(session: GamingSession): Result<Unit> {
        val path = "sessions/${session.id}"
        return try {
            requireUserId()
            val sessionRef = db.collection("sessions").document(session.id)
            val serverRef = db.collection("servers").document(session.serverId)
            db.runTransaction { tx ->
                val sessionSnap = tx.get(sessionRef)
                val latestSession = sessionSnap.toObject(GamingSession::class.java)
                val serverSnap = tx.get(serverRef)
                val latestServer = serverSnap.toObject(CloudServer::class.java)

                if (latestSession != null && latestSession.statusEnum() == SessionStatus.ACTIVE) {
                    tx.update(
                        sessionRef,
                        mapOf(
                            "status" to SessionStatus.ENDED.name,
                            "endedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (latestServer != null && latestServer.activeSessionsCount > 0L) {
                        tx.update(
                            serverRef,
                            mapOf(
                                "activeSessionsCount" to (latestServer.activeSessionsCount - 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN OPERATIONS ---

    suspend fun seedClusterDefaults(): Result<Unit> {
        val path = "servers"
        return try {
            requireUserId()
            val batch = db.batch()
            val existingServers = db.collection("servers").limit(1).get().await()
            if (existingServers.isEmpty) {
                val defaultServers = listOf(
                    "srv_us_west_std_01" to mapOf(
                        "name" to "US-WEST-EDGE-01",
                        "region" to "US-West",
                        "gpuModel" to "NVIDIA A10G Cloud",
                        "tier" to ServerTier.STANDARD.name,
                        "status" to ServerStatus.ONLINE.name,
                        "maxCapacity" to 2L,
                        "activeSessionsCount" to 0L,
                        "avgSessionSeconds" to 60L,
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "srv_eu_central_pro_01" to mapOf(
                        "name" to "EU-CENTRAL-PRO-02",
                        "region" to "EU-Central",
                        "gpuModel" to "NVIDIA L40S Blade",
                        "tier" to ServerTier.PRO.name,
                        "status" to ServerStatus.ONLINE.name,
                        "maxCapacity" to 2L,
                        "activeSessionsCount" to 0L,
                        "avgSessionSeconds" to 75L,
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "srv_ap_east_ultra_01" to mapOf(
                        "name" to "AP-EAST-ULTRA-03",
                        "region" to "AP-Northeast",
                        "gpuModel" to "NVIDIA RTX 4090 Ultra",
                        "tier" to ServerTier.ULTRA.name,
                        "status" to ServerStatus.ONLINE.name,
                        "maxCapacity" to 2L,
                        "activeSessionsCount" to 0L,
                        "avgSessionSeconds" to 90L,
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                defaultServers.forEach { (id, data) ->
                    batch.set(db.collection("servers").document(id), data)
                }
            }

            val existingTiers = db.collection("tier_configs").limit(1).get().await()
            if (existingTiers.isEmpty) {
                val tiers = listOf(
                    MembershipTier.FREE to mapOf(
                        "tierId" to MembershipTier.FREE.name,
                        "label" to "Free",
                        "priorityWeight" to 10L,
                        "maxSessionMinutes" to 30L,
                        "allowedServerTiers" to "STANDARD",
                        "description" to "Standard queue, Standard GPUs (1080p/60), 30m limit",
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    MembershipTier.PRO to mapOf(
                        "tierId" to MembershipTier.PRO.name,
                        "label" to "Pro",
                        "priorityWeight" to 50L,
                        "maxSessionMinutes" to 120L,
                        "allowedServerTiers" to "STANDARD,PRO",
                        "description" to "Faster priority queue, Pro GPUs (1440p/120), 120m limit",
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    MembershipTier.ULTRA to mapOf(
                        "tierId" to MembershipTier.ULTRA.name,
                        "label" to "Ultra",
                        "priorityWeight" to 100L,
                        "maxSessionMinutes" to 360L,
                        "allowedServerTiers" to "STANDARD,PRO,ULTRA",
                        "description" to "Highest priority, RTX 4090 4K HDR GPUs, 360m extended sessions",
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tiers.forEach { (tier, data) ->
                    batch.set(db.collection("tier_configs").document(tier.name), data)
                }
            }

            val existingSys = db.collection("system_config").document("queue_settings").get().await()
            if (!existingSys.exists()) {
                batch.set(
                    db.collection("system_config").document("queue_settings"),
                    mapOf(
                        "gracePeriodSeconds" to 60L,
                        "heartbeatIntervalSeconds" to 10L,
                        "agingBoostPerMinute" to 5L,
                        "autoAllocateEnabled" to true,
                        "publicVisible" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addServer(
        name: String,
        region: String,
        gpuModel: String,
        tier: ServerTier,
        maxCapacity: Long,
    ): Result<Unit> {
        val docRef = db.collection("servers").document()
        return try {
            requireUserId()
            val payload = mapOf(
                "name" to name.trim().take(48),
                "region" to region.trim().take(32),
                "gpuModel" to gpuModel.trim().take(48),
                "tier" to tier.name,
                "status" to ServerStatus.ONLINE.name,
                "maxCapacity" to maxCapacity.coerceIn(1L, 64L),
                "activeSessionsCount" to 0L,
                "avgSessionSeconds" to 60L,
                "publicVisible" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateServerCapacityAndStatus(
        server: CloudServer,
        newCapacity: Long,
        newStatus: ServerStatus,
    ): Result<Unit> {
        val path = "servers/${server.id}"
        return try {
            requireUserId()
            val clampedCap = newCapacity.coerceIn(1L, 64L)
            val clampedActive = server.activeSessionsCount.coerceAtMost(clampedCap)
            db.collection("servers").document(server.id)
                .update(
                    mapOf(
                        "maxCapacity" to clampedCap,
                        "activeSessionsCount" to clampedActive,
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteServer(serverId: String): Result<Unit> {
        val path = "servers/$serverId"
        return try {
            requireUserId()
            db.collection("servers").document(serverId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTierConfig(
        tier: MembershipTier,
        priorityWeight: Long,
        maxSessionMinutes: Long,
    ): Result<Unit> {
        val path = "tier_configs/${tier.name}"
        return try {
            requireUserId()
            db.collection("tier_configs").document(tier.name)
                .update(
                    mapOf(
                        "priorityWeight" to priorityWeight.coerceIn(1L, 1000L),
                        "maxSessionMinutes" to maxSessionMinutes.coerceIn(5L, 720L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSystemConfig(
        gracePeriodSeconds: Long,
        agingBoostPerMinute: Long,
    ): Result<Unit> {
        val path = "system_config/queue_settings"
        return try {
            requireUserId()
            db.collection("system_config").document("queue_settings")
                .update(
                    mapOf(
                        "gracePeriodSeconds" to gracePeriodSeconds.coerceIn(15L, 600L),
                        "agingBoostPerMinute" to agingBoostPerMinute.coerceIn(0L, 50L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminEvictTicket(ticketId: String): Result<Unit> {
        val path = "queue_tickets/$ticketId"
        return try {
            requireUserId()
            db.collection("queue_tickets").document(ticketId)
                .update(
                    mapOf(
                        "status" to TicketStatus.EXPIRED.name,
                        "activeQueue" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
