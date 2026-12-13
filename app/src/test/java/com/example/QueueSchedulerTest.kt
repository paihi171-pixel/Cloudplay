package com.example

import com.example.data.firebase.QueueScheduler
import com.example.data.model.CloudServer
import com.example.data.model.MembershipTier
import com.example.data.model.QueueSystemConfig
import com.example.data.model.QueueTicket
import com.example.data.model.ServerStatus
import com.example.data.model.ServerTier
import com.example.data.model.TicketStatus
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class QueueSchedulerTest {

    @Test
    fun prioritySorting_placesUltraAheadOfProAndFree() {
        val now = 1_700_000_000_000L
        val freeTicket = QueueTicket(
            id = "t_free",
            userId = "u1",
            membershipTier = MembershipTier.FREE.name,
            priorityWeight = 10L,
            status = TicketStatus.WAITING.name,
            activeQueue = true,
            lastHeartbeatAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now - 20_000L))
        )
        val proTicket = QueueTicket(
            id = "t_pro",
            userId = "u2",
            membershipTier = MembershipTier.PRO.name,
            priorityWeight = 50L,
            status = TicketStatus.WAITING.name,
            activeQueue = true,
            lastHeartbeatAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now - 10_000L))
        )
        val ultraTicket = QueueTicket(
            id = "t_ultra",
            userId = "u3",
            membershipTier = MembershipTier.ULTRA.name,
            priorityWeight = 100L,
            status = TicketStatus.WAITING.name,
            activeQueue = true,
            lastHeartbeatAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now - 1_000L))
        )

        val sorted = QueueScheduler.sortActiveWaitingTickets(
            tickets = listOf(freeTicket, proTicket, ultraTicket),
            nowMillis = now,
            agingBoostPerMinute = 5L
        )
        assertEquals(listOf("t_ultra", "t_pro", "t_free"), sorted.map { it.id })
    }

    @Test
    fun gracePeriodExpiry_filtersOutDisconnectedUsers() {
        val now = 1_700_000_000_000L
        val staleTicket = QueueTicket(
            id = "t_stale",
            userId = "u_stale",
            membershipTier = MembershipTier.ULTRA.name,
            priorityWeight = 100L,
            status = TicketStatus.WAITING.name,
            gracePeriodSeconds = 60L,
            lastHeartbeatAt = Timestamp(Date(now - 90_000L)),
            createdAt = Timestamp(Date(now - 120_000L))
        )
        val freshTicket = QueueTicket(
            id = "t_fresh",
            userId = "u_fresh",
            membershipTier = MembershipTier.FREE.name,
            priorityWeight = 10L,
            status = TicketStatus.WAITING.name,
            gracePeriodSeconds = 60L,
            lastHeartbeatAt = Timestamp(Date(now - 15_000L)),
            createdAt = Timestamp(Date(now - 30_000L))
        )

        assertTrue(QueueScheduler.isTicketExpired(staleTicket, now))
        assertFalse(QueueScheduler.isTicketExpired(freshTicket, now))

        val sorted = QueueScheduler.sortActiveWaitingTickets(
            tickets = listOf(staleTicket, freshTicket),
            nowMillis = now,
            agingBoostPerMinute = 5L
        )
        assertEquals(listOf("t_fresh"), sorted.map { it.id })
    }

    @Test
    fun serverTierEligibility_restrictsFreeToStandardAndAllowsUltraEverywhere() {
        val ultraServer = CloudServer(
            id = "srv_ultra",
            name = "ULTRA-01",
            tier = ServerTier.ULTRA.name,
            status = ServerStatus.ONLINE.name,
            maxCapacity = 2L,
            activeSessionsCount = 0L
        )
        val stdServer = CloudServer(
            id = "srv_std",
            name = "STD-01",
            tier = ServerTier.STANDARD.name,
            status = ServerStatus.ONLINE.name,
            maxCapacity = 2L,
            activeSessionsCount = 2L // full
        )

        assertNull(QueueScheduler.findBestAvailableServer(MembershipTier.FREE, listOf(ultraServer, stdServer), emptyMap()))
        val pickedForUltra = QueueScheduler.findBestAvailableServer(MembershipTier.ULTRA, listOf(ultraServer, stdServer), emptyMap())
        assertNotNull(pickedForUltra)
        assertEquals("srv_ultra", pickedForUltra?.id)
    }

    @Test
    fun projection_computesRealWaitTimeAndPositionFromBusyServers() {
        val now = 1_700_000_000_000L
        val myTicket = QueueTicket(
            id = "t_me",
            userId = "u_me",
            membershipTier = MembershipTier.FREE.name,
            priorityWeight = 10L,
            status = TicketStatus.WAITING.name,
            lastHeartbeatAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now))
        )
        val aheadTicket = QueueTicket(
            id = "t_ahead",
            userId = "u_other",
            membershipTier = MembershipTier.PRO.name,
            priorityWeight = 50L,
            status = TicketStatus.WAITING.name,
            lastHeartbeatAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now - 5_000L))
        )
        val fullStdServer = CloudServer(
            id = "srv_std",
            name = "STD-01",
            tier = ServerTier.STANDARD.name,
            status = ServerStatus.ONLINE.name,
            maxCapacity = 2L,
            activeSessionsCount = 2L,
            avgSessionSeconds = 60L
        )

        val projection = QueueScheduler.projectTicket(
            myTicket = myTicket,
            allActiveTickets = listOf(myTicket, aheadTicket),
            servers = listOf(fullStdServer),
            tierConfigs = emptyMap(),
            systemConfig = QueueSystemConfig(),
            nowMillis = now
        )
        assertEquals(2, projection.position)
        assertEquals(1, projection.playersAhead)
        assertEquals(0, projection.eligibleFreeSlots)
        assertTrue(projection.estimatedWaitSeconds >= 5L)
    }
}
