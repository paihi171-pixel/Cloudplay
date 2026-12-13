package com.example.ui.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.QueueScheduler
import com.example.data.model.CloudServer
import com.example.data.model.GameCatalogItem
import com.example.data.model.GamingSession
import com.example.data.model.MembershipTier
import com.example.data.model.QueueProjection
import com.example.data.model.QueueSystemConfig
import com.example.data.model.QueueTicket
import com.example.data.model.ServerStatus
import com.example.data.model.ServerTier
import com.example.data.model.SessionStatus
import com.example.data.model.TicketStatus
import com.example.data.model.TierConfig
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.CloudPlayRepository
import com.example.data.repository.PlayOutcome
import com.example.notifications.QueueNotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminDashboardSnapshot(
    val allServers: List<CloudServer> = emptyList(),
    val waitingQueue: List<QueueTicket> = emptyList(),
    val activeSessions: List<GamingSession> = emptyList(),
    val tierConfigs: Map<MembershipTier, TierConfig> = emptyMap(),
    val systemConfig: QueueSystemConfig = QueueSystemConfig(),
    val totalSlots: Int = 0,
    val usedSlots: Int = 0,
    val freeSlots: Int = 0,
    val averageWaitSeconds: Long = 0L,
    val nowMillis: Long = System.currentTimeMillis(),
)

