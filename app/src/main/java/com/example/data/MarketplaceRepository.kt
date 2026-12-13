package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.Product
import com.example.domain.model.SearchHistoryEntry
import com.example.domain.model.SellerPlanId
import com.example.domain.model.SellerSubscription
import com.example.domain.model.Shop
import com.example.domain.model.ShopImpression
import com.example.domain.model.ShopRating
import com.example.domain.model.StockStatus
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MarketplaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.handleListenerErrors(
        expectedUid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- USER PROFILE ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleListenerErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureUserProfile(
        role: UserRole,
        displayName: String,
        email: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val safeName = displayName.trim().ifBlank { "Local Market User" }.take(80)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!email.isNullOrBlank()) {
                    updates["email"] = email.take(120)
                }
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "role" to role.name,
                    "displayName" to safeName,
                    "email" to email?.take(120),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun switchUserRole(newRole: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "role" to newRole.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SELLER OPERATIONS (STRICTLY ISOLATED TO OWN SHOP & OWN PRODUCTS) ---

    fun observeMyShop(uid: String): Flow<Shop?> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "shops/$uid"
        emitAll(
            db.collection("shops").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleListenerErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun saveMyShop(
        ownerName: String,
        shopName: String,
        shopAddress: String,
        mainCategory: String,
        latitude: Double,
        longitude: Double,
        phone: String?,
        description: String?,
        active: Boolean = true
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "shops/$uid"
        return try {
            val cleanOwner = ownerName.trim()
            val cleanShop = shopName.trim()
            val cleanAddress = shopAddress.trim()
            require(cleanOwner.length in 2..60) { "Owner name must be 2–60 characters." }
            require(cleanShop.length in 2..80) { "Shop name must be 2–80 characters." }
            require(cleanAddress.length in 5..200) { "Shop address must be 5–200 characters." }
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Invalid GPS coordinates." }

            val docRef = db.collection("shops").document(uid)
            val existing = docRef.get().await()
            val cleanPhone = phone?.trim()?.takeIf { it.isNotBlank() }?.take(20)
            val cleanDesc = description?.trim()?.takeIf { it.isNotBlank() }?.take(300)

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "ownerName" to cleanOwner,
                    "shopName" to cleanShop,
                    "shopAddress" to cleanAddress,
                    "mainCategory" to mainCategory.take(40),
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhone != null) updates["phone"] = cleanPhone
                if (cleanDesc != null) updates["description"] = cleanDesc
                docRef.update(updates).await()

                // Sync denormalized shop info across seller's own products
                val myProducts = db.collection("products")
                    .whereEqualTo("ownerId", uid)
                    .get()
                    .await()
                if (!myProducts.isEmpty) {
                    val batch = db.batch()
                    for (doc in myProducts.documents) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "shopName" to cleanShop,
                                "shopAddress" to cleanAddress,
                                "latitude" to latitude,
                                "longitude" to longitude,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            } else {
                val payload = mapOf(
                    "ownerId" to uid,
                    "ownerName" to cleanOwner,
                    "shopName" to cleanShop,
                    "shopAddress" to cleanAddress,
                    "mainCategory" to mainCategory.take(40),
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "phone" to cleanPhone,
                    "description" to cleanDesc,
                    "activePlan" to "FREE_TRIAL",
                    "active" to active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMyProducts(uid: String): Flow<List<Product>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "products"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveProduct(
        productId: String?,
        shop: Shop,
        name: String,
        description: String,
        category: String,
        priceInr: Double,
        stockStatus: StockStatus,
        photoUrls: List<String>,
        tags: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val targetId = productId?.takeIf { it.isNotBlank() }
        val path = if (targetId != null) "products/$targetId" else "products"
        return try {
            val cleanName = name.trim()
            val cleanDesc = description.trim().take(400)
            require(cleanName.length in 2..100) { "Product name must be 2–100 characters." }
            require(priceInr in 0.0..10_000_000.0) { "Price must be between ₹0 and ₹1,00,00,000." }
            val boundedPhotos = photoUrls.take(4).filter { it.length <= 100_000 }
            val boundedTags = tags.map { it.trim().lowercase().take(32) }.filter { it.isNotBlank() }.take(10)

            val docRef = if (targetId != null) {
                db.collection("products").document(targetId)
            } else {
                db.collection("products").document()
            }

            if (targetId != null) {
                docRef.update(
                    mapOf(
                        "shopName" to shop.shopName,
                        "shopAddress" to shop.shopAddress,
                        "latitude" to shop.latitude,
                        "longitude" to shop.longitude,
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "category" to category.take(40),
                        "priceInr" to priceInr,
                        "available" to stockStatus.isAvailable,
                        "stockLabel" to stockStatus.name,
                        "photoUrls" to boundedPhotos,
                        "tags" to boundedTags,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerId" to uid,
                        "shopId" to uid,
                        "shopName" to shop.shopName,
                        "shopAddress" to shop.shopAddress,
                        "latitude" to shop.latitude,
                        "longitude" to shop.longitude,
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "category" to category.take(40),
                        "priceInr" to priceInr,
                        "available" to stockStatus.isAvailable,
                        "stockLabel" to stockStatus.name,
                        "photoUrls" to boundedPhotos,
                        "tags" to boundedTags,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProductAvailability(
        productId: String,
        stockStatus: StockStatus
    ): Result<Unit> {
        requireUserId()
        val path = "products/$productId"
        return try {
            db.collection("products").document(productId).update(
                mapOf(
                    "available" to stockStatus.isAvailable,
                    "stockLabel" to stockStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        requireUserId()
        val path = "products/$productId"
        return try {
            db.collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMyShopImpressions(uid: String): Flow<List<ShopImpression>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "shops/$uid/impressions"
        emitAll(
            db.collection("shops").document(uid).collection("impressions")
                .whereEqualTo("shopOwnerId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ShopImpression::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMySubscriptions(uid: String): Flow<List<SellerSubscription>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "users/$uid/subscriptions"
        emitAll(
            db.collection("users").document(uid).collection("subscriptions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SellerSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun activateSellerPlan(plan: SellerPlanId): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val subPath = "users/$uid/subscriptions/current"
        return try {
            val subRef = db.collection("users").document(uid).collection("subscriptions").document("current")
            val existing = subRef.get().await()
            if (existing.exists()) {
                subRef.update(
                    mapOf(
                        "planId" to plan.name,
                        "planName" to plan.title,
                        "priceInr" to plan.priceInr,
                        "durationLabel" to plan.durationLabel,
                        "status" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                subRef.set(
                    mapOf(
                        "userId" to uid,
                        "planId" to plan.name,
                        "planName" to plan.title,
                        "priceInr" to plan.priceInr,
                        "durationLabel" to plan.durationLabel,
                        "status" to "ACTIVE",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Update activePlan on shop document if shop already exists
            val shopRef = db.collection("shops").document(uid)
            val shopSnap = shopRef.get().await()
            if (shopSnap.exists()) {
                shopRef.update(
                    mapOf(
                        "activePlan" to plan.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, subPath)
            Result.failure(e)
        }
    }

    // --- BUYER OPERATIONS ---

    fun observeActiveShops(uid: String): Flow<List<Shop>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "shops"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAvailableProducts(uid: String): Flow<List<Product>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "products"
        emitAll(
            db.collection(path)
                .whereEqualTo("available", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeShopRatings(uid: String, shopId: String): Flow<List<ShopRating>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "shops/$shopId/ratings"
        emitAll(
            db.collection("shops").document(shopId).collection("ratings")
                .whereEqualTo("shopId", shopId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ShopRating::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun submitShopRating(
        shopId: String,
        buyerName: String,
        stars: Int,
        comment: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "shops/$shopId/ratings/$uid"
        return try {
            require(stars in 1..5) { "Rating must be between 1 and 5 stars." }
            val cleanName = buyerName.trim().ifBlank { "Local Shopper" }.take(60)
            val cleanComment = comment.trim().take(300)
            val docRef = db.collection("shops").document(shopId).collection("ratings").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "buyerName" to cleanName,
                        "stars" to stars,
                        "comment" to cleanComment,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "shopId" to shopId,
                        "buyerId" to uid,
                        "buyerName" to cleanName,
                        "stars" to stars,
                        "comment" to cleanComment,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordShopImpression(
        shop: Shop,
        eventType: String,
        productId: String? = null
    ): Result<Unit> {
        requireUserId()
        val path = "shops/${shop.id}/impressions"
        return try {
            val payload = mapOf(
                "shopId" to shop.id,
                "shopOwnerId" to shop.ownerId,
                "eventType" to eventType,
                "productId" to productId?.takeIf { it.isNotBlank() }?.take(128),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("shops").document(shop.id).collection("impressions")
                .document()
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeMySearchHistory(uid: String): Flow<List<SearchHistoryEntry>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid) { "Auth UID mismatch" }
        val path = "users/$uid/search_history"
        emitAll(
            db.collection("users").document(uid).collection("search_history")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SearchHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt }
                        .take(15)
                }
                .handleListenerErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun recordSearchHistory(
        queryText: String,
        category: String,
        searchType: String,
        radiusKm: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/search_history"
        return try {
            val cleanQuery = queryText.trim().take(120)
            val cleanCategory = category.trim().take(40)
            val safeRadius = radiusKm.coerceIn(1, 50)
            db.collection("users").document(uid).collection("search_history")
                .document()
                .set(
                    mapOf(
                        "userId" to uid,
                        "queryText" to cleanQuery,
                        "category" to cleanCategory,
                        "searchType" to searchType,
                        "radiusKm" to safeRadius,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSearchHistoryItem(searchId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/search_history/$searchId"
        return try {
            db.collection("users").document(uid).collection("search_history").document(searchId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
