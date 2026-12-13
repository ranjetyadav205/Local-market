package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.AiPhotoSearchRepository
import com.example.data.LocationProvider
import com.example.data.MarketplaceRepository
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.domain.model.UiState
import com.example.domain.model.UserRole
import com.example.ui.BuyerRootScreen
import com.example.ui.BuyerViewModel
import com.example.ui.OnboardingAuthFlow
import com.example.ui.SellerRootScreen
import com.example.ui.SellerViewModel
import com.example.ui.SessionViewModel
import com.example.ui.theme.LocalMarketTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before setContent, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            LocalMarketTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var selectedOnboardingRole by remember { mutableStateOf(UserRole.BUYER) }
    var autoSignInAttempted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!autoSignInAttempted && Firebase.auth.currentUser == null) {
            autoSignInAttempted = true
            kotlinx.coroutines.delay(700)
            if (Firebase.auth.currentUser == null) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {},
                    onUnauthenticated = {},
                    scope = scope
                )
            }
        }
    }

    val user = currentUser
    if (user == null) {
        OnboardingAuthFlow(
            selectedRole = selectedOnboardingRole,
            onRoleSelected = { role -> selectedOnboardingRole = role },
            onAuthSuccess = {}
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedMarketplaceShell(
                currentUserId = uid,
                initialRole = selectedOnboardingRole,
                displayName = user.displayName ?: "Local Market User",
                email = user.email,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedMarketplaceShell(
    currentUserId: String,
    initialRole: UserRole,
    displayName: String,
    email: String?,
    onSignOut: () -> Unit
) {
    val sessionViewModel: SessionViewModel = viewModel(
        key = "session_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                SessionViewModel(
                    repository = MarketplaceRepository(db),
                    currentUserId = currentUserId,
                    initialRole = initialRole,
                    displayName = displayName,
                    email = email
                )
            }
        }
    )

    val profileState by sessionViewModel.userProfileState.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is UiState.Success -> {
            val profile = state.data
            val activeRole = UserRole.fromRaw(profile?.role ?: initialRole.name)

            when (activeRole) {
                UserRole.SELLER -> {
                    val sellerViewModel: SellerViewModel = viewModel(
                        key = "seller_$currentUserId",
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val dbId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(dbId)
                                SellerViewModel(
                                    repository = MarketplaceRepository(db),
                                    locationProvider = LocationProvider(app),
                                    currentUserId = currentUserId
                                )
                            }
                        }
                    )
                    SellerRootScreen(
                        sellerViewModel = sellerViewModel,
                        userProfile = profile,
                        onSwitchToBuyer = { sessionViewModel.switchRole(UserRole.BUYER) },
                        onSignOut = onSignOut
                    )
                }

                UserRole.BUYER -> {
                    val buyerViewModel: BuyerViewModel = viewModel(
                        key = "buyer_$currentUserId",
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val dbId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(dbId)
                                BuyerViewModel(
                                    repository = MarketplaceRepository(db),
                                    aiPhotoSearchRepository = AiPhotoSearchRepository(),
                                    locationProvider = LocationProvider(app),
                                    currentUserId = currentUserId
                                )
                            }
                        }
                    )
                    BuyerRootScreen(
                        buyerViewModel = buyerViewModel,
                        userProfile = profile,
                        onSwitchToSeller = { sessionViewModel.switchRole(UserRole.SELLER) },
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}
