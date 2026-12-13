package com.example.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ImageUtils
import com.example.domain.model.MarketplaceCategories
import com.example.domain.model.Product
import com.example.domain.model.SellerPlanId
import com.example.domain.model.SellerStats
import com.example.domain.model.Shop
import com.example.domain.model.ShopRating
import com.example.domain.model.StockStatus
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import kotlinx.coroutines.launch

private enum class SellerTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard),
    PRODUCTS("Products", Icons.Filled.Inventory2),
    PLANS("Plans", Icons.Filled.WorkspacePremium),
    SHOP("My Shop", Icons.Filled.Storefront)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerRootScreen(
    sellerViewModel: SellerViewModel,
    userProfile: UserProfile?,
    onSwitchToBuyer: () -> Unit,
    onSignOut: () -> Unit
) {
    val shopState by sellerViewModel.myShopState.collectAsStateWithLifecycle()
    val productsState by sellerViewModel.myProductsState.collectAsStateWithLifecycle()
    val stats by sellerViewModel.myStats.collectAsStateWithLifecycle()
    val ratings by sellerViewModel.myRatingsState.collectAsStateWithLifecycle()
    val isSaving by sellerViewModel.isSaving.collectAsStateWithLifecycle()
    val feedback by sellerViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val capturedGps by sellerViewModel.capturedGps.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(SellerTab.DASHBOARD) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductEditor by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            sellerViewModel.clearFeedback()
        }
    }

    val currentShop = (shopState as? UiState.Success)?.data

    if (showProductEditor && currentShop != null) {
        BackHandler {
            showProductEditor = false
            editingProduct = null
        }
        ProductEditorScreen(
            shop = currentShop,
            existingProduct = editingProduct,
            isSaving = isSaving,
            onCancel = {
                showProductEditor = false
                editingProduct = null
            },
            onSave = { name, desc, category, price, status, photos, tags ->
                sellerViewModel.saveProduct(
                    productId = editingProduct?.id,
                    shop = currentShop,
                    name = name,
                    description = desc,
                    category = category,
                    priceInr = price,
                    stockStatus = status,
                    photoUrls = photos,
                    tags = tags,
                    onSaved = {
                        showProductEditor = false
                        editingProduct = null
                    }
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
                            Text(
                                text = currentShop?.shopName?.ifBlank { "Seller Studio" } ?: "Seller Studio",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Shop Owner • ${userProfile?.displayName ?: "Merchant"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onSwitchToBuyer,
                            modifier = Modifier.testTag("switch_to_buyer_button")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Buyer")
                        }
                    }
                )
            },
            floatingActionButton = {
                if (currentTab == SellerTab.PRODUCTS && currentShop != null) {
                    FloatingActionButton(
                        onClick = {
                            editingProduct = null
                            showProductEditor = true
                        },
                        modifier = Modifier.testTag("add_product_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add product")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        SellerTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("seller_tab_${tab.name.lowercase()}")
                            )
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
                        SellerTab.entries.forEach { tab ->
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
                            SellerTab.DASHBOARD -> SellerDashboardTab(
                                shopState = shopState,
                                stats = stats,
                                ratings = ratings,
                                onSetupShop = { currentTab = SellerTab.SHOP },
                                onAddProduct = {
                                    if (currentShop != null) {
                                        editingProduct = null
                                        showProductEditor = true
                                    } else {
                                        currentTab = SellerTab.SHOP
                                    }
                                },
                                onManagePlans = { currentTab = SellerTab.PLANS }
                            )

                            SellerTab.PRODUCTS -> SellerProductsTab(
                                shop = currentShop,
                                productsState = productsState,
                                onSetupShop = { currentTab = SellerTab.SHOP },
                                onAddProduct = {
                                    editingProduct = null
                                    showProductEditor = true
                                },
                                onEditProduct = { product ->
                                    editingProduct = product
                                    showProductEditor = true
                                },
                                onToggleStock = { product, status ->
                                    sellerViewModel.updateAvailability(product.id, status)
                                },
                                onDeleteProduct = { product ->
                                    sellerViewModel.deleteProduct(product.id)
                                }
                            )

                            SellerTab.PLANS -> SellerSubscriptionsTab(
                                currentShop = currentShop,
                                isSaving = isSaving,
                                onSelectPlan = { plan -> sellerViewModel.activatePlan(plan) }
                            )

                            SellerTab.SHOP -> ShopProfileEditorTab(
                                currentShop = currentShop,
                                userProfile = userProfile,
                                capturedGps = capturedGps,
                                isSaving = isSaving,
                                onCaptureGps = { sellerViewModel.captureGpsLocation() },
                                onSaveShop = { owner, shopName, address, category, lat, lng, phone, desc ->
                                    sellerViewModel.saveShop(
                                        ownerName = owner,
                                        shopName = shopName,
                                        shopAddress = address,
                                        mainCategory = category,
                                        latitude = lat,
                                        longitude = lng,
                                        phone = phone,
                                        description = desc,
                                        onSaved = { currentTab = SellerTab.DASHBOARD }
                                    )
                                },
                                onSwitchToBuyer = onSwitchToBuyer,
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
private fun SellerDashboardTab(
    shopState: UiState<Shop?>,
    stats: SellerStats,
    ratings: List<ShopRating>,
    onSetupShop: () -> Unit,
    onAddProduct: () -> Unit,
    onManagePlans: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (shopState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        text = shopState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            is UiState.Success -> {
                val shop = shopState.data
                if (shop == null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Register Your Shop First", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "Add your owner name, shop address, GPS pin, and main category so nearby buyers (5–10 km) can find you.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = onSetupShop,
                                    modifier = Modifier.testTag("setup_shop_cta")
                                ) {
                                    Text("Set Up Shop Profile")
                                }
                            }
                        }
                    }
                } else {
                    item {
                        val activePlanEnum = SellerPlanId.fromRaw(shop.activePlan)
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(shop.shopName, style = MaterialTheme.typography.headlineSmall)
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondary,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = activePlanEnum?.shortBadge ?: "Free Trial",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${shop.mainCategory} • ${shop.shopAddress}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onAddProduct, modifier = Modifier.testTag("dashboard_add_product_btn")) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Upload Product")
                                    }
                                    OutlinedButton(onClick = onManagePlans) {
                                        Text("Plans")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Own Shop Private Stats Section
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Your Shop Stats", style = MaterialTheme.typography.titleLarge)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("Private", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Text(
                        text = "Only your own shop's metrics appear here. Competitor prices and personal customer search queries are strictly hidden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricBox(
                            label = "Shop Views",
                            value = stats.shopViews.toString(),
                            icon = Icons.Filled.Visibility,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricBox(
                            label = "Product Taps",
                            value = stats.productViews.toString(),
                            icon = Icons.Filled.Inventory2,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricBox(
                            label = "Active Items",
                            value = "${stats.activeListings}/${stats.totalListings}",
                            icon = Icons.Filled.CheckCircle,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricBox(
                            label = "Shop Rating",
                            value = if (stats.ratingCount > 0) String.format("%.1f★ (%d)", stats.avgRating, stats.ratingCount) else "New",
                            icon = Icons.Filled.Storefront,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (ratings.isNotEmpty()) {
            item {
                Text("Recent Customer Ratings", style = MaterialTheme.typography.titleLarge)
            }
            items(ratings.take(5), key = { it.id }) { rating ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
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

@Composable
private fun StatMetricBox(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SellerProductsTab(
    shop: Shop?,
    productsState: UiState<List<Product>>,
    onSetupShop: () -> Unit,
    onAddProduct: () -> Unit,
    onEditProduct: (Product) -> Unit,
    onToggleStock: (Product, StockStatus) -> Unit,
    onDeleteProduct: (Product) -> Unit
) {
    if (shop == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Set up your shop profile first", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "Buyers need your shop name, address, and GPS before you upload products.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onSetupShop) { Text("Register Shop") }
        }
        return
    }

    when (productsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(productsState.message, color = MaterialTheme.colorScheme.error)
        }

        is UiState.Success -> {
            val products = productsState.data
            if (products.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No products listed yet", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Upload photos, set your price in ₹, and toggle availability anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onAddProduct) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add First Product")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(products, key = { it.id }) { product ->
                        val status = StockStatus.fromRaw(product.stockLabel)
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProductPhotoImage(
                                        photoSource = product.photoUrls.firstOrNull(),
                                        contentDescription = product.name,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(product.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${formatInr(product.priceInr)} • ${product.category}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${product.photoUrls.size} photo(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onEditProduct(product) }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${product.name}")
                                    }
                                    IconButton(onClick = { onDeleteProduct(product) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete ${product.name}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StockStatus.entries.forEach { option ->
                                        FilterChip(
                                            selected = status == option,
                                            onClick = { onToggleStock(product, option) },
                                            label = { Text(option.label) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorScreen(
    shop: Shop,
    existingProduct: Product?,
    isSaving: Boolean,
    onCancel: () -> Unit,
    onSave: (String, String, String, Double, StockStatus, List<String>, List<String>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(existingProduct?.name.orEmpty()) }
    var description by remember { mutableStateOf(existingProduct?.description.orEmpty()) }
    var category by remember { mutableStateOf(existingProduct?.category ?: shop.mainCategory) }
    var priceText by remember {
        mutableStateOf(
            if (existingProduct != null && existingProduct.priceInr > 0) {
                if (existingProduct.priceInr % 1.0 == 0.0) existingProduct.priceInr.toInt().toString()
                else existingProduct.priceInr.toString()
            } else ""
        )
    }
    var stockStatus by remember {
        mutableStateOf(StockStatus.fromRaw(existingProduct?.stockLabel))
    }
    var tagsText by remember { mutableStateOf(existingProduct?.tags?.joinToString(", ").orEmpty()) }
    val photos = remember {
        mutableStateListOf<String>().apply {
            addAll(existingProduct?.photoUrls.orEmpty())
        }
    }
    var isProcessingImages by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingImages = true
                for (uri in uris) {
                    if (photos.size >= 4) break
                    val encoded = ImageUtils.uriToCompressedDataUri(context, uri)
                    if (encoded != null) photos.add(encoded)
                }
                isProcessingImages = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existingProduct == null) "Upload Product" else "Edit Product") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Product Photos (up to 4)", style = MaterialTheme.typography.titleMedium)

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    OutlinedButton(
                        onClick = {
                            multiPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = photos.size < 4 && !isProcessingImages,
                        modifier = Modifier
                            .height(88.dp)
                            .testTag("pick_product_photos_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (isProcessingImages) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Add Photos", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                items(photos.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        ProductPhotoImage(
                            photoSource = photos[index],
                            contentDescription = "Product photo ${index + 1}",
                            modifier = Modifier.fillMaxSize()
                        )
                        IconButton(
                            onClick = { photos.removeAt(index) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(28.dp)
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remove photo",
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Product Name*") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("product_name_input")
            )

            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Price (₹ INR)*") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("product_price_input")
            )

            Text("Category", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MarketplaceCategories.all.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }

            Text("Availability", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StockStatus.entries.forEach { st ->
                    FilterChip(
                        selected = stockStatus == st,
                        onClick = { stockStatus = st },
                        label = { Text(st.label) }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (size, weight, brand)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Search Keywords (comma-separated)") },
                placeholder = { Text("e.g. mango, organic, fresh") },
                modifier = Modifier.fillMaxWidth()
            )

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    val parsedPrice = priceText.trim().toDoubleOrNull()
                    when {
                        name.trim().length < 2 -> validationError = "Enter a valid product name (at least 2 characters)."
                        parsedPrice == null || parsedPrice < 0.0 -> validationError = "Enter a valid price in ₹."
                        else -> {
                            validationError = null
                            val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            onSave(name, description, category, parsedPrice, stockStatus, photos.toList(), tags)
                        }
                    }
                },
                enabled = !isSaving && !isProcessingImages,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_product_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(if (existingProduct == null) "Publish Product" else "Save Changes")
                }
            }
        }
    }
}

@Composable
private fun SellerSubscriptionsTab(
    currentShop: Shop?,
    isSaving: Boolean,
    onSelectPlan: (SellerPlanId) -> Unit
) {
    val activePlan = SellerPlanId.fromRaw(currentShop?.activePlan)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Seller Growth Plans", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Buyers use Local Market 100% free. Choose a simple seller plan to showcase your store to nearby shoppers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "Plan preview mode: selecting a plan updates your store tier immediately. Connect Google Play Billing for live subscription charges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        items(SellerPlanId.entries) { plan ->
            val isActive = activePlan == plan
            Card(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(
                    width = if (isActive || plan.isFeatured) 2.dp else 1.dp,
                    color = when {
                        isActive -> MaterialTheme.colorScheme.secondary
                        plan.isFeatured -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(plan.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = plan.shortBadge,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (plan.isFeatured) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "POPULAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    plan.highlights.forEach { bullet ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(bullet, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Button(
                        onClick = { onSelectPlan(plan) },
                        enabled = !isSaving && !isActive,
                        modifier = Modifier.fillMaxWidth().testTag("select_plan_${plan.name.lowercase()}")
                    ) {
                        Text(if (isActive) "Current Active Plan" else "Activate ${plan.shortBadge}")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShopProfileEditorTab(
    currentShop: Shop?,
    userProfile: UserProfile?,
    capturedGps: com.example.domain.model.GeoPointData?,
    isSaving: Boolean,
    onCaptureGps: () -> Unit,
    onSaveShop: (String, String, String, String, Double, Double, String?, String?) -> Unit,
    onSwitchToBuyer: () -> Unit,
    onSignOut: () -> Unit
) {
    var ownerName by remember(currentShop, userProfile) {
        mutableStateOf(currentShop?.ownerName ?: userProfile?.displayName.orEmpty())
    }
    var shopName by remember(currentShop) { mutableStateOf(currentShop?.shopName.orEmpty()) }
    var shopAddress by remember(currentShop) { mutableStateOf(currentShop?.shopAddress.orEmpty()) }
    var mainCategory by remember(currentShop) {
        mutableStateOf(currentShop?.mainCategory ?: MarketplaceCategories.all.first())
    }
    var phone by remember(currentShop) { mutableStateOf(currentShop?.phone.orEmpty()) }
    var description by remember(currentShop) { mutableStateOf(currentShop?.description.orEmpty()) }
    var latText by remember(currentShop, capturedGps) {
        mutableStateOf(
            (capturedGps?.latitude ?: currentShop?.latitude)?.takeIf { it != 0.0 }?.toString().orEmpty()
        )
    }
    var lngText by remember(currentShop, capturedGps) {
        mutableStateOf(
            (capturedGps?.longitude ?: currentShop?.longitude)?.takeIf { it != 0.0 }?.toString().orEmpty()
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            onCaptureGps()
        } else {
            validationError = "Location permission denied. You can enter GPS coordinates manually."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (currentShop == null) "Register Your Shop" else "Edit Shop Profile",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = ownerName,
            onValueChange = { ownerName = it },
            label = { Text("Owner Name*") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("shop_owner_name_input")
        )
        OutlinedTextField(
            value = shopName,
            onValueChange = { shopName = it },
            label = { Text("Shop Name*") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("shop_name_input")
        )
        OutlinedTextField(
            value = shopAddress,
            onValueChange = { shopAddress = it },
            label = { Text("Shop Address*") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("shop_address_input")
        )

        Text("Main Category*", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MarketplaceCategories.all.forEach { cat ->
                FilterChip(
                    selected = mainCategory == cat,
                    onClick = { mainCategory = cat },
                    label = { Text(cat) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Shop GPS Location*", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                },
                modifier = Modifier.testTag("capture_shop_gps_button")
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Use Current GPS")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = latText,
                onValueChange = { latText = it },
                label = { Text("Latitude") },
                placeholder = { Text("e.g. 28.6139") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = lngText,
                onValueChange = { lngText = it },
                label = { Text("Longitude") },
                placeholder = { Text("e.g. 77.2090") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Contact Phone (optional)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("About Your Shop (optional)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        if (!validationError.isNullOrBlank()) {
            Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val lat = latText.trim().toDoubleOrNull()
                val lng = lngText.trim().toDoubleOrNull()
                when {
                    ownerName.trim().length < 2 -> validationError = "Owner name must be at least 2 characters."
                    shopName.trim().length < 2 -> validationError = "Shop name must be at least 2 characters."
                    shopAddress.trim().length < 5 -> validationError = "Enter a full shop address (min 5 characters)."
                    lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0 ->
                        validationError = "Capture GPS or enter valid Latitude & Longitude."
                    else -> {
                        validationError = null
                        onSaveShop(ownerName, shopName, shopAddress, mainCategory, lat, lng, phone, description)
                    }
                }
            },
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_shop_button")
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Save Shop Profile")
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = onSwitchToBuyer,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Switch to Buyer Mode")
        }

        TextButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().testTag("seller_sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(6.dp))
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
        }
    }
}
