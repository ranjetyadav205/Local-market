package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val displayTitle: String, val subtitle: String) {
    BUYER(
        displayTitle = "I want to Buy Something",
        subtitle = "Discover nearby shops (5–10 km), search by photo or category, compare local availability."
    ),
    SELLER(
        displayTitle = "I am a Shop Owner",
        subtitle = "List your storefront, upload product photos, manage prices & stock, track your shop's stats."
    );

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: BUYER
    }
}

enum class StockStatus(val label: String, val isAvailable: Boolean) {
    IN_STOCK("In Stock", true),
    LIMITED("Limited Stock", true),
    OUT_OF_STOCK("Out of Stock", false);

    companion object {
        fun fromRaw(raw: String?): StockStatus =
            entries.firstOrNull { it.name == raw } ?: IN_STOCK
    }
}

enum class SellerPlanId(
    val title: String,
    val priceInr: Int,
    val durationLabel: String,
    val shortBadge: String,
    val highlights: List<String>,
    val isFeatured: Boolean = false
) {
    MONTHLY_99(
        title = "Starter Monthly",
        priceInr = 99,
        durationLabel = "1 month",
        shortBadge = "₹99 / month",
        highlights = listOf(
            "Unlimited product listings",
            "Up to 4 photos per product",
            "GPS neighborhood discovery"
        )
    ),
    HALF_YEAR_499(
        title = "Half-Year Value",
        priceInr = 499,
        durationLabel = "6 months",
        shortBadge = "₹499 / 6 months",
        highlights = listOf(
            "Save ₹95 vs monthly",
            "AI photo-search tag boost",
            "Private shop view analytics"
        )
    ),
    YEARLY_999(
        title = "Annual Pro",
        priceInr = 999,
        durationLabel = "1 year",
        shortBadge = "₹999 / 1 year",
        highlights = listOf(
            "Best value — ₹83/month",
            "Verified local shop badge",
            "Priority 5–10 km placement"
        ),
        isFeatured = true
    ),
    LIFETIME_5999(
        title = "Lifetime Founder",
        priceInr = 5999,
        durationLabel = "Lifetime",
        shortBadge = "₹5,999 lifetime",
        highlights = listOf(
            "One-time fee, zero renewals",
            "All future seller tools & iOS sync",
            "Founder storefront highlight"
        )
    );

    companion object {
        fun fromRaw(raw: String?): SellerPlanId? =
            entries.firstOrNull { it.name == raw }
    }
}

object MarketplaceCategories {
    val all = listOf(
        "Groceries",
        "Electronics",
        "Fashion",
        "Home & Kitchen",
        "Pharmacy",
        "Hardware",
        "Bakery & Sweets",
        "Stationery",
        "Beauty",
        "Sports & Toys"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = UserRole.BUYER.name,
    val displayName: String = "",
    val email: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val shopName: String = "",
    val shopAddress: String = "",
    val mainCategory: String = MarketplaceCategories.all.first(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val phone: String? = null,
    val description: String? = null,
    val activePlan: String = "FREE_TRIAL",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val shopAddress: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val name: String = "",
    val description: String = "",
    val category: String = MarketplaceCategories.all.first(),
    val priceInr: Double = 0.0,
    val available: Boolean = true,
    val stockLabel: String = StockStatus.IN_STOCK.name,
    val photoUrls: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopRating(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val buyerId: String = "",
    val buyerName: String = "",
    val stars: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopImpression(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val eventType: String = "SHOP_VIEW",
    val productId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SearchHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val queryText: String = "",
    val category: String = "",
    val searchType: String = "TEXT",
    val radiusKm: Long = 10L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SellerSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planId: String = SellerPlanId.MONTHLY_99.name,
    val planName: String = SellerPlanId.MONTHLY_99.title,
    val priceInr: Long = SellerPlanId.MONTHLY_99.priceInr.toLong(),
    val durationLabel: String = SellerPlanId.MONTHLY_99.durationLabel,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PhotoSearchAnalysis(
    val itemName: String,
    val category: String,
    val keywords: List<String>,
    val summary: String
)

data class ShopWithDistance(
    val shop: Shop,
    val distanceKm: Double?,
    val avgRating: Double = 0.0,
    val ratingCount: Int = 0
)

data class ProductWithDistance(
    val product: Product,
    val distanceKm: Double?
)

data class SellerStats(
    val shopViews: Int = 0,
    val productViews: Int = 0,
    val totalListings: Int = 0,
    val activeListings: Int = 0,
    val avgRating: Double = 0.0,
    val ratingCount: Int = 0
)

data class GeoPointData(
    val latitude: Double,
    val longitude: Double,
    val sourceLabel: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