data class CloudPlayDashboardData(
    val userProfile: UserProfile = UserProfile(),
    val servers: List<CloudServer> = emptyList(),
    val activeQueueTickets: List<QueueTicket> = emptyList(),
    val myQueueTickets: List<QueueTicket> = emptyList(),
    val myActiveSession: GamingSession? = null,
    val activeProjection: QueueProjection? = null,
    val tierConfigs: Map<MembershipTier, TierConfig> = emptyMap(),
    val systemConfig: QueueSystemConfig = QueueSystemConfig(),
    val isAdmin: Boolean = false,
    val isNetworkConnected: Boolean = true,
    val isRecoveringConnection: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
    val adminSnapshot: AdminDashboardSnapshot? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CloudPlayViewModel(
    private val repository: CloudPlayRepository,
    private val notificationHelper: QueueNotificationHelper,
    private val appContext: Context,
    private val currentUserId: String,
    private val displayNameHint: String?,
) : ViewModel() {

    private val _isNetworkConnected = MutableStateFlow(checkCurrentNetwork())
    private val _isRecoveringConnection = MutableStateFlow(false)
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isLaunchingPlay = MutableStateFlow(false)
    val isLaunchingPlay: StateFlow<Boolean> = _isLaunchingPlay.asStateFlow()

    private var notifiedNextTicketId: String? = null
    private var notifiedReadyTicketId: String? = null
    private var inFlightPromotionTicketId: String? = null
    private var hasAttemptedAdminSeed = false

    private val tickerFlow: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    private fun <T> Flow<T>.unwrapFirestoreError(fallbackErrorLabel: String): Flow<Result<T>> =
        map<T, Result<T>> { Result.success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackErrorLabel, rootError)
                emit(Result.failure(rootError))
            }

    private val isAdminFlow: Flow<Boolean> = repository.observeIsAdmin(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val baseDataFlow = combine(
        repository.observeUserProfile(currentUserId).unwrapFirestoreError("Failed to observe profile"),
        repository.observeServers(currentUserId).unwrapFirestoreError("Failed to observe servers"),
        repository.observeActiveQueueTickets(currentUserId).unwrapFirestoreError("Failed to observe queue"),
        repository.observeMyQueueTickets(currentUserId).unwrapFirestoreError("Failed to observe user tickets"),
        repository.observeMySessions(currentUserId).unwrapFirestoreError("Failed to observe user sessions"),
    ) { profileRes, serversRes, queueRes, myTicketsRes, mySessionsRes ->
        val firstFailure = listOf(profileRes, serversRes, queueRes, myTicketsRes, mySessionsRes)
            .firstOrNull { it.isFailure }
            ?.exceptionOrNull()
        if (firstFailure != null) {
            Result.failure(firstFailure)
        } else {
            Result.success(
                BaseClusterBundle(
                    profile = profileRes.getOrNull() ?: UserProfile(userId = currentUserId, gamerTag = displayNameHint ?: "CloudGamer"),
                    servers = serversRes.getOrNull().orEmpty(),
                    activeTickets = queueRes.getOrNull().orEmpty(),
                    myTickets = myTicketsRes.getOrNull().orEmpty(),
                    mySessions = mySessionsRes.getOrNull().orEmpty()
                )
            )
        }
    }

    private val configAndAdminFlow = combine(
        repository.observeTierConfigs(currentUserId).unwrapFirestoreError("Failed to observe tier configs"),
        repository.observeSystemConfig(currentUserId).unwrapFirestoreError("Failed to observe system config"),
        isAdminFlow,
        isAdminFlow.flatMapLatest { admin ->
            if (!admin) {
                flowOf(Result.success(emptyList<QueueTicket>() to emptyList<GamingSession>()))
            } else {
                combine(
                    repository.observeAllQueueTicketsForAdmin(currentUserId).unwrapFirestoreError("Admin queue read failed"),
                    repository.observeAllSessionsForAdmin(currentUserId).unwrapFirestoreError("Admin sessions read failed")
                ) { ticketsRes, sessionsRes ->
                    val err = ticketsRes.exceptionOrNull() ?: sessionsRes.exceptionOrNull()
                    if (err != null) Result.failure(err)
                    else Result.success(ticketsRes.getOrNull().orEmpty() to sessionsRes.getOrNull().orEmpty())
                }
            }
        }
    ) { tiersRes, sysRes, isAdmin, adminDataRes ->
        val err = tiersRes.exceptionOrNull() ?: sysRes.exceptionOrNull() ?: adminDataRes.exceptionOrNull()
        if (err != null) {
            Result.failure(err)
        } else {
            Result.success(
                ConfigBundle(
                    tierConfigs = tiersRes.getOrNull().orEmpty(),
                    systemConfig = sysRes.getOrNull() ?: QueueSystemConfig(),
                    isAdmin = isAdmin,
                    adminTickets = adminDataRes.getOrNull()?.first.orEmpty(),
                    adminSessions = adminDataRes.getOrNull()?.second.orEmpty()
                )
            )
        }
    }

    val uiState: StateFlow<UiState<CloudPlayDashboardData>> = combine(
        baseDataFlow,
        configAndAdminFlow,
        _isNetworkConnected,
        _isRecoveringConnection,
        tickerFlow
    ) { baseRes, cfgRes, isConnected, isRecovering, nowMillis ->
        val error = baseRes.exceptionOrNull() ?: cfgRes.exceptionOrNull()
        if (error != null) {
            UiState.Error(error.message ?: "Failed to sync with CloudPlay backend")
        } else {
            val base = baseRes.getOrThrow()
            val cfg = cfgRes.getOrThrow()

            val activeSession = base.mySessions
                .filter { it.statusEnum() == SessionStatus.ACTIVE }
                .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }

            val myActiveTicket = base.myTickets
                .filter {
                    val s = it.statusEnum()
                    s == TicketStatus.WAITING || s == TicketStatus.READY
                }
                .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }

            val mergedQueue = (base.activeTickets + listOfNotNull(myActiveTicket))
                .associateBy { it.id }
                .values
                .toList()

            val projection = if (activeSession == null && myActiveTicket != null) {
                QueueScheduler.projectTicket(
                    myTicket = myActiveTicket,
                    allActiveTickets = mergedQueue,
                    servers = base.servers,
                    tierConfigs = cfg.tierConfigs,
                    systemConfig = cfg.systemConfig,
                    nowMillis = nowMillis
                )
            } else {
                null
            }

            val adminSnapshot = if (cfg.isAdmin) {
                val waitingSorted = QueueScheduler.sortActiveWaitingTickets(
                    tickets = cfg.adminTickets,
                    nowMillis = nowMillis,
                    agingBoostPerMinute = cfg.systemConfig.agingBoostPerMinute
                )
                val activeSessions = cfg.adminSessions
                    .filter { it.statusEnum() == SessionStatus.ACTIVE }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

                val onlineServers = base.servers.filter { it.statusEnum() == ServerStatus.ONLINE }
                val totalSlots = onlineServers.sumOf { it.maxCapacity.toInt() }
                val usedSlots = onlineServers.sumOf { it.activeSessionsCount.toInt() }
                val freeSlots = onlineServers.sumOf { it.availableSlots.toInt() }

                val waitDurations = waitingSorted.map { ticket ->
                    val created = ticket.createdAt?.toDate()?.time ?: nowMillis
                    ((nowMillis - created).coerceAtLeast(0L)) / 1000L
                }
                val avgWait = if (waitDurations.isNotEmpty()) waitDurations.average().toLong() else 0L

                AdminDashboardSnapshot(
                    allServers = base.servers,
                    waitingQueue = waitingSorted,
                    activeSessions = activeSessions,
                    tierConfigs = cfg.tierConfigs,
                    systemConfig = cfg.systemConfig,
                    totalSlots = totalSlots,
                    usedSlots = usedSlots,
                    freeSlots = freeSlots,
                    averageWaitSeconds = avgWait,
                    nowMillis = nowMillis
                )
            } else {
                null
            }

            UiState.Success(
                CloudPlayDashboardData(
                    userProfile = base.profile,
                    servers = base.servers,
                    activeQueueTickets = mergedQueue,
                    myQueueTickets = base.myTickets,
                    myActiveSession = activeSession,
                    activeProjection = projection,
                    tierConfigs = cfg.tierConfigs,
                    systemConfig = cfg.systemConfig,
                    isAdmin = cfg.isAdmin,
                    isNetworkConnected = isConnected,
                    isRecoveringConnection = isRecovering,
                    nowMillis = nowMillis,
                    adminSnapshot = adminSnapshot
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, displayNameHint)
            checkSavedTicketRecovery()
        }
        registerNetworkMonitor()
        startAutomationLoops()
    }

    private fun checkCurrentNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkMonitor() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasDisconnected = !_isNetworkConnected.value
                _isNetworkConnected.value = true
                if (wasDisconnected) {
                    viewModelScope.launch {
                        recoverQueueAfterReconnect()
                    }
                }
            }

            override fun onLost(network: Network) {
                _isNetworkConnected.value = checkCurrentNetwork()
            }
        }
        networkCallback = callback
        try {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register network callback", e)
        }
    }

    private suspend fun checkSavedTicketRecovery() {
        val savedId = repository.getSavedTicketId() ?: return
        val state = uiState.value as? UiState.Success ?: return
        val matched = state.data.myQueueTickets.firstOrNull { it.id == savedId }
        if (matched != null && matched.statusEnum() == TicketStatus.EXPIRED) {
            _actionMessage.value = "Queue spot expired after grace period while offline. Tap PLAY to re-queue."
            repository.saveActiveTicketId(null)
        }
    }

    private suspend fun recoverQueueAfterReconnect() {
        val state = uiState.value as? UiState.Success ?: return
        val ticket = state.data.activeProjection?.ticket
        if (ticket != null) {
            _isRecoveringConnection.value = true
            repository.sendQueueHeartbeat(ticket.id)
                .onSuccess {
                    _actionMessage.value = "Connection restored — recovered queue position #${state.data.activeProjection.position}."
                }
            delay(1500L)
            _isRecoveringConnection.value = false
        }
    }

    private fun startAutomationLoops() {
        // Loop 1: Observe projection & auto-connect / notify / seed admin cluster
        viewModelScope.launch {
            uiState.collect { state ->
                val data = (state as? UiState.Success)?.data ?: return@collect

                if (data.isAdmin && data.servers.isEmpty() && !hasAttemptedAdminSeed) {
                    hasAttemptedAdminSeed = true
                    repository.seedClusterDefaults()
                }

                val projection = data.activeProjection
                if (projection != null) {
                    val ticket = projection.ticket
                    // Notify when next in line
                    if (projection.isNextInLine && notifiedNextTicketId != ticket.id) {
                        notifiedNextTicketId = ticket.id
                        notificationHelper.notifyNextInLine(
                            gameTitle = ticket.gameTitle,
                            tierLabel = ticket.tierEnum().displayName
                        )
                    }
                    // Auto-connect when turn arrives and server slot is open
                    val candidate = projection.candidateServer
                    if (data.isNetworkConnected &&
                        data.systemConfig.autoAllocateEnabled &&
                        projection.isNextInLine &&
                        candidate != null &&
                        inFlightPromotionTicketId != ticket.id
                    ) {
                        inFlightPromotionTicketId = ticket.id
                        repository.tryPromoteAndConnect(ticket, candidate, data.tierConfigs)
                            .onSuccess { session ->
                                if (notifiedReadyTicketId != ticket.id) {
                                    notifiedReadyTicketId = ticket.id
                                    notificationHelper.notifyServerReady(
                                        gameTitle = session.gameTitle,
                                        serverName = session.serverName
                                    )
                                }
                            }
                            .onFailure {
                                inFlightPromotionTicketId = null
                            }
                    }
                } else {
                    inFlightPromotionTicketId = null
                }
            }
        }

        // Loop 2: Heartbeat & Grace-Period Expired Ticket Cleanup
        viewModelScope.launch {
            while (true) {
                val state = uiState.value as? UiState.Success
                val intervalMs = (state?.data?.systemConfig?.heartbeatIntervalSeconds ?: 10L)
                    .coerceIn(5L, 60L) * 1000L

                if (state != null && state.data.isNetworkConnected) {
                    val data = state.data
                    data.activeProjection?.ticket?.let { ticket ->
                        repository.sendQueueHeartbeat(ticket.id)
                    }
                    data.myActiveSession?.let { session ->
                        repository.sendSessionHeartbeat(session.id)
                    }
                    // Evict any ghost disconnected users past grace period
                    val now = System.currentTimeMillis()
                    data.activeQueueTickets
                        .filter { QueueScheduler.isTicketExpired(it, now) }
                        .take(3)
                        .forEach { expired ->
                            repository.expireDisconnectedTicket(expired.id)
                        }
                }
                delay(intervalMs)
            }
        }
    }

    fun pressPlay(game: GameCatalogItem) {
        val data = (uiState.value as? UiState.Success)?.data ?: return
        if (_isLaunchingPlay.value) return
        if (data.myActiveSession != null) {
            _actionMessage.value = "You already have an active stream session running."
            return
        }
        if (data.activeProjection != null) {
            _actionMessage.value = "You are already queued at position #${data.activeProjection.position}."
            return
        }

        viewModelScope.launch {
            _isLaunchingPlay.value = true
            repository.pressPlay(
                game = game,
                userProfile = data.userProfile,
                servers = data.servers,
                activeQueueTickets = data.activeQueueTickets,
                tierConfigs = data.tierConfigs,
                systemConfig = data.systemConfig
            ).onSuccess { outcome ->
                when (outcome) {
                    is PlayOutcome.SessionStarted -> {
                        notificationHelper.notifyServerReady(
                            gameTitle = outcome.session.gameTitle,
                            serverName = outcome.session.serverName
                        )
                        _actionMessage.value = "Connected immediately to ${outcome.session.serverName}!"
                    }
                    is PlayOutcome.Enqueued -> {
                        _actionMessage.value = "Servers busy — joined priority queue (${outcome.ticket.tierEnum().displayName})."
                    }
                }
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Unable to start cloud session."
            }
            _isLaunchingPlay.value = false
        }
    }

    fun cancelQueue(ticketId: String) {
        viewModelScope.launch {
            repository.cancelQueue(ticketId)
                .onSuccess { _actionMessage.value = "Left the queue." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to cancel queue." }
        }
    }

    fun endActiveSession(session: GamingSession) {
        viewModelScope.launch {
            repository.endSession(session)
                .onSuccess { _actionMessage.value = "Stream ended & GPU slot released." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to end session." }
        }
    }

    fun switchMembershipTier(tier: MembershipTier) {
        viewModelScope.launch {
            repository.updateMembershipTier(currentUserId, tier)
                .onSuccess { _actionMessage.value = "Switched plan to CloudPlay ${tier.displayName}." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to switch membership tier." }
        }
    }

    // --- ADMIN ACTIONS ---

    fun seedClusterDefaults() {
        viewModelScope.launch {
            repository.seedClusterDefaults()
                .onSuccess { _actionMessage.value = "Initialized GPU cluster & priority configs." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to initialize cluster." }
        }
    }

    fun addServer(name: String, region: String, gpuModel: String, tier: ServerTier, maxCapacity: Long) {
        viewModelScope.launch {
            repository.addServer(name, region, gpuModel, tier, maxCapacity)
                .onSuccess { _actionMessage.value = "Added GPU node $name." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to add server." }
        }
    }

    fun updateServerCapacityAndStatus(server: CloudServer, newCapacity: Long, newStatus: ServerStatus) {
        viewModelScope.launch {
            repository.updateServerCapacityAndStatus(server, newCapacity, newStatus)
                .onFailure { _actionMessage.value = it.message ?: "Failed to update server." }
        }
    }

    fun deleteServer(server: CloudServer) {
        viewModelScope.launch {
            repository.deleteServer(server.id)
                .onSuccess { _actionMessage.value = "Removed node ${server.name}." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to remove server." }
        }
    }

    fun updateTierConfig(tier: MembershipTier, weight: Long, maxMinutes: Long) {
        viewModelScope.launch {
            repository.updateTierConfig(tier, weight, maxMinutes)
                .onSuccess { _actionMessage.value = "Updated ${tier.displayName} priority policy." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to update tier config." }
        }
    }

    fun updateSystemConfig(gracePeriodSeconds: Long, agingBoostPerMinute: Long) {
        viewModelScope.launch {
            repository.updateSystemConfig(gracePeriodSeconds, agingBoostPerMinute)
                .onSuccess { _actionMessage.value = "Updated grace period & aging fairness." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to update queue config." }
        }
    }

    fun adminTerminateSession(session: GamingSession) {
        viewModelScope.launch {
            repository.endSession(session)
                .onSuccess { _actionMessage.value = "Terminated ${session.gamerTag}'s session; GPU slot freed." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to terminate session." }
        }
    }

    fun adminEvictTicket(ticketId: String) {
        viewModelScope.launch {
            repository.adminEvictTicket(ticketId)
                .onSuccess { _actionMessage.value = "Removed player from queue." }
                .onFailure { _actionMessage.value = it.message ?: "Failed to evict ticket." }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb ->
            try {
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
    }

    private data class BaseClusterBundle(
        val profile: UserProfile,
        val servers: List<CloudServer>,
        val activeTickets: List<QueueTicket>,
        val myTickets: List<QueueTicket>,
        val mySessions: List<GamingSession>,
    )

    private data class ConfigBundle(
        val tierConfigs: Map<MembershipTier, TierConfig>,
        val systemConfig: QueueSystemConfig,
        val isAdmin: Boolean,
        val adminTickets: List<QueueTicket>,
        val adminSessions: List<GamingSession>,
    )

    private companion object {
        const val TAG = "CloudPlayVM"
    }
}
