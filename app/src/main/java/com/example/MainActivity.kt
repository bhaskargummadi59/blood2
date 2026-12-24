package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Bloodtype
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MedicalInformation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.BloodType
import com.example.data.PulseDropRepository
import com.example.data.UiState
import com.example.ui.PulseDropViewModel
import com.example.ui.RequestDetailViewModel
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.PulseDropMark
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompatibilitySheet
import com.example.ui.screens.CreateRequestSheet
import com.example.ui.screens.DonorsScreen
import com.example.ui.screens.LiveFeedScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.RequestDetailScreen
import com.example.ui.theme.PulseDropTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseDropTheme {
                PulseDropRoot()
            }
        }
    }
}

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    LIVE_FEED(R.string.nav_pulse, Icons.Filled.Bloodtype, Icons.Outlined.Bloodtype, "nav_live_feed"),
    DONORS(R.string.nav_donors, Icons.Filled.Group, Icons.Outlined.Group, "nav_donors"),
    ACTIVITY(R.string.nav_activity, Icons.Filled.History, Icons.Outlined.History, "nav_activity"),
}

@Composable
private fun PulseDropRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        key(user.uid) {
            AuthenticatedApp(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName.orEmpty(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    defaultDisplayName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: PulseDropViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirebaseFirestore.getInstance(
                    app.getString(R.string.firestore_database_id)
                )
                PulseDropViewModel(PulseDropRepository(db), currentUserId)
            }
        },
    )

    val profileState by mainViewModel.userProfileState.collectAsStateWithLifecycle()
    val activeRequestsState by mainViewModel.activeRequestsState.collectAsStateWithLifecycle()
    val myRequestsState by mainViewModel.myRequestsState.collectAsStateWithLifecycle()
    val myPledgedRequestsState by mainViewModel.myPledgedRequestsState.collectAsStateWithLifecycle()
    val donorsState by mainViewModel.donorsState.collectAsStateWithLifecycle()
    val isSaving by mainViewModel.isSaving.collectAsStateWithLifecycle()
    val feedback by mainViewModel.feedbackMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.LIVE_FEED) }
    var selectedRequestId by remember { mutableStateOf<String?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showCompatibilitySheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.consumeFeedback()
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ErrorRetryCard(message = pState.message)
            }
        }
        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || editingProfile) {
                ProfileSetupScreen(
                    existingProfile = profile,
                    defaultDisplayName = defaultDisplayName,
                    isSaving = isSaving,
                    allowBack = profile != null,
                    onBack = { editingProfile = false },
                    onSave = { name, bloodType, city, phone, available ->
                        mainViewModel.saveProfile(
                            existing = profile,
                            displayName = name,
                            bloodType = bloodType,
                            city = city,
                            phone = phone,
                            available = available,
                            onSaved = { editingProfile = false },
                        )
                    },
                )
            } else if (selectedRequestId != null) {
                val reqId = selectedRequestId!!
                val detailViewModel: RequestDetailViewModel = viewModel(
                    key = "${currentUserId}_$reqId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val db = FirebaseFirestore.getInstance(
                                app.getString(R.string.firestore_database_id)
                            )
                            RequestDetailViewModel(
                                repository = PulseDropRepository(db),
                                currentUserId = currentUserId,
                                requestId = reqId,
                            )
                        }
                    },
                )
                RequestDetailScreen(
                    viewModel = detailViewModel,
                    profile = profile,
                    onBack = { selectedRequestId = null },
                )
            } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PulseDropMark(size = 32.dp)
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showCompatibilitySheet = true },
                                    modifier = Modifier.testTag("topbar_compatibility_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MedicalInformation,
                                        contentDescription = "Blood compatibility guide",
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                        )
                    },
                    floatingActionButton = {
                        ExtendedFloatingActionButton(
                            onClick = { showCreateSheet = true },
                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.action_request_blood)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_request_blood"),
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Crossfade(
                        targetState = currentTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        label = "main_tab",
                    ) { tab ->
                        when (tab) {
                            MainTab.LIVE_FEED -> LiveFeedScreen(
                                profile = profile,
                                currentUserId = currentUserId,
                                requestsState = activeRequestsState,
                                onToggleAvailability = mainViewModel::toggleAvailability,
                                onOpenRequest = { selectedRequestId = it },
                            )
                            MainTab.DONORS -> DonorsScreen(
                                currentUserId = currentUserId,
                                donorsState = donorsState,
                                onOpenCompatibilityGuide = { showCompatibilitySheet = true },
                            )
                            MainTab.ACTIVITY -> ActivityScreen(
                                profile = profile,
                                currentUserId = currentUserId,
                                myRequestsState = myRequestsState,
                                myPledgedRequestsState = myPledgedRequestsState,
                                onEditProfile = { editingProfile = true },
                                onSignOut = {
                                    signOut(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                    )
                                },
                                onOpenRequest = { selectedRequestId = it },
                            )
                        }
                    }
                }

                if (showCreateSheet) {
                    CreateRequestSheet(
                        defaultCity = profile.city,
                        isSaving = isSaving,
                        onDismiss = { showCreateSheet = false },
                        onSubmit = { draft ->
                            mainViewModel.createBloodRequest(
                                profile = profile,
                                draft = draft,
                                onCreated = { newId ->
                                    showCreateSheet = false
                                    selectedRequestId = newId
                                },
                            )
                        },
                    )
                }

                if (showCompatibilitySheet) {
                    CompatibilitySheet(
                        initialBloodType = BloodType.fromCode(profile.bloodType),
                        onDismiss = { showCompatibilitySheet = false },
                    )
                }
            }
        }
    }
}
