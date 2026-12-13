package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LocationProvider
import com.example.data.MarketplaceRepository
import com.example.domain.model.GeoPointData
import com.example.domain.model.Product
import com.example.domain.model.SellerPlanId
import com.example.domain.model.SellerStats
import com.example.domain.model.SellerSubscription
import com.example.domain.model.Shop
import com.example.domain.model.ShopImpression
import com.example.domain.model.ShopRating
import com.example.domain.model.StockStatus
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MS = 5000L

internal fun <T> Flow<T>.toUiState(tag: String, errorMsg: String): Flow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(tag, errorMsg, root)
            emit(UiState.Error(root.localizedMessage ?: errorMsg))
        }

class SessionViewModel(
    private val repository: MarketplaceRepository,
    private val currentUserId: String,
    initialRole: UserRole,
    displayName: String,
    email: String?
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiState("SessionVM", "Failed to load user profile")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialRole, displayName, email)
        }
    }

    fun switchRole(role: UserRole) {
        viewModelScope.launch {
            repository.switchUserRole(role)
                .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Unable to switch role" }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }
}

class SellerViewModel(
    private val repository: MarketplaceRepository,
    private val locationProvider: LocationProvider,
    private val currentUserId: String
) : ViewModel() {

    val myShopState: StateFlow<UiState<Shop?>> =
        repository.observeMyShop(currentUserId)
            .toUiState("SellerVM", "Failed to load your shop")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val myProductsState: StateFlow<UiState<List<Product>>> =
        repository.observeMyProducts(currentUserId)
            .toUiState("SellerVM", "Failed to load your products")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val mySubscriptionsState: StateFlow<UiState<List<SellerSubscription>>> =
        repository.observeMySubscriptions(currentUserId)
            .toUiState("SellerVM", "Failed to load subscriptions")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val myImpressionsFlow: Flow<List<ShopImpression>> =
        repository.observeMyShopImpressions(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w("SellerVM", "Impressions unavailable", firestoreError ?: error)
                emit(emptyList())
            }

    private val myRatingsFlow: Flow<List<ShopRating>> =
        repository.observeShopRatings(currentUserId, currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w("SellerVM", "Ratings unavailable", firestoreError ?: error)
                emit(emptyList())
            }

    // Strictly own shop stats only — no competitor data or customer search info
    val myStats: StateFlow<SellerStats> = combine(
        myImpressionsFlow,
        myRatingsFlow,
        myProductsState
    ) { impressions, ratings, productsState ->
        val products = (productsState as? UiState.Success)?.data.orEmpty()
        val shopViews = impressions.count { it.eventType == "SHOP_VIEW" }
        val productViews = impressions.count { it.eventType == "PRODUCT_VIEW" }
        val avgRating = if (ratings.isNotEmpty()) ratings.map { it.stars.toDouble() }.average() else 0.0
        SellerStats(
            shopViews = shopViews,
            productViews = productViews,
            totalListings = products.size,
            activeListings = products.count { it.available },
            avgRating = avgRating,
            ratingCount = ratings.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SellerStats()
    )

    val myRatingsState: StateFlow<List<ShopRating>> = myRatingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _capturedGps = MutableStateFlow<GeoPointData?>(null)
    val capturedGps: StateFlow<GeoPointData?> = _capturedGps.asStateFlow()

    fun captureGpsLocation() {
        viewModelScope.launch {
            locationProvider.getCurrentGpsLocation()
                .onSuccess { geo ->
                    _capturedGps.value = geo
                    _feedbackMessage.value = "GPS location captured"
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not fetch GPS"
                }
        }
    }

    fun saveShop(
        ownerName: String,
        shopName: String,
        shopAddress: String,
        mainCategory: String,
        latitude: Double,
        longitude: Double,
        phone: String?,
        description: String?,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveMyShop(
                ownerName = ownerName,
                shopName = shopName,
                shopAddress = shopAddress,
                mainCategory = mainCategory,
                latitude = latitude,
                longitude = longitude,
                phone = phone,
                description = description
            ).onSuccess {
                _feedbackMessage.value = "Shop profile saved"
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save shop"
            }
            _isSaving.value = false
        }
    }

    fun saveProduct(
        productId: String?,
        shop: Shop,
        name: String,
        description: String,
        category: String,
        priceInr: Double,
        stockStatus: StockStatus,
        photoUrls: List<String>,
        tags: List<String>,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveProduct(
                productId = productId,
                shop = shop,
                name = name,
                description = description,
                category = category,
                priceInr = priceInr,
                stockStatus = stockStatus,
                photoUrls = photoUrls,
                tags = tags
            ).onSuccess {
                _feedbackMessage.value = if (productId == null) "Product listed!" else "Product updated!"
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to save product"
            }
            _isSaving.value = false
        }
    }

    fun updateAvailability(productId: String, status: StockStatus) {
        viewModelScope.launch {
            repository.updateProductAvailability(productId, status)
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not update availability"
                }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            repository.deleteProduct(productId)
                .onSuccess { _feedbackMessage.value = "Product removed" }
                .onFailure { err -> _feedbackMessage.value = err.localizedMessage ?: "Delete failed" }
        }
    }

    fun activatePlan(plan: SellerPlanId) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.activateSellerPlan(plan)
                .onSuccess { _feedbackMessage.value = "${plan.title} (${plan.shortBadge}) activated" }
                .onFailure { err -> _feedbackMessage.value = err.localizedMessage ?: "Failed to activate plan" }
            _isSaving.value = false
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
