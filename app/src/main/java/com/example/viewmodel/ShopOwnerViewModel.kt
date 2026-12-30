package com.example.viewmodel

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.B2bWalletEntity
import com.example.data.CashSaleEntity
import com.example.data.ExpenseEntity
import com.example.data.OrderEntity
import com.example.data.OrderMessageEntity
import com.example.data.PlatformConfigEntity
import com.example.data.PrintEasyRepository
import com.example.data.PrintPresetEntity
import com.example.data.ShopEntity
import com.example.data.StaffModeStore
import com.example.data.SupplyItemEntity
import com.example.domain.CleanupResult
import com.example.domain.DeliveryMethod
import com.example.domain.DocumentAnalyzer
import com.example.domain.FileCleanupManager
import com.example.domain.FinishingSelection
import com.example.domain.OrderNotifier
import com.example.domain.OrderStatus
import com.example.domain.UrgencyTier
import com.example.firebase.AnnouncementDto
import com.example.firebase.CustomerPrintAiEngine
import com.example.firebase.FirestoreSyncRepository
import com.example.firebase.FounderAnalystAiEngine
import com.example.firebase.OwnerOpsAiEngine
import com.example.firebase.PlatformCloudConfigDto
import com.example.firebase.PlatformCloudRepository
import com.example.firebase.ShopAiAssistant
import com.example.firebase.SubscriptionRequestDto
import com.example.server.LocalHttpServer
import com.example.server.LocalServerService
import com.example.server.NetworkAddress
import com.example.server.NetworkUtils
import com.example.server.ServerController
import com.example.server.ServerRuntimeState
import com.example.server.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ShopTab(val label: String) {
    ORDERS("Orders"),
    FILES("Files"),
    COUNTER("Counter"),
    FINANCE("Finance"),
    SHOP("My Shop"),
}

enum class LogFilter {
    ALL,
    MESSAGES,
}

@Immutable
data class PrintEasyUiState(
    val runtime: ServerRuntimeState = ServerRuntimeState(),
    val portInput: String = ServerRuntimeState.DEFAULT_PORT.toString(),
    val portError: String? = null,
    val addresses: List<NetworkAddress> = emptyList(),
    val primaryAddress: NetworkAddress? = null,
    val uptimeText: String = "0s",
    val selectedLogFilter: LogFilter = LogFilter.ALL,
) {
    val activePort: Int
        get() = if (runtime.status == ServerStatus.ONLINE || runtime.status == ServerStatus.STARTING) {
            runtime.port
        } else {
            portInput.toIntOrNull()?.takeIf { it in ServerRuntimeState.MIN_PORT..ServerRuntimeState.MAX_PORT }
                ?: runtime.port
        }

    val serverUrl: String
        get() = "http://${primaryAddress?.ip ?: "127.0.0.1"}:$activePort"

    val hasLanAddress: Boolean
        get() = primaryAddress != null
}

@Immutable
data class ShopOwnerState(
    val loaded: Boolean = false,
    val server: ServerRuntimeState = ServerRuntimeState(),
    val portInput: String = ServerRuntimeState.DEFAULT_PORT.toString(),
    val portError: String? = null,
    val addresses: List<NetworkAddress> = emptyList(),
    val primaryAddress: NetworkAddress? = null,
    val uptimeText: String = "0s",
    val selectedLogFilter: LogFilter = LogFilter.ALL,
    val shop: ShopEntity? = null,
    val orders: List<OrderEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val cashSales: List<CashSaleEntity> = emptyList(),
    val platformConfig: PlatformConfigEntity = PlatformConfigEntity(),
    val messageCounts: Map<String, Int> = emptyMap(),
    val supplies: List<SupplyItemEntity> = emptyList(),
    val b2bWallets: List<B2bWalletEntity> = emptyList(),
    val printPresets: List<PrintPresetEntity> = emptyList(),
    val cloudConfig: PlatformCloudConfigDto = PlatformCloudConfigDto(),
    val announcements: List<AnnouncementDto> = emptyList(),
    val mySubRequests: List<SubscriptionRequestDto> = emptyList(),
    val staffModeLocked: Boolean = false,
) {
    val activePort: Int
        get() = if (server.status == ServerStatus.ONLINE || server.status == ServerStatus.STARTING) {
            server.port
        } else {
            portInput.toIntOrNull()?.takeIf { it in ServerRuntimeState.MIN_PORT..ServerRuntimeState.MAX_PORT }
                ?: server.port
        }

    val serverUrl: String
        get() = "http://${primaryAddress?.ip ?: "127.0.0.1"}:$activePort"

    val counterUrl: String
        get() = "$serverUrl/counter"

    val posterUrl: String
        get() = "$serverUrl/poster"

    val hasLanAddress: Boolean
        get() = primaryAddress != null
}

class ShopOwnerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PrintEasyRepository.getInstance(application)
    private val cloudSync = FirestoreSyncRepository(application)
    val platformCloud = PlatformCloudRepository(application)
    val aiAssistant = ShopAiAssistant()
    val customerAi = CustomerPrintAiEngine()
    val ownerAi = OwnerOpsAiEngine()
    val founderAi = FounderAnalystAiEngine()

    private val _portInput = MutableStateFlow(ServerRuntimeState.DEFAULT_PORT.toString())
    private val _portError = MutableStateFlow<String?>(null)
    private val _addresses = MutableStateFlow<List<NetworkAddress>>(emptyList())
    private val _uptimeText = MutableStateFlow("0s")
    private val _logFilter = MutableStateFlow(LogFilter.ALL)
    private val _loaded = MutableStateFlow(false)
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()
    private val _lastSyncStatus = MutableStateFlow<String?>(null)
    val lastSyncStatus: StateFlow<String?> = _lastSyncStatus.asStateFlow()
    private val _cloudConfig = MutableStateFlow(PlatformCloudConfigDto())
    private val _announcements = MutableStateFlow<List<AnnouncementDto>>(emptyList())
    private val _mySubRequests = MutableStateFlow<List<SubscriptionRequestDto>>(emptyList())
    private val _staffModeLocked = MutableStateFlow(StaffModeStore.isStaffModeLocked(application))

    private val _state = MutableStateFlow(ShopOwnerState())
    val state: StateFlow<ShopOwnerState> = _state.asStateFlow()

    private var remoteOrdersReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var observedRemoteShopId: String? = null
    private var lastPublishedLanUrl: String? = null
    private val seenOrderIds = mutableSetOf<String>()
    private var initialOrdersSeeded = false

    private val connectivityManager: ConnectivityManager? =
        application.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshAddresses()
        override fun onLost(network: Network) = refreshAddresses()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            refreshAddresses()
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
            _loaded.value = true
        }
        refreshAddresses()
        registerNetworkCallback()

        viewModelScope.launch {
            val serverFlow = combine(
                ServerController.state,
                _portInput,
                _portError,
                _addresses,
                _uptimeText,
            ) { server, portInput, portError, addresses, uptime ->
                arrayOf(server, portInput, portError, addresses, uptime)
            }

            val dataFlow = combine(
                repository.shops,
                repository.orders,
                repository.expenses,
                repository.cashSales,
                repository.platformConfig,
            ) { shops, orders, expenses, cashSales, cfg ->
                arrayOf(shops, orders, expenses, cashSales, cfg)
            }

            val opsFlow = combine(
                repository.supplies,
                repository.b2bWallets,
                repository.printPresets,
                _cloudConfig,
                combine(_announcements, _mySubRequests, _staffModeLocked) { a, r, locked -> Triple(a, r, locked) },
            ) { supplies, wallets, presets, cloudCfg, extras ->
                arrayOf(supplies, wallets, presets, cloudCfg, extras)
            }

            combine(serverFlow, dataFlow, _logFilter, _loaded, combine(repository.messageCounts, opsFlow) { mc, ops -> mc to ops }) { s, d, filter, loaded, tail ->
                @Suppress("UNCHECKED_CAST")
                val addresses = s[3] as List<NetworkAddress>
                @Suppress("UNCHECKED_CAST")
                val shops = d[0] as List<ShopEntity>
                val msgCounts = tail.first
                val ops = tail.second
                @Suppress("UNCHECKED_CAST")
                val extras = ops[4] as Triple<List<AnnouncementDto>, List<SubscriptionRequestDto>, Boolean>
                @Suppress("UNCHECKED_CAST")
                ShopOwnerState(
                    loaded = loaded,
                    server = s[0] as ServerRuntimeState,
                    portInput = s[1] as String,
                    portError = s[2] as String?,
                    addresses = addresses,
                    primaryAddress = NetworkUtils.getPrimaryLanAddress(addresses),
                    uptimeText = s[4] as String,
                    selectedLogFilter = filter,
                    shop = shops.firstOrNull { it.isHostShop } ?: shops.firstOrNull(),
                    orders = d[1] as List<OrderEntity>,
                    expenses = d[2] as List<ExpenseEntity>,
                    cashSales = d[3] as List<CashSaleEntity>,
                    platformConfig = d[4] as PlatformConfigEntity,
                    messageCounts = msgCounts,
                    supplies = ops[0] as List<SupplyItemEntity>,
                    b2bWallets = ops[1] as List<B2bWalletEntity>,
                    printPresets = ops[2] as List<PrintPresetEntity>,
                    cloudConfig = ops[3] as PlatformCloudConfigDto,
                    announcements = extras.first,
                    mySubRequests = extras.second,
                    staffModeLocked = extras.third,
                )
            }.collect { nextState ->
                _state.value = nextState
                if (!initialOrdersSeeded && nextState.loaded) {
                    seenOrderIds.addAll(nextState.orders.map { it.id })
                    initialOrdersSeeded = true
                } else if (initialOrdersSeeded) {
                    val fresh = nextState.orders.filter { it.id !in seenOrderIds && it.status == "requested" }
                    fresh.forEach { ord ->
                        seenOrderIds.add(ord.id)
                        if (ord.source == "lan" || ord.source == "online") {
                            OrderNotifier.notifyNewOrder(
                                context = getApplication(),
                                pickupCode = ord.pickupCode,
                                fileName = ord.fileName,
                                sourceLabel = if (ord.source == "lan") "Shop Wi-Fi" else "Online",
                            )
                        }
                    }
                    seenOrderIds.addAll(nextState.orders.map { it.id })
                }
                val hostId = nextState.shop?.takeIf { it.onboardingCompleted }?.id
                val publicKey = hostId?.let { cloudSync.publicShopIdForOwner(it) }
                if (!publicKey.isNullOrBlank() && publicKey != observedRemoteShopId) {
                    remoteOrdersReg?.remove()
                    observedRemoteShopId = publicKey
                    remoteOrdersReg = cloudSync.listenRemoteOrders(publicKey) { incoming ->
                        viewModelScope.launch(Dispatchers.IO) {
                            incoming.forEach { repository.importRemoteOrderIfNew(it) }
                        }
                    }
                }
            }
        }

        refreshCloudPlatformData()

        viewModelScope.launch {
            while (true) {
                val startedAt = ServerController.state.value.startedAtMillis
                if (startedAt != null && ServerController.state.value.status == ServerStatus.ONLINE) {
                    val elapsed = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
                    _uptimeText.value = LocalHttpServer.formatUptime(elapsed)
                } else {
                    _uptimeText.value = "0s"
                }
                delay(1_000L)
            }
        }
    }

    fun observeMessages(orderId: String): Flow<List<OrderMessageEntity>> =
        repository.observeMessages(orderId)

    // --- LAN Server ---
    fun onPortInputChanged(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(5)
        _portInput.value = digitsOnly
        val parsed = digitsOnly.toIntOrNull()
        _portError.value = when {
            digitsOnly.isEmpty() -> "Enter 1024–65535"
            parsed == null || parsed !in ServerRuntimeState.MIN_PORT..ServerRuntimeState.MAX_PORT -> "1024–65535 only"
            else -> null
        }
    }

    fun startServer() {
        refreshAddresses()
        val parsed = _portInput.value.toIntOrNull()
        if (parsed == null || parsed !in ServerRuntimeState.MIN_PORT..ServerRuntimeState.MAX_PORT) {
            _portError.value = "1024–65535 only"
            return
        }
        _portError.value = null
        LocalServerService.start(getApplication(), parsed)
        val lanIp = NetworkUtils.getPrimaryLanAddress(_addresses.value)?.ip
        if (!lanIp.isNullOrBlank()) {
            val url = "http://$lanIp:$parsed"
            lastPublishedLanUrl = url
            viewModelScope.launch(Dispatchers.IO) {
                val shop = repository.getHostShop()
                if (shop.onboardingCompleted) {
                    cloudSync.updatePublicShopLanUrl(shop.id, url)
                }
            }
        }
    }

    fun stopServer() {
        LocalServerService.stop(getApplication())
        lastPublishedLanUrl = ""
        viewModelScope.launch(Dispatchers.IO) {
            val shop = repository.getHostShop()
            if (shop.onboardingCompleted) {
                cloudSync.updatePublicShopLanUrl(shop.id, "")
            }
        }
    }

    fun refreshAddresses() {
        val nextAddresses = NetworkUtils.getLocalIpv4Addresses()
        _addresses.update { nextAddresses }
        val runtime = ServerController.state.value
        if (runtime.status == ServerStatus.ONLINE) {
            val primaryIp = NetworkUtils.getPrimaryLanAddress(nextAddresses)?.ip
            val url = if (!primaryIp.isNullOrBlank()) "http://$primaryIp:${runtime.port}" else ""
            if (url != lastPublishedLanUrl) {
                lastPublishedLanUrl = url
                viewModelScope.launch(Dispatchers.IO) {
                    val shop = repository.getHostShop()
                    if (shop.onboardingCompleted) {
                        cloudSync.updatePublicShopLanUrl(shop.id, url)
                    }
                }
            }
        }
    }

    fun selectLogFilter(filter: LogFilter) { _logFilter.value = filter }

    fun clearLogs() = ServerController.clearLogs()

    // --- Shop Profile & Onboarding ---
    fun saveShop(shop: ShopEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.saveShop(shop)
                cloudSync.syncShop(shop)
            }
            onSaved()
        }
    }

    suspend fun fetchPublicShops(): Result<List<com.example.firebase.PublicShopDirectoryItem>> {
        return withContext(Dispatchers.IO) {
            cloudSync.fetchPublicShops()
        }
    }

    suspend fun fetchShopReviews(shopId: String): Result<com.example.firebase.ShopRatingSummary> {
        return withContext(Dispatchers.IO) {
            cloudSync.fetchShopReviews(shopId)
        }
    }

    suspend fun submitShopReview(
        shopId: String,
        rating: Int,
        vote: String,
        comment: String,
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            cloudSync.submitShopReview(shopId, rating, vote, comment)
        }
    }

    suspend fun findCustomerRemoteOrderByCode(
        shopIds: List<String>,
        pickupCode: String,
    ): OrderEntity? {
        return withContext(Dispatchers.IO) {
            cloudSync.findCustomerRemoteOrderByCode(shopIds, pickupCode)
        }
    }

    suspend fun fetchCustomerRemoteOrders(shopIds: List<String>): List<OrderEntity> {
        return withContext(Dispatchers.IO) {
            val list = cloudSync.fetchAllCustomerRemoteOrders(shopIds)
            list.forEach { repository.importRemoteOrderIfNew(it) }
            list
        }
    }

    fun syncNow(onDone: (String) -> Unit = {}) {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            val res = withContext(Dispatchers.IO) {
                val shop = repository.getHostShop()
                val cur = _state.value
                cloudSync.syncAll(shop, cur.orders, cur.expenses, cur.cashSales)
            }
            _syncing.value = false
            val msg = res.fold(
                onSuccess = { count -> "Synced $count item${if (count == 1) "" else "s"} to cloud." },
                onFailure = { err -> err.localizedMessage ?: "Cloud sync failed." },
            )
            _lastSyncStatus.value = msg
            onDone(msg)
        }
    }

    fun clearOperationalData(onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.clearOperationalData()
                cloudSync.clearAllUserData(includeShop = false)
            }
            onDone("Cleared orders, sales, and expenses.")
        }
    }

    fun resetAllShopData(onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.resetAllData()
                cloudSync.clearAllUserData(includeShop = true)
            }
            onDone("Shop data cleared. Starting fresh setup.")
        }
    }

    fun saveFileRetention(hours: Int, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val cfg = repository.getPlatformConfig()
                repository.savePlatformConfig(cfg.copy(fileRetentionHours = hours))
            }
            onSaved()
        }
    }

    fun updatePlatformConfig(config: PlatformConfigEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.savePlatformConfig(config)
            }
            onSaved()
        }
    }

    // --- Order Management & Physical Folder Workflow ---
    fun createManualOrder(
        customerName: String,
        fileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        distanceKm: Double,
        urgency: UrgencyTier,
        paymentMethod: String,
        folderTag: String,
        note: String,
        pickedUris: List<Uri> = emptyList(),
        onCreated: (List<OrderEntity>) -> Unit,
    ) {
        viewModelScope.launch {
            val createdOrders = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val shop = repository.getHostShop()
                val targets: List<Uri?> = if (pickedUris.isEmpty()) listOf(null) else pickedUris
                val isBatch = targets.size > 1
                var firstCode = ""
                val results = mutableListOf<OrderEntity>()

                targets.forEachIndexed { index, uri ->
                    val resolvedName = if (uri != null) {
                        resolveDisplayName(uri) ?: fileName.ifBlank { "job_${index + 1}.pdf" }
                    } else {
                        fileName.ifBlank { "Counter_Job.pdf" }
                    }
                    val analysis = if (uri != null) {
                        runCatching {
                            app.contentResolver.openInputStream(uri)?.use { input ->
                                val saved = DocumentAnalyzer.saveStream(app.filesDir, resolvedName, input)
                                DocumentAnalyzer.analyzeFile(saved, resolvedName)
                            }
                        }.getOrNull()
                    } else null

                    val effectiveDelivery = if (index == 0) deliveryMethod else DeliveryMethod.PICKUP
                    val batchNote = buildString {
                        if (isBatch) append("[Batch ${index + 1}/${targets.size}] ")
                        if (note.isNotBlank()) append(note.trim())
                        if (index > 0 && deliveryMethod == DeliveryMethod.DELIVERY && firstCode.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("Deliver with #$firstCode")
                        }
                    }.trim()

                    val order = repository.createOrder(
                        shop = shop,
                        customerName = customerName,
                        source = "manual",
                        analysis = analysis,
                        fallbackFileName = resolvedName,
                        bwPages = analysis?.bwPages ?: bwPages,
                        colorPages = analysis?.colorPages ?: colorPages,
                        copies = copies,
                        finishing = finishing,
                        deliveryMethod = effectiveDelivery,
                        deliveryAddress = if (index == 0) deliveryAddress else "",
                        distanceKm = if (index == 0) distanceKm else 0.0,
                        urgency = urgency,
                        paymentMethod = paymentMethod,
                        note = batchNote,
                        folderTag = folderTag,
                    )
                    if (index == 0) firstCode = order.pickupCode
                    results.add(order)
                }
                results
            }
            onCreated(createdOrders)
        }
    }

    fun submitCustomerRemoteOrder(
        targetShop: com.example.firebase.PublicShopDirectoryItem,
        customerName: String,
        fileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        paymentMethod: String,
        note: String,
        pickedUris: List<Uri> = emptyList(),
        colorMode: String = "auto",
        onCreated: (List<OrderEntity>) -> Unit,
    ) {
        viewModelScope.launch {
            val createdOrders = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val tempShop = ShopEntity(
                    id = targetShop.id.ifBlank { targetShop.shopCode },
                    name = targetShop.name,
                    location = targetShop.location,
                    shopCode = targetShop.shopCode,
                    distanceKm = 0.0,
                    status = targetShop.status,
                    isVerified = true,
                    isHostShop = false,
                    planKey = "pro",
                    rating = 0.0,
                    reviewCount = 0,
                    priceBw = targetShop.priceBw,
                    priceColor = targetShop.priceColor,
                    staplePrice = targetShop.staplePrice,
                    bindingPrice = targetShop.bindingPrice,
                    laminationPrice = targetShop.laminationPrice,
                    holePunchPrice = targetShop.holePunchPrice,
                    deliveryAvailable = targetShop.deliveryAvailable,
                    deliveryBaseRate = 15.0,
                    deliveryGradient = 5.0,
                    deliveryMinCharge = 15.0,
                    rushStandard = 1.0,
                    rushExpress = 1.5,
                    rushUrgent = 2.0,
                    landmarkDirections = targetShop.landmarkDirections,
                    logoBase64 = targetShop.logoBase64,
                    latitude = targetShop.latitude,
                    longitude = targetShop.longitude,
                    onboardingCompleted = true,
                )

                val targets: List<Uri?> = if (pickedUris.isEmpty()) listOf(null) else pickedUris
                val isBatch = targets.size > 1
                var firstCode = ""
                val results = mutableListOf<OrderEntity>()

                targets.forEachIndexed { index, uri ->
                    val resolvedName = if (uri != null) {
                        resolveDisplayName(uri) ?: fileName.ifBlank { "document_${index + 1}.pdf" }
                    } else {
                        fileName.ifBlank { "Document.pdf" }
                    }
                    val analysis = if (uri != null) {
                        runCatching {
                            app.contentResolver.openInputStream(uri)?.use { input ->
                                val saved = DocumentAnalyzer.saveStream(app.filesDir, resolvedName, input)
                                DocumentAnalyzer.analyzeFile(saved, resolvedName)
                            }
                        }.getOrNull()
                    } else null

                    val docTotal = analysis?.totalPages?.takeIf { it > 0 } ?: (bwPages + colorPages).coerceAtLeast(1)
                    val (effectiveBw, effectiveColor) = when {
                        analysis != null && analysis.totalPages > 0 && colorMode == "bw" -> docTotal to 0
                        analysis != null && analysis.totalPages > 0 && colorMode == "color" -> 0 to docTotal
                        analysis != null && analysis.totalPages > 0 -> analysis.bwPages to analysis.colorPages
                        isBatch && colorMode == "bw" -> 1 to 0
                        isBatch && colorMode == "color" -> 0 to 1
                        else -> bwPages to colorPages
                    }

                    val effectiveDelivery = if (index == 0) deliveryMethod else DeliveryMethod.PICKUP
                    val batchNote = buildString {
                        if (isBatch) append("[Batch ${index + 1}/${targets.size}] ")
                        if (note.isNotBlank()) append(note.trim())
                        if (index > 0 && deliveryMethod == DeliveryMethod.DELIVERY && firstCode.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("Deliver with #$firstCode")
                        }
                    }.trim()

                    val order = repository.createOrder(
                        shop = tempShop,
                        customerName = customerName.ifBlank { "Customer" },
                        source = "online",
                        analysis = analysis,
                        fallbackFileName = resolvedName,
                        bwPages = effectiveBw,
                        colorPages = effectiveColor,
                        copies = copies,
                        finishing = finishing,
                        deliveryMethod = effectiveDelivery,
                        deliveryAddress = if (index == 0) deliveryAddress else "",
                        distanceKm = 0.0,
                        urgency = UrgencyTier.STANDARD,
                        paymentMethod = paymentMethod,
                        note = batchNote,
                    )
                    if (index == 0) firstCode = order.pickupCode
                    runCatching {
                        cloudSync.submitRemoteOrder(targetShop, order, batchNote)
                        if (batchNote.isNotBlank()) {
                            cloudSync.sendOrderMessage(
                                shopIdOrLocalId = targetShop.id.ifBlank { targetShop.shopCode },
                                orderId = order.id,
                                senderRole = "customer",
                                senderName = order.customerName,
                                message = batchNote,
                                source = "android",
                            )
                        }
                    }
                    results.add(order)
                }
                results
            }
            onCreated(createdOrders)
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateOrderStatus(orderId, status)
            val shopId = _state.value.shop?.id
            if (!shopId.isNullOrBlank()) {
                runCatching { cloudSync.updateRemoteOrderStatus(shopId, orderId, status = status.key) }
            }
        }
    }

    fun updateFolderTag(orderId: String, tag: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateFolderTag(orderId, tag)
            val shopId = _state.value.shop?.id
            if (!shopId.isNullOrBlank()) {
                runCatching { cloudSync.updateRemoteOrderStatus(shopId, orderId, folderTag = tag) }
            }
        }
    }

    fun verifyPickupAndPay(orderId: String, paymentMethod: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.verifyPickupAndPay(orderId, paymentMethod)
            val shopId = _state.value.shop?.id
            if (!shopId.isNullOrBlank()) {
                runCatching {
                    cloudSync.updateRemoteOrderStatus(
                        hostShopLocalId = shopId,
                        orderId = orderId,
                        status = OrderStatus.COMPLETED.key,
                        paymentStatus = "paid",
                        paymentMethod = paymentMethod,
                    )
                }
            }
        }
    }

    fun cancelOrder(
        orderId: String,
        asCustomer: Boolean = false,
        customerShopPublicId: String = "",
        lanUrl: String = "",
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val existing = repository.getOrderById(orderId)
                if (asCustomer && lanUrl.isNotBlank() && existing?.source == "lan") {
                    val lanOk = com.example.firebase.RouteService.cancelLanOrder(lanUrl, orderId)
                    if (lanOk) {
                        repository.updateOrderStatus(orderId, OrderStatus.CANCELLED)
                        return@withContext true
                    }
                }
                if (asCustomer && customerShopPublicId.isNotBlank() && existing?.source in listOf("online", "web")) {
                    val cloudOk = cloudSync.cancelCustomerRemoteOrder(customerShopPublicId, orderId).isSuccess
                    if (cloudOk) {
                        repository.updateOrderStatus(orderId, OrderStatus.CANCELLED)
                    }
                    return@withContext cloudOk
                }
                repository.updateOrderStatus(orderId, OrderStatus.CANCELLED)
                val shopId = _state.value.shop?.id
                if (!shopId.isNullOrBlank() && existing?.source in listOf("online", "web")) {
                    runCatching {
                        cloudSync.updateRemoteOrderStatus(shopId, orderId, status = OrderStatus.CANCELLED.key)
                    }
                }
                true
            }
            onDone(ok)
        }
    }

    fun sendQuote(orderId: String, amount: Double, eta: String, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.sendQuote(orderId, amount, eta, note)
            val shop = _state.value.shop
            val shopId = shop?.id
            val existing = repository.getOrderById(orderId)
            if (!shopId.isNullOrBlank() && existing?.source in listOf("online", "web")) {
                runCatching {
                    cloudSync.updateRemoteOrderStatus(
                        hostShopLocalId = shopId,
                        orderId = orderId,
                        status = OrderStatus.QUOTED.key,
                        total = amount,
                    )
                    if (note.isNotBlank()) {
                        cloudSync.sendOrderMessage(
                            shopIdOrLocalId = shopId,
                            orderId = orderId,
                            senderRole = "shop",
                            senderName = shop.name.ifBlank { "Shop Counter" },
                            message = "Quote ${com.example.domain.PricingEngine.formatKwacha(amount)} • ETA $eta — ${note.trim()}",
                            source = "android",
                        )
                    }
                }
            }
        }
    }

    fun attachProofPhoto(orderId: String, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val app = getApplication<Application>()
                    val dir = File(app.filesDir, "proofs").apply { if (!exists()) mkdirs() }
                    val dest = File(dir, "proof_${orderId}_${System.currentTimeMillis()}.jpg")
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    } ?: return@withContext false
                    repository.attachProofImage(orderId, dest.absolutePath)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            onDone(ok)
        }
    }

    fun sendMessage(
        orderId: String,
        text: String,
        senderRole: String = "shop",
        senderNameOverride: String? = null,
        targetShopPublicId: String = "",
        lanUrl: String = "",
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repository.getOrderById(orderId)
            val resolvedName = senderNameOverride?.takeIf { it.isNotBlank() }
                ?: if (senderRole == "shop") _state.value.shop?.name ?: "Shop Counter"
                else existing?.customerName ?: "Customer"
            repository.sendMessage(orderId, senderRole, resolvedName, clean)

            // Route live over LAN first when customer is connected on shop Wi-Fi
            if (senderRole == "customer" && lanUrl.isNotBlank()) {
                val sentLan = com.example.firebase.RouteService.postLanOrderMessage(
                    lanUrl = lanUrl,
                    idOrCode = existing?.pickupCode?.takeIf { it.isNotBlank() } ?: orderId,
                    senderRole = "customer",
                    senderName = resolvedName,
                    message = clean,
                )
                if (sentLan) return@launch
            }

            // Otherwise sync over Firestore for remote orders
            val isRemote = existing == null || existing.source in listOf("online", "web")
            if (isRemote) {
                val shopKey = if (senderRole == "shop") {
                    _state.value.shop?.id.orEmpty()
                } else {
                    targetShopPublicId.ifBlank { existing?.shopId.orEmpty() }
                }
                if (shopKey.isNotBlank()) {
                    runCatching {
                        cloudSync.sendOrderMessage(
                            shopIdOrLocalId = shopKey,
                            orderId = orderId,
                            senderRole = senderRole,
                            senderName = resolvedName,
                            message = clean,
                            source = "android",
                        )
                    }
                }
            }
        }
    }

    fun listenOrderMessagesSynced(
        order: OrderEntity,
        isOwnerRole: Boolean,
        targetShopPublicId: String = "",
    ): com.google.firebase.firestore.ListenerRegistration? {
        if (order.source !in listOf("online", "web")) return null
        val shopKey = if (isOwnerRole) {
            _state.value.shop?.id.orEmpty()
        } else {
            targetShopPublicId.ifBlank { order.shopId }
        }
        if (shopKey.isBlank()) return null
        return cloudSync.listenOrderMessages(shopKey, order.id, isOwnerRole) { incoming ->
            viewModelScope.launch(Dispatchers.IO) {
                val added = repository.importOrderMessagesIfNew(order.id, incoming)
                if (isOwnerRole) {
                    added.filter { it.senderRole == "customer" }.forEach { msg ->
                        OrderNotifier.notifyNewMessage(
                            context = getApplication(),
                            pickupCode = order.pickupCode.ifBlank { order.id.take(4) },
                            senderName = msg.senderName,
                            message = msg.message,
                        )
                    }
                }
            }
        }
    }

    suspend fun syncLanOrderMessagesOnce(order: OrderEntity, lanUrl: String) {
        if (lanUrl.isBlank()) return
        withContext(Dispatchers.IO) {
            val idOrCode = order.pickupCode.ifBlank { order.id }
            val rows = com.example.firebase.RouteService.fetchLanOrderMessages(lanUrl, idOrCode) ?: return@withContext
            val entities = rows.mapNotNull { obj ->
                val text = obj.optString("message", "").trim()
                if (text.isEmpty()) return@mapNotNull null
                OrderMessageEntity(
                    orderId = order.id,
                    senderRole = if (obj.optString("senderRole") == "shop") "shop" else "customer",
                    senderName = obj.optString("senderName", "User"),
                    message = text,
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                )
            }
            repository.importOrderMessagesIfNew(order.id, entities)
        }
    }

    fun purgeExpiredFiles(onResult: (Int) -> Unit) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { repository.purgeExpiredFiles() }
            onResult(count)
        }
    }

    // --- Finance (Money In / Money Out) ---
    fun addExpense(title: String, category: String, amount: Double, paymentMethod: String, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addExpense(title, category, amount, paymentMethod, note)
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteExpense(id) }
    }

    fun addCashSale(description: String, pages: Int, amount: Double, paymentMethod: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addCashSale(description, pages, amount, paymentMethod)
        }
    }

    fun deleteCashSale(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteCashSale(id) }
    }

    // --- Cloud Platform, Subscriptions, Supplies, B2B Wallets, Staff Mode & Presets ---
    fun refreshCloudPlatformData() {
        viewModelScope.launch {
            platformCloud.fetchPlatformConfig().onSuccess { _cloudConfig.value = it }
            val myPublicId = _state.value.shop?.id?.let { cloudSync.publicShopIdForOwner(it) }
            platformCloud.fetchAnnouncements(audienceFilter = null, shopPublicId = myPublicId).onSuccess { _announcements.value = it }
            platformCloud.fetchMySubscriptionRequests().onSuccess { _mySubRequests.value = it }
        }
    }

    fun publicShopIdForOwner(shopId: String): String? = cloudSync.publicShopIdForOwner(shopId)

    fun setStaffModeLocked(locked: Boolean) {
        _staffModeLocked.value = locked
    }

    fun saveSupplyItem(item: SupplyItemEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.upsertSupply(item) }
    }

    fun adjustSupplyItem(item: SupplyItemEntity, delta: Double, logAsExpense: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { repository.adjustSupply(item, delta, logAsExpense) }
    }

    fun deleteSupplyItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteSupply(id) }
    }

    fun saveB2bWallet(wallet: B2bWalletEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.upsertB2bWallet(wallet) }
    }

    fun adjustB2bWallet(wallet: B2bWalletEntity, deltaZmw: Double, deltaPages: Int) {
        viewModelScope.launch(Dispatchers.IO) { repository.adjustB2bWallet(wallet, deltaZmw, deltaPages) }
    }

    fun deleteB2bWallet(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deleteB2bWallet(id) }
    }

    fun savePrintPreset(preset: PrintPresetEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.upsertPreset(preset) }
    }

    fun deletePrintPreset(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { repository.deletePreset(id) }
    }

    fun runFileCleanup(includeCompletedNow: Boolean, onDone: (CleanupResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                FileCleanupManager.cleanupExpiredFiles(
                    context = getApplication(),
                    orders = _state.value.orders,
                    retentionHours = _state.value.platformConfig.fileRetentionHours,
                    includeCompletedNow = includeCompletedNow,
                )
            }
            onDone(result)
        }
    }

    fun submitSubscriptionPayment(
        planKey: String,
        monthsCount: Int,
        paymentNetwork: String,
        transactionRef: String,
        receiptNote: String,
        onDone: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val shop = _state.value.shop
            if (shop == null) {
                onDone(Result.failure(IllegalStateException("Finish shop setup first.")))
                return@launch
            }
            val pubId = cloudSync.publicShopIdForOwner(shop.id) ?: shop.id
            val amount = _cloudConfig.value.priceForPlan(planKey) * monthsCount.coerceIn(1, 12)
            val res = platformCloud.submitSubscriptionRequest(
                shopId = pubId,
                shopName = shop.name,
                planKey = planKey,
                amountZmw = amount,
                paymentNetwork = paymentNetwork,
                transactionRef = transactionRef,
                receiptNote = receiptNote,
                monthsCount = monthsCount,
            )
            if (res.isSuccess) refreshCloudPlatformData()
            onDone(res)
        }
    }

    fun verifyOrderPaymentProof(order: OrderEntity, verified: Boolean, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val status = if (verified) "verified" else "rejected"
            withContext(Dispatchers.IO) {
                repository.updateOrderPaymentProof(order.id, order.paymentProofRef, status)
            }
            if (order.source == "online") {
                val shopId = _state.value.shop?.id
                val pubId = shopId?.let { cloudSync.publicShopIdForOwner(it) }
                if (!pubId.isNullOrBlank()) {
                    platformCloud.verifyOwnerPaymentProof(pubId, order.id, verified)
                }
            }
            onDone(if (verified) "Payment proof verified & marked paid." else "Payment proof rejected.")
        }
    }

    fun submitCustomerPaymentProof(shopPublicId: String, orderId: String, ref: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = platformCloud.submitCustomerPaymentProof(shopPublicId, orderId, ref)
            onDone(res)
        }
    }

    fun incrementOrderReprint(orderId: String) {
        viewModelScope.launch(Dispatchers.IO) { repository.incrementOrderReprint(orderId) }
    }

    fun raiseOrderDispute(
        orderId: String,
        shopId: String,
        shopName: String,
        pickupCode: String,
        raisedByRole: String,
        reason: String,
        orderTotal: Double,
        onDone: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val pubShopId = if (raisedByRole == "shop") {
                cloudSync.publicShopIdForOwner(shopId) ?: shopId
            } else {
                shopId
            }
            val res = platformCloud.createDispute(
                orderId = orderId,
                shopId = pubShopId,
                shopName = shopName,
                pickupCode = pickupCode,
                raisedByRole = raisedByRole,
                reason = reason,
                orderTotal = orderTotal,
            )
            onDone(res)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
    }

    private fun registerNetworkCallback() {
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        remoteOrdersReg?.remove()
        remoteOrdersReg = null
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        super.onCleared()
    }
}
