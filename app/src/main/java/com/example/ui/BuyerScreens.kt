package com.example.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.DistanceCalculator
import com.example.core.ImageUtils
import com.example.domain.model.GeoPointData
import com.example.domain.model.MarketplaceCategories
import com.example.domain.model.ProductWithDistance
import com.example.domain.model.SearchHistoryEntry
import com.example.domain.model.Shop
import com.example.domain.model.ShopRating
import com.example.domain.model.ShopWithDistance
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import kotlinx.coroutines.launch

private enum class BuyerTab(val label: String, val icon: ImageVector) {
    EXPLORE("Explore", Icons.Filled.Explore),
    SEARCH("Search", Icons.Filled.Search),
    SHOPS("Nearby", Icons.Filled.Storefront),
    ACCOUNT("Account", Icons.Filled.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuyerRootScreen(
    buyerViewModel: BuyerViewModel,
    userProfile: UserProfile?,
    onSwitchToSeller: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val buyerLocation by buyerViewModel.buyerLocation.collectAsStateWithLifecycle()
    val locationError by buyerViewModel.locationError.collectAsStateWithLifecycle()
    val radiusKm by buyerViewModel.radiusKm.collectAsStateWithLifecycle()
    val selectedCategory by buyerViewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by buyerViewModel.searchQuery.collectAsStateWithLifecycle()
    val photoSearchState by buyerViewModel.photoSearchState.collectAsStateWithLifecycle()
    val nearbyShopsState by buyerViewModel.nearbyShops.collectAsStateWithLifecycle()
    val filteredProductsState by buyerViewModel.filteredProducts.collectAsStateWithLifecycle()
    val allProductsState by buyerViewModel.availableProductsState.collectAsStateWithLifecycle()
    val searchHistory by buyerViewModel.searchHistoryState.collectAsStateWithLifecycle()
    val selectedShopRatings by buyerViewModel.selectedShopRatings.collectAsStateWithLifecycle()
    val showSponsoredAd by buyerViewModel.showSponsoredAd.collectAsStateWithLifecycle()
    val feedback by buyerViewModel.feedbackMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(BuyerTab.EXPLORE) }
    var openedShop by remember { mutableStateOf<Shop?>(null) }
    var showManualPinDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            buyerViewModel.clearFeedback()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            buyerViewModel.refreshGpsLocation()
        }
    }

    val photoSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            currentTab = BuyerTab.SEARCH
            scope.launch {
                val bitmap = ImageUtils.decodeBitmapForAiSearch(context, uri)
                if (bitmap != null) {
                    buyerViewModel.analyzePhotoForSearch(bitmap)
                }
            }
        }
    }

    if (showManualPinDialog) {
        ManualLocationDialog(
            current = buyerLocation,
            onDismiss = { showManualPinDialog = false },
            onApply = { lat, lng, label ->
                buyerViewModel.setManualLocation(lat, lng, label)
                showManualPinDialog = false
            }
        )
    }

    if (openedShop != null) {
        val activeShop = openedShop!!
        val allProducts = (allProductsState as? UiState.Success)?.data.orEmpty()
        val shopProducts = allProducts.filter { it.shopId == activeShop.id }
        val distanceKm = buyerLocation?.let {
            DistanceCalculator.distanceKm(it.latitude, it.longitude, activeShop.latitude, activeShop.longitude)
        }
        BackHandler { openedShop = null }
        ShopProfileDetailScreen(
            shop = activeShop,
            distanceKm = distanceKm,
            products = shopProducts,
            ratings = selectedShopRatings,
            buyerDisplayName = userProfile?.displayName ?: "Local Shopper",
            onBack = { openedShop = null },
            onSubmitRating = { stars, comment, done ->
                buyerViewModel.submitRating(
                    shopId = activeShop.id,
                    buyerName = userProfile?.displayName ?: "Local Shopper",
                    stars = stars,
                    comment = comment,
                    onSuccess = done
                )
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Local Market", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Nearby Shops • ${if (radiusKm >= 50) "All Distances" else "Within $radiusKm km"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onSwitchToSeller,
                            modifier = Modifier.testTag("switch_to_seller_button")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sell")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        if (showSponsoredAd && (currentTab == BuyerTab.EXPLORE || currentTab == BuyerTab.SEARCH)) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                SponsoredLocalAdBanner(onDismiss = { buyerViewModel.dismissSponsoredAd() })
                            }
                        }
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            BuyerTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("buyer_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        BuyerTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                        when (currentTab) {
                            BuyerTab.EXPLORE -> BuyerExploreTab(
                                buyerLocation = buyerLocation,
                                locationError = locationError,
                                radiusKm = radiusKm,
                                selectedCategory = selectedCategory,
                                productsState = filteredProductsState,
                                shopsState = nearbyShopsState,
                                onRefreshGps = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                onOpenManualPin = { showManualPinDialog = true },
                                onSelectRadius = { buyerViewModel.setRadiusKm(it) },
                                onSelectCategory = { buyerViewModel.selectCategory(it) },
                                onLaunchPhotoSearch = {
                                    photoSearchLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onOpenProductShop = { item ->
                                    val matchingShop = (nearbyShopsState as? UiState.Success)?.data
                                        ?.firstOrNull { it.shop.id == item.product.shopId }?.shop
                                        ?: Shop(
                                            id = item.product.shopId,
                                            ownerId = item.product.ownerId,
                                            shopName = item.product.shopName,
                                            shopAddress = item.product.shopAddress,
                                            mainCategory = item.product.category,
                                            latitude = item.product.latitude,
                                            longitude = item.product.longitude
                                        )
                                    buyerViewModel.openShopProfile(matchingShop, item.product.id)
                                    openedShop = matchingShop
                                }
                            )

                            BuyerTab.SEARCH -> BuyerSearchTab(
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                photoSearchState = photoSearchState,
                                productsState = filteredProductsState,
                                searchHistory = searchHistory,
                                nearbyShops = (nearbyShopsState as? UiState.Success)?.data.orEmpty(),
                                onQueryChange = { buyerViewModel.updateSearchQuery(it) },
                                onCommitSearch = { buyerViewModel.commitTextSearch() },
                                onSelectCategory = { buyerViewModel.selectCategory(it) },
                                onLaunchPhotoSearch = {
                                    photoSearchLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearPhotoSearch = { buyerViewModel.clearPhotoSearch() },
                                onDeleteHistory = { buyerViewModel.deleteSearchHistory(it) },
                                onOpenProductShop = { item ->
                                    val matchingShop = (nearbyShopsState as? UiState.Success)?.data
                                        ?.firstOrNull { it.shop.id == item.product.shopId }?.shop
                                        ?: Shop(
                                            id = item.product.shopId,
                                            ownerId = item.product.ownerId,
                                            shopName = item.product.shopName,
                                            shopAddress = item.product.shopAddress,
                                            mainCategory = item.product.category,
                                            latitude = item.product.latitude,
                                            longitude = item.product.longitude
                                        )
                                    buyerViewModel.openShopProfile(matchingShop, item.product.id)
                                    openedShop = matchingShop
                                }
                            )

                            BuyerTab.SHOPS -> BuyerNearbyShopsTab(
                                buyerLocation = buyerLocation,
                                locationError = locationError,
                                radiusKm = radiusKm,
                                shopsState = nearbyShopsState,
                                onRefreshGps = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                onOpenManualPin = { showManualPinDialog = true },
                                onSelectRadius = { buyerViewModel.setRadiusKm(it) },
                                onOpenShop = { shop ->
                                    buyerViewModel.openShopProfile(shop)
                                    openedShop = shop
                                }
                            )

                            BuyerTab.ACCOUNT -> BuyerAccountTab(
                                userProfile = userProfile,
                                onSwitchToSeller = onSwitchToSeller,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuyerExploreTab(
    buyerLocation: GeoPointData?,
    locationError: String?,
    radiusKm: Int,
    selectedCategory: String?,
    productsState: UiState<List<ProductWithDistance>>,
    shopsState: UiState<List<ShopWithDistance>>,
    onRefreshGps: () -> Unit,
    onOpenManualPin: () -> Unit,
    onSelectRadius: (Int) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onLaunchPhotoSearch: () -> Unit,
    onOpenProductShop: (ProductWithDistance) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GpsRadiusControlCard(
                location = buyerLocation,
                locationError = locationError,
                radiusKm = radiusKm,
                onRefreshGps = onRefreshGps,
                onSelectRadius = onSelectRadius,
                onOpenManualPin = onOpenManualPin
            )
        }

        item {
            Card(
                onClick = onLaunchPhotoSearch,
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("photo_search_cta_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Photo search",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Find by Photo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Pick a photo of any item to find matching products in shops near you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All Categories") }
                    )
                }
                items(MarketplaceCategories.all) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(if (selectedCategory == category) null else category) },
                        label = { Text(category) }
                    )
                }
            }
        }

        item {
            val shopCount = (shopsState as? UiState.Success)?.data?.size ?: 0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Available Nearby", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "$shopCount shops in range",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        when (productsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item {
                Text(productsState.message, color = MaterialTheme.colorScheme.error)
            }

            is UiState.Success -> {
                val itemsList = productsState.data
                if (itemsList.isEmpty()) {
                    item {
                        EmptyNearbyCard(
                            onExpandRadius = { onSelectRadius(50) },
                            onClearCategory = { onSelectCategory(null) }
                        )
                    }
                } else {
                    items(itemsList, key = { it.product.id }) { item ->
                        BuyerProductCard(
                            product = item.product,
                            distanceKm = item.distanceKm,
                            onClick = { onOpenProductShop(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNearbyCard(
    onExpandRadius: () -> Unit,
    onClearCategory: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_shops),
                contentDescription = "No nearby shops illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Text("No nearby products found", style = MaterialTheme.typography.titleLarge)
            Text(
                "Try expanding your GPS distance to All Nearby, clearing filters, or switch to Shop Owner to list a store.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClearCategory) { Text("Clear Filters") }
                Button(onClick = onExpandRadius) { Text("Show All Nearby") }
            }
        }
    }
}

@Composable
private fun BuyerSearchTab(
    searchQuery: String,
    selectedCategory: String?,
    photoSearchState: PhotoSearchUiState,
    productsState: UiState<List<ProductWithDistance>>,
    searchHistory: List<SearchHistoryEntry>,
    nearbyShops: List<ShopWithDistance>,
    onQueryChange: (String) -> Unit,
    onCommitSearch: () -> Unit,
    onSelectCategory: (String?) -> Unit,
    onLaunchPhotoSearch: () -> Unit,
    onClearPhotoSearch: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    onOpenProductShop: (ProductWithDistance) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search items, brands, shops...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onCommitSearch() }),
                    modifier = Modifier.weight(1f).testTag("buyer_search_input")
                )

                Button(
                    onClick = onLaunchPhotoSearch,
                    modifier = Modifier.height(54.dp).testTag("search_photo_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Photo search")
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") }
                    )
                }
                items(MarketplaceCategories.all) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(if (selectedCategory == category) null else category) },
                        label = { Text(category) }
                    )
                }
            }
        }

        when (photoSearchState) {
            PhotoSearchUiState.Idle -> Unit
            PhotoSearchUiState.Analyzing -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Analyzing photo to match nearby shop inventory...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is PhotoSearchUiState.Error -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            photoSearchState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearPhotoSearch) { Text("Dismiss") }
                    }
                }
            }

            is PhotoSearchUiState.Analyzed -> item {
                val analysis = photoSearchState.analysis
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                Text("Photo Match: ${analysis.itemName}", style = MaterialTheme.typography.titleMedium)
                            }
                            TextButton(onClick = onClearPhotoSearch) { Text("Clear") }
                        }
                        Text(analysis.summary, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Category: ${analysis.category} • Keywords: ${analysis.keywords.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        if (searchQuery.isBlank() && photoSearchState == PhotoSearchUiState.Idle && searchHistory.isNotEmpty()) {
            item {
                Text("Your Recent Searches (Private)", style = MaterialTheme.typography.titleMedium)
            }
            items(searchHistory.take(5), key = { it.id }) { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onQueryChange(entry.queryText) }) {
                        Text("${entry.queryText} (${entry.searchType.lowercase()})")
                    }
                    IconButton(onClick = { onDeleteHistory(entry.id) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete search")
                    }
                }
            }
        }

        item {
            Text(
                text = "Matching Products (${(productsState as? UiState.Success)?.data?.size ?: 0}) • ${nearbyShops.size} nearby shops",
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (productsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item {
                Text(productsState.message, color = MaterialTheme.colorScheme.error)
            }

            is UiState.Success -> {
                if (productsState.data.isEmpty()) {
                    item {
                        Text(
                            "No nearby products match your current search.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(productsState.data, key = { it.product.id }) { item ->
                        BuyerProductCard(
                            product = item.product,
                            distanceKm = item.distanceKm,
                            onClick = { onOpenProductShop(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BuyerNearbyShopsTab(
    buyerLocation: GeoPointData?,
    locationError: String?,
    radiusKm: Int,
    shopsState: UiState<List<ShopWithDistance>>,
    onRefreshGps: () -> Unit,
    onOpenManualPin: () -> Unit,
    onSelectRadius: (Int) -> Unit,
    onOpenShop: (Shop) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GpsRadiusControlCard(
                location = buyerLocation,
                locationError = locationError,
                radiusKm = radiusKm,
                onRefreshGps = onRefreshGps,
                onSelectRadius = onSelectRadius,
                onOpenManualPin = onOpenManualPin
            )
        }

        when (shopsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item {
                Text(shopsState.message, color = MaterialTheme.colorScheme.error)
            }

            is UiState.Success -> {
                if (shopsState.data.isEmpty()) {
                    item {
                        EmptyNearbyCard(
                            onExpandRadius = { onSelectRadius(50) },
                            onClearCategory = {}
                        )
                    }
                } else {
                    items(shopsState.data, key = { it.shop.id }) { item ->
                        NearbyShopCard(
                            item = item,
                            onClick = { onOpenShop(item.shop) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShopProfileDetailScreen(
    shop: Shop,
    distanceKm: Double?,
    products: List<com.example.domain.model.Product>,
    ratings: List<ShopRating>,
    buyerDisplayName: String,
    onBack: () -> Unit,
    onSubmitRating: (Int, String, () -> Unit) -> Unit
) {
    var showRateDialog by remember { mutableStateOf(false) }
    val avgRating = if (ratings.isNotEmpty()) ratings.map { it.stars.toDouble() }.average() else 0.0

    if (showRateDialog) {
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRateDialog = false },
            title = { Text("Rate ${shop.shopName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Posting as $buyerDisplayName", style = MaterialTheme.typography.bodySmall)
                    InteractiveRatingBar(selectedStars = stars, onSelectStars = { stars = it })
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Share your store experience") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("rating_comment_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSubmitRating(stars, comment) { showRateDialog = false } },
                    modifier = Modifier.testTag("submit_rating_button")
                ) {
                    Text("Submit Rating")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRateDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(shop.shopName) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("shop_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(50)) {
                                Text(
                                    shop.mainCategory,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                DistanceCalculator.formatDistance(distanceKm),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(shop.shopName, style = MaterialTheme.typography.headlineSmall)
                        if (shop.ownerName.isNotBlank()) {
                            Text("Owner: ${shop.ownerName}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(shop.shopAddress, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!shop.phone.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                Text(shop.phone, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (!shop.description.isNullOrBlank()) {
                            Text(shop.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        RatingStarsRow(rating = avgRating, count = ratings.size)

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "In-store purchase only — visit the shop address above directly. No online checkout fees.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            item {
                Text("Available Products (${products.size})", style = MaterialTheme.typography.titleLarge)
            }

            if (products.isEmpty()) {
                item {
                    Text("No active products listed by this shop right now.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                items(products, key = { it.id }) { product ->
                    BuyerProductCard(
                        product = product,
                        distanceKm = distanceKm,
                        onClick = {}
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Customer Ratings (${ratings.size})", style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = { showRateDialog = true },
                        modifier = Modifier.testTag("open_rate_shop_button")
                    ) {
                        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rate Shop")
                    }
                }
            }

            if (ratings.isEmpty()) {
                item {
                    Text(
                        "Be the first shopper to rate ${shop.shopName}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(ratings, key = { it.id }) { rating ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rating.buyerName, style = MaterialTheme.typography.titleMedium)
                                RatingStarsRow(rating = rating.stars.toDouble(), count = 1)
                            }
                            if (rating.comment.isNotBlank()) {
                                Text(rating.comment, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuyerAccountTab(
    userProfile: UserProfile?,
    onSwitchToSeller: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Buyer Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text(userProfile?.displayName ?: "Local Shopper", style = MaterialTheme.typography.headlineSmall)
                if (!userProfile?.email.isNullOrBlank()) {
                    Text(userProfile!!.email!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Customer access is 100% free. Your personal search history is private and never shared with shop owners.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedButton(
            onClick = onSwitchToSeller,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Filled.Storefront, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Switch to Shop Owner Mode")
        }

        TextButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().testTag("buyer_sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(6.dp))
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ManualLocationDialog(
    current: GeoPointData?,
    onDismiss: () -> Unit,
    onApply: (Double, Double, String) -> Unit
) {
    var latText by remember { mutableStateOf(current?.latitude?.toString() ?: "28.6139") }
    var lngText by remember { mutableStateOf(current?.longitude?.toString() ?: "77.2090") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Search Location Pin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter coordinates if GPS is disabled or testing a neighborhood:", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text("Latitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it },
                    label = { Text("Longitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                if (!error.isNullOrBlank()) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val lat = latText.trim().toDoubleOrNull()
                val lng = lngText.trim().toDoubleOrNull()
                if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    error = "Enter valid latitude (-90..90) and longitude (-180..180)."
                } else {
                    onApply(lat, lng, "Manual Pin")
                }
            }) {
                Text("Apply Pin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
