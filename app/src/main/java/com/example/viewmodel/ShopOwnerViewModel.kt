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
import com.example.data.CashSaleEntity
import com.example.data.ExpenseEntity
import com.example.data.OrderEntity
import com.example.data.OrderMessageEntity
import com.example.data.PlatformConfigEntity
import com.example.data.PrintEasyRepository
import com.example.data.ShopEntity
import com.example.domain.DeliveryMethod
import com.example.domain.DocumentAnalyzer
import com.example.domain.FinishingSelection
import com.example.domain.OrderStatus
import com.example.domain.UrgencyTier
import com.example.firebase.FirestoreSyncRepository
import com.example.firebase.ShopAiAssistant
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
    val aiAssistant = ShopAiAssistant()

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

    private val _state = MutableStateFlow(ShopOwnerState())
    val state: StateFlow<ShopOwnerState> = _state.asStateFlow()

    private var remoteOrdersReg: com.google.firebase.firestore.ListenerRegistration? = null
    private var observedRemoteShopId: String? = null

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

            combine(serverFlow, dataFlow, _logFilter, _loaded) { s, d, filter, loaded ->
                @Suppress("UNCHECKED_CAST")
                val addresses = s[3] as List<NetworkAddress>
                @Suppress("UNCHECKED_CAST")
                val shops = d[0] as List<ShopEntity>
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
                )
            }.collect { nextState ->
                _state.value = nextState
                val hostId = nextState.shop?.takeIf { it.onboardingCompleted }?.id
                if (!hostId.isNullOrBlank() && hostId != observedRemoteShopId) {
                    remoteOrdersReg?.remove()
                    observedRemoteShopId = hostId
                    remoteOrdersReg = cloudSync.listenRemoteOrders(hostId) { incoming ->
                        viewModelScope.launch(Dispatchers.IO) {
                            incoming.forEach { repository.importRemoteOrderIfNew(it) }
                        }
                    }
                }
            }
        }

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
        val lanIp = _addresses.value.firstOrNull()?.ip
        if (!lanIp.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val shop = repository.getHostShop()
                if (shop.onboardingCompleted) {
                    cloudSync.updatePublicShopLanUrl(shop.id, "http://$lanIp:$parsed")
                }
            }
        }
    }

    fun stopServer() {
        LocalServerService.stop(getApplication())
        viewModelScope.launch(Dispatchers.IO) {
            val shop = repository.getHostShop()
            if (shop.onboardingCompleted) {
                cloudSync.updatePublicShopLanUrl(shop.id, "")
            }
        }
    }

    fun refreshAddresses() = _addresses.update { NetworkUtils.getLocalIpv4Addresses() }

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
        pickedUri: Uri?,
        onCreated: (OrderEntity) -> Unit,
    ) {
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val shop = repository.getHostShop()
                val analysis = if (pickedUri != null) {
                    runCatching {
                        val name = resolveDisplayName(pickedUri) ?: fileName.ifBlank { "job.pdf" }
                        app.contentResolver.openInputStream(pickedUri)?.use { input ->
                            val saved = DocumentAnalyzer.saveStream(app.filesDir, name, input)
                            DocumentAnalyzer.analyzeFile(saved, name)
                        }
                    }.getOrNull()
                } else null

                repository.createOrder(
                    shop = shop,
                    customerName = customerName,
                    source = "manual",
                    analysis = analysis,
                    fallbackFileName = fileName.ifBlank { "Counter_Job.pdf" },
                    bwPages = analysis?.bwPages ?: bwPages,
                    colorPages = analysis?.colorPages ?: colorPages,
                    copies = copies,
                    finishing = finishing,
                    deliveryMethod = deliveryMethod,
                    deliveryAddress = deliveryAddress,
                    distanceKm = distanceKm,
                    urgency = urgency,
                    paymentMethod = paymentMethod,
                    note = note,
                    folderTag = folderTag,
                )
            }
            onCreated(created)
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
        pickedUri: Uri?,
        onCreated: (OrderEntity) -> Unit,
    ) {
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val analysis = if (pickedUri != null) {
                    runCatching {
                        val name = resolveDisplayName(pickedUri) ?: fileName.ifBlank { "document.pdf" }
                        app.contentResolver.openInputStream(pickedUri)?.use { input ->
                            val saved = DocumentAnalyzer.saveStream(app.filesDir, name, input)
                            DocumentAnalyzer.analyzeFile(saved, name)
                        }
                    }.getOrNull()
                } else null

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

                val order = repository.createOrder(
                    shop = tempShop,
                    customerName = customerName.ifBlank { "Customer" },
                    source = "online",
                    analysis = analysis,
                    fallbackFileName = fileName.ifBlank { "Document.pdf" },
                    bwPages = analysis?.bwPages ?: bwPages,
                    colorPages = analysis?.colorPages ?: colorPages,
                    copies = copies,
                    finishing = finishing,
                    deliveryMethod = deliveryMethod,
                    deliveryAddress = deliveryAddress,
                    distanceKm = 0.0,
                    urgency = UrgencyTier.STANDARD,
                    paymentMethod = paymentMethod,
                    note = note,
                )
                runCatching { cloudSync.submitRemoteOrder(targetShop, order, note) }
                order
            }
            onCreated(created)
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
        viewModelScope.launch(Dispatchers.IO) { repository.verifyPickupAndPay(orderId, paymentMethod) }
    }

    fun sendQuote(orderId: String, amount: Double, eta: String, note: String) {
        viewModelScope.launch(Dispatchers.IO) { repository.sendQuote(orderId, amount, eta, note) }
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

    fun sendMessage(orderId: String, text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val shopName = _state.value.shop?.name ?: "Shop Counter"
            repository.sendMessage(orderId, "shop", shopName, text)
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
