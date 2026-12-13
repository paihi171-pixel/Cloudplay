package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MembershipTier(
    val displayName: String,
    val badgeTitle: String,
    val defaultWeight: Long,
    val defaultSessionMinutes: Long,
    val streamQuality: String,
    val allowedServerTiers: Set<ServerTier>,
) {
    FREE(
        displayName = "Free",
        badgeTitle = "CLOUDPLAY FREE",
        defaultWeight = 10L,
        defaultSessionMinutes = 30L,
        streamQuality = "1080p • 60 FPS",
        allowedServerTiers = setOf(ServerTier.STANDARD)
    ),
    PRO(
        displayName = "Pro",
        badgeTitle = "CLOUDPLAY PRO",
        defaultWeight = 50L,
        defaultSessionMinutes = 120L,
        streamQuality = "1440p • 120 FPS",
        allowedServerTiers = setOf(ServerTier.STANDARD, ServerTier.PRO)
    ),
    ULTRA(
        displayName = "Ultra",
        badgeTitle = "CLOUDPLAY ULTRA",
        defaultWeight = 100L,
        defaultSessionMinutes = 360L,
        streamQuality = "4K HDR • 120 FPS",
        allowedServerTiers = setOf(ServerTier.STANDARD, ServerTier.PRO, ServerTier.ULTRA)
    );

    companion object {
        fun fromRaw(raw: String?): MembershipTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class ServerTier(val label: String) {
    STANDARD("Standard"),
    PRO("Pro"),
    ULTRA("Ultra");

    companion object {
        fun fromRaw(raw: String?): ServerTier =
            entries.firstOrNull { it.name == raw } ?: STANDARD
    }
}

enum class ServerStatus(val label: String) {
    ONLINE("Online"),
    MAINTENANCE("Maintenance"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String?): ServerStatus =
            entries.firstOrNull { it.name == raw } ?: OFFLINE
    }
}

enum class TicketStatus {
    WAITING,
    READY,
    CONNECTED,
    CANCELLED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): TicketStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class SessionStatus {
    ACTIVE,
    ENDED;

    companion object {
        fun fromRaw(raw: String?): SessionStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gamerTag: String = "Player",
    val membershipTier: String = MembershipTier.FREE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun tierEnum(): MembershipTier = MembershipTier.fromRaw(membershipTier)
}

@Keep
@IgnoreExtraProperties
data class CloudServer(
    @DocumentId val id: String = "",
    val name: String = "",
    val region: String = "US-West",
    val gpuModel: String = "NVIDIA RTX 4090",
    val tier: String = ServerTier.STANDARD.name,
    val status: String = ServerStatus.ONLINE.name,
    val maxCapacity: Long = 2L,
    val activeSessionsCount: Long = 0L,
    val avgSessionSeconds: Long = 90L,
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun tierEnum(): ServerTier = ServerTier.fromRaw(tier)
    fun statusEnum(): ServerStatus = ServerStatus.fromRaw(status)
    val availableSlots: Long
        get() = if (statusEnum() == ServerStatus.ONLINE) (maxCapacity - activeSessionsCount).coerceAtLeast(0L) else 0L
}

@Keep
@IgnoreExtraProperties
data class QueueTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gamerTag: String = "",
    val gameId: String = "",
    val gameTitle: String = "",
    val membershipTier: String = MembershipTier.FREE.name,
    val priorityWeight: Long = 10L,
    val status: String = TicketStatus.WAITING.name,
    val activeQueue: Boolean = true,
    val gracePeriodSeconds: Long = 60L,
    val allocatedServerId: String = "",
    val allocatedServerName: String = "",
    val sessionId: String = "",
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun tierEnum(): MembershipTier = MembershipTier.fromRaw(membershipTier)
    fun statusEnum(): TicketStatus = TicketStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class GamingSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gamerTag: String = "",
    val serverId: String = "",
    val serverName: String = "",
    val gameId: String = "",
    val gameTitle: String = "",
    val membershipTier: String = MembershipTier.FREE.name,
    val status: String = SessionStatus.ACTIVE.name,
    val maxDurationMinutes: Long = 30L,
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
) {
    fun tierEnum(): MembershipTier = MembershipTier.fromRaw(membershipTier)
    fun statusEnum(): SessionStatus = SessionStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class TierConfig(
    @DocumentId val id: String = "",
    val tierId: String = MembershipTier.FREE.name,
    val label: String = "Free",
    val priorityWeight: Long = 10L,
    val maxSessionMinutes: Long = 30L,
    val allowedServerTiers: String = "STANDARD",
    val description: String = "",
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun tierEnum(): MembershipTier = MembershipTier.fromRaw(tierId)
    fun parsedAllowedServerTiers(): Set<ServerTier> {
        val parsed = allowedServerTiers.split(",")
            .mapNotNull { token -> ServerTier.entries.firstOrNull { it.name == token.trim() } }
            .toSet()
        return parsed.ifEmpty { tierEnum().allowedServerTiers }
    }
}

@Keep
@IgnoreExtraProperties
data class QueueSystemConfig(
    @DocumentId val id: String = "",
    val gracePeriodSeconds: Long = 60L,
    val heartbeatIntervalSeconds: Long = 10L,
    val agingBoostPerMinute: Long = 5L,
    val autoAllocateEnabled: Boolean = true,
    val publicVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class GameCatalogItem(
    val id: String,
    val title: String,
    val genre: String,
    val subtitle: String,
    val recommendedGpu: String,
    @DrawableRes val coverRes: Int,
)

object GameCatalog {
    val games = listOf(
        GameCatalogItem(
            id = "cyber_drift_2099",
            title = "Cyber Drift 2099",
            genre = "Arcade Racing • Ray Traced",
            subtitle = "120 FPS Neon Rain Street Circuit",
            recommendedGpu = "RTX 4090 Cloud",
            coverRes = R.drawable.game_cyber_drift_1797177278927
        ),
        GameCatalogItem(
            id = "star_vanguard",
            title = "Star Vanguard: Orbital",
            genre = "Sci-Fi Co-op Shooter",
            subtitle = "Zero-Latency Crossplay Campaign",
            recommendedGpu = "L40S / RTX 4090",
            coverRes = R.drawable.game_star_vanguard_1797177277423
        ),
        GameCatalogItem(
            id = "aether_realm",
            title = "Aether Realm Chronicles",
            genre = "Dark Fantasy Action RPG",
            subtitle = "4K HDR Dynamic Aurora World",
            recommendedGpu = "RTX 4090 Ultra",
            coverRes = R.drawable.game_aether_realm_1797177278264
        )
    )

    fun findById(id: String): GameCatalogItem =
        games.firstOrNull { it.id == id } ?: games.first()
}

data class QueueProjection(
    val ticket: QueueTicket,
    val position: Int,
    val playersAhead: Int,
    val totalActiveWaiting: Int,
    val estimatedWaitSeconds: Long,
    val eligibleFreeSlots: Int,
    val eligibleTotalSlots: Int,
    val eligibleOnlineNodes: Int,
    val effectiveScore: Long,
    val isNextInLine: Boolean,
    val candidateServer: CloudServer?,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
