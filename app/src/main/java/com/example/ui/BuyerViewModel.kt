package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DistanceCalculator
import com.example.data.AiPhotoSearchRepository
import com.example.data.LocationProvider
import com.example.data.MarketplaceRepository
import com.example.domain.model.GeoPointData
import com.example.domain.model.PhotoSearchAnalysis
import com.example.domain.model.Product
import com.example.domain.model.ProductWithDistance
import com.example.domain.model.SearchHistoryEntry
import com.example.domain.model.Shop
import com.example.domain.model.ShopRating
import com.example.domain.model.ShopWithDistance
import com.example.domain.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val BUYER_STOP_TIMEOUT_MS = 5000L

sealed interface PhotoSearchUiState {
    data object Idle : PhotoSearchUiState
    data object Analyzing : PhotoSearchUiState
    data class Analyzed(val analysis: PhotoSearchAnalysis) : PhotoSearchUiState
    data class Error(val message: String) : PhotoSearchUiState
}

class BuyerViewModel(
    private val repository: MarketplaceRepository,
    private val aiPhotoSearchRepository: AiPhotoSearchRepository,
    private val locationProvider: LocationProvider,
    private val currentUserId: String
) : ViewModel() {

    private val _buyerLocation = MutableStateFlow<GeoPointData?>(null)
    val buyerLocation: StateFlow<GeoPointData?> = _buyerLocation.asStateFlow()

    private val _locationError = MutableStateFlow<String?>(null)
    val locationError: StateFlow<String?> = _locationError.asStateFlow()

    private val _radiusKm = MutableStateFlow(10) // Default 10 km (supports 5–10 km & All)
    val radiusKm: StateFlow<Int> = _radiusKm.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _photoSearchState = MutableStateFlow<PhotoSearchUiState>(PhotoSearchUiState.Idle)
    val photoSearchState: StateFlow<PhotoSearchUiState> = _photoSearchState.asStateFlow()

    private val _selectedShopId = MutableStateFlow<String?>(null)
    val selectedShopId: StateFlow<String?> = _selectedShopId.asStateFlow()

    private val _showSponsoredAd = MutableStateFlow(true)
    val showSponsoredAd: StateFlow<Boolean> = _showSponsoredAd.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    val activeShopsState: StateFlow<UiState<List<Shop>>> =
        repository.observeActiveShops(currentUserId)
            .toUiState("BuyerVM", "Failed to load nearby shops")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val availableProductsState: StateFlow<UiState<List<Product>>> =
        repository.observeAvailableProducts(currentUserId)
            .toUiState("BuyerVM", "Failed to load local products")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val searchHistoryState: StateFlow<List<SearchHistoryEntry>> =
        repository.observeMySearchHistory(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w("BuyerVM", "Failed to load search history", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedShopRatings: StateFlow<List<ShopRating>> = _selectedShopId
        .flatMapLatest { shopId ->
            if (shopId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeShopRatings(currentUserId, shopId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w("BuyerVM", "Failed to load shop ratings", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val nearbyShops: StateFlow<UiState<List<ShopWithDistance>>> = combine(
        activeShopsState,
        buyerLocation,
        radiusKm,
        selectedCategory
    ) { shopsState, location, radius, category ->
        when (shopsState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(shopsState.message)
            is UiState.Success -> {
                val filtered = shopsState.data
                    .filter { shop ->
                        category == null || shop.mainCategory.equals(category, ignoreCase = true)
                    }
                    .map { shop ->
                        val dist = location?.let {
                            DistanceCalculator.distanceKm(it.latitude, it.longitude, shop.latitude, shop.longitude)
                        }
                        ShopWithDistance(shop = shop, distanceKm = dist)
                    }
                    .filter { item ->
                        if (location == null || radius >= 50) true
                        else (item.distanceKm ?: Double.MAX_VALUE) <= radius.toDouble()
                    }
                    .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val filteredProducts: StateFlow<UiState<List<ProductWithDistance>>> = combine(
        availableProductsState,
        buyerLocation,
        radiusKm,
        selectedCategory,
        searchQuery,
        photoSearchState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val productsState = values[0] as UiState<List<Product>>
        val location = values[1] as GeoPointData?
        val radius = values[2] as Int
        val category = values[3] as String?
        val query = values[4] as String
        val photoState = values[5] as PhotoSearchUiState

        when (productsState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(productsState.message)
            is UiState.Success -> {
                val photoAnalysis = (photoState as? PhotoSearchUiState.Analyzed)?.analysis
                val queryTokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }

                val results = productsState.data
                    .map { product ->
                        val dist = location?.let {
                            DistanceCalculator.distanceKm(it.latitude, it.longitude, product.latitude, product.longitude)
                        }
                        ProductWithDistance(product = product, distanceKm = dist)
                    }
                    .filter { item ->
                        if (location == null || radius >= 50) true
                        else (item.distanceKm ?: Double.MAX_VALUE) <= radius.toDouble()
                    }
                    .filter { item ->
                        category == null || item.product.category.equals(category, ignoreCase = true)
                    }
                    .filter { item ->
                        val p = item.product
                        val matchesText = if (queryTokens.isEmpty()) true else {
                            val haystack = buildString {
                                append(p.name).append(' ')
                                append(p.description).append(' ')
                                append(p.category).append(' ')
                                append(p.shopName).append(' ')
                                append(p.tags.joinToString(" "))
                            }.lowercase()
                            queryTokens.any { token -> haystack.contains(token) }
                        }
                        val matchesPhoto = if (photoAnalysis == null) true else {
                            val haystack = buildString {
                                append(p.name).append(' ')
                                append(p.description).append(' ')
                                append(p.category).append(' ')
                                append(p.tags.joinToString(" "))
                            }.lowercase()
                            val photoTerms = (listOf(photoAnalysis.itemName, photoAnalysis.category) + photoAnalysis.keywords)
                                .flatMap { it.lowercase().split(Regex("\\s+")) }
                                .filter { it.length >= 3 }
                            p.category.equals(photoAnalysis.category, ignoreCase = true) ||
                                photoTerms.any { term -> haystack.contains(term) }
                        }
                        matchesText && matchesPhoto
                    }
                    .sortedBy { it.distanceKm ?: Double.MAX_VALUE }

                UiState.Success(results)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(BUYER_STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    init {
        refreshGpsLocation()
    }

    fun refreshGpsLocation() {
        viewModelScope.launch {
            _locationError.value = null
            locationProvider.getCurrentGpsLocation()
                .onSuccess { geo ->
                    _buyerLocation.value = geo
                }
                .onFailure { err ->
                    _locationError.value = err.localizedMessage ?: "Location permission needed for 5–10 km nearby filter"
                }
        }
    }

    fun setManualLocation(latitude: Double, longitude: Double, label: String) {
        _buyerLocation.value = GeoPointData(latitude, longitude, label)
        _locationError.value = null
    }

    fun setRadiusKm(km: Int) {
        _radiusKm.value = km
    }

    fun selectCategory(category: String?) {
        _selectedCategory.value = category
        if (category != null) {
            viewModelScope.launch {
                repository.recordSearchHistory(
                    queryText = category,
                    category = category,
                    searchType = "CATEGORY",
                    radiusKm = _radiusKm.value
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun commitTextSearch() {
        val q = _searchQuery.value.trim()
        if (q.isNotBlank()) {
            viewModelScope.launch {
                repository.recordSearchHistory(
                    queryText = q,
                    category = _selectedCategory.value.orEmpty(),
                    searchType = "TEXT",
                    radiusKm = _radiusKm.value
                )
            }
        }
    }

    fun analyzePhotoForSearch(bitmap: Bitmap) {
        viewModelScope.launch {
            _photoSearchState.value = PhotoSearchUiState.Analyzing
            aiPhotoSearchRepository.analyzeProductPhoto(bitmap)
                .onSuccess { analysis ->
                    _photoSearchState.value = PhotoSearchUiState.Analyzed(analysis)
                    _searchQuery.value = analysis.itemName
                    repository.recordSearchHistory(
                        queryText = analysis.itemName,
                        category = analysis.category,
                        searchType = "PHOTO",
                        radiusKm = _radiusKm.value
                    )
                }
                .onFailure { err ->
                    _photoSearchState.value = PhotoSearchUiState.Error(
                        err.localizedMessage ?: "Could not analyze product photo."
                    )
                }
        }
    }

    fun clearPhotoSearch() {
        _photoSearchState.value = PhotoSearchUiState.Idle
    }

    fun deleteSearchHistory(id: String) {
        viewModelScope.launch {
            repository.deleteSearchHistoryItem(id)
        }
    }

    fun openShopProfile(shop: Shop, productId: String? = null) {
        _selectedShopId.value = shop.id
        viewModelScope.launch {
            val eventType = if (productId != null) "PRODUCT_VIEW" else "SHOP_VIEW"
            repository.recordShopImpression(shop, eventType, productId)
        }
    }

    fun submitRating(shopId: String, buyerName: String, stars: Int, comment: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.submitShopRating(shopId, buyerName, stars, comment)
                .onSuccess {
                    _feedbackMessage.value = "Thank you for rating this shop!"
                    onSuccess()
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not submit rating"
                }
        }
    }

    fun dismissSponsoredAd() {
        _showSponsoredAd.value = false
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
