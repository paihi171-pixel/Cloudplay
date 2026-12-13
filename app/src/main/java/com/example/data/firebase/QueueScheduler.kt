package com.example.data.firebase

import com.example.data.model.CloudServer
import com.example.data.model.MembershipTier
import com.example.data.model.QueueProjection
import com.example.data.model.QueueSystemConfig
import com.example.data.model.QueueTicket
import com.example.data.model.ServerStatus
import com.example.data.model.ServerTier
import com.example.data.model.TicketStatus
import com.example.data.model.TierConfig
import kotlin.math.ceil

object QueueScheduler {

    fun allowedServerTiersFor(
        membershipTier: MembershipTier,
        tierConfigs: Map<MembershipTier, TierConfig>,
    ): Set<ServerTier> {
        return tierConfigs[membershipTier]?.parsedAllowedServerTiers()
            ?: membershipTier.allowedServerTiers
    }

    fun priorityWeightFor(
        membershipTier: MembershipTier,
        tierConfigs: Map<MembershipTier, TierConfig>,
    ): Long {
        return tierConfigs[membershipTier]?.priorityWeight ?: membershipTier.defaultWeight
    }

    fun maxSessionMinutesFor(
        membershipTier: MembershipTier,
        tierConfigs: Map<MembershipTier, TierConfig>,
    ): Long {
        return tierConfigs[membershipTier]?.maxSessionMinutes ?: membershipTier.defaultSessionMinutes
    }

    fun isTicketExpired(ticket: QueueTicket, nowMillis: Long): Boolean {
        if (ticket.statusEnum() != TicketStatus.WAITING) return false
        val heartbeatMillis = ticket.lastHeartbeatAt?.toDate()?.time
            ?: ticket.createdAt?.toDate()?.time
            ?: return false
        val graceMillis = ticket.gracePeriodSeconds.coerceAtLeast(15L) * 1000L
        return (nowMillis - heartbeatMillis) > graceMillis
    }

    fun computeEffectiveScore(
        ticket: QueueTicket,
        nowMillis: Long,
        agingBoostPerMinute: Long,
    ): Long {
        val createdMillis = ticket.createdAt?.toDate()?.time ?: nowMillis
        val waitMinutes = ((nowMillis - createdMillis).coerceAtLeast(0L)) / 60_000L
        val effectiveWeight = ticket.priorityWeight + (waitMinutes * agingBoostPerMinute)
        val createdSec = createdMillis / 1000L
        // Higher effectiveWeight wins; ties break by earlier createdAt (smaller createdSec)
        return (effectiveWeight * 1_000_000_000L) - createdSec
    }

    fun sortActiveWaitingTickets(
        tickets: List<QueueTicket>,
        nowMillis: Long,
        agingBoostPerMinute: Long,
        excludeUserId: String? = null,
    ): List<QueueTicket> {
        return tickets
            .filter { ticket ->
                val status = ticket.statusEnum()
                (status == TicketStatus.WAITING || status == TicketStatus.READY) &&
                    (!isTicketExpired(ticket, nowMillis) || ticket.userId == excludeUserId)
            }
            .sortedWith(
                compareByDescending<QueueTicket> {
                    computeEffectiveScore(it, nowMillis, agingBoostPerMinute)
                }.thenBy {
                    it.createdAt?.toDate()?.time ?: nowMillis
                }.thenBy {
                    it.id
                }
            )
    }

    fun findBestAvailableServer(
        membershipTier: MembershipTier,
        servers: List<CloudServer>,
        tierConfigs: Map<MembershipTier, TierConfig>,
    ): CloudServer? {
        val allowed = allowedServerTiersFor(membershipTier, tierConfigs)
        return servers
            .filter {
                it.statusEnum() == ServerStatus.ONLINE &&
                    it.tierEnum() in allowed &&
                    it.availableSlots > 0L
            }
            // Prefer tier-specific servers first so Ultra users keep Standard slots free when Ultra nodes exist
            .sortedWith(
                compareByDescending<CloudServer> { it.tierEnum() == ServerTier.ULTRA && membershipTier == MembershipTier.ULTRA }
                    .thenByDescending { it.tierEnum() == ServerTier.PRO && membershipTier == MembershipTier.PRO }
                    .thenByDescending { it.availableSlots }
                    .thenBy { it.name }
            )
            .firstOrNull()
    }

    fun projectTicket(
        myTicket: QueueTicket,
        allActiveTickets: List<QueueTicket>,
        servers: List<CloudServer>,
        tierConfigs: Map<MembershipTier, TierConfig>,
        systemConfig: QueueSystemConfig,
        nowMillis: Long,
    ): QueueProjection {
        val sortedQueue = sortActiveWaitingTickets(
            tickets = allActiveTickets,
            nowMillis = nowMillis,
            agingBoostPerMinute = systemConfig.agingBoostPerMinute,
            excludeUserId = myTicket.userId
        )
        val index = sortedQueue.indexOfFirst { it.id == myTicket.id }.let { if (it < 0) 0 else it }
        val position = index + 1
        val playersAhead = index

        val myTier = myTicket.tierEnum()
        val allowedTiers = allowedServerTiersFor(myTier, tierConfigs)
        val eligibleOnlineServers = servers.filter {
            it.statusEnum() == ServerStatus.ONLINE && it.tierEnum() in allowedTiers
        }
        val eligibleTotalSlots = eligibleOnlineServers.sumOf { it.maxCapacity.toInt() }
        val eligibleFreeSlots = eligibleOnlineServers.sumOf { it.availableSlots.toInt() }
        val candidateServer = findBestAvailableServer(myTier, servers, tierConfigs)

        val avgSessionSeconds = eligibleOnlineServers
            .map { it.avgSessionSeconds }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toLong()
            ?: 90L

        val estimatedWaitSeconds = when {
            myTicket.statusEnum() == TicketStatus.READY -> 0L
            eligibleOnlineServers.isEmpty() || eligibleTotalSlots == 0 -> -1L // No eligible servers online
            playersAhead == 0 && eligibleFreeSlots > 0 -> 0L
            else -> {
                // Real queue wait calculation based on server slot turnover rate
                val slotsCount = eligibleTotalSlots.coerceAtLeast(1)
                val wavesAhead = ceil((playersAhead + 1).toDouble() / slotsCount.toDouble()).toLong()
                val slotTurnoverSec = (avgSessionSeconds / slotsCount.coerceAtMost(4)).coerceAtLeast(12L)
                (wavesAhead * slotTurnoverSec).coerceAtLeast(5L)
            }
        }

        return QueueProjection(
            ticket = myTicket,
            position = position,
            playersAhead = playersAhead,
            totalActiveWaiting = sortedQueue.size,
            estimatedWaitSeconds = estimatedWaitSeconds,
            eligibleFreeSlots = eligibleFreeSlots,
            eligibleTotalSlots = eligibleTotalSlots,
            eligibleOnlineNodes = eligibleOnlineServers.size,
            effectiveScore = computeEffectiveScore(myTicket, nowMillis, systemConfig.agingBoostPerMinute),
            isNextInLine = playersAhead == 0,
            candidateServer = candidateServer
        )
    }

    fun formatWaitDuration(seconds: Long): String {
        if (seconds < 0L) return "--:--"
        val mins = seconds / 60L
        val secs = seconds % 60L
        return "%02d:%02d".format(mins, secs)
    }
}
