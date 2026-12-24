package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.BloodRequest
import com.example.data.BloodType
import com.example.data.CoordinationMessage
import com.example.data.DonorPledge
import com.example.data.PledgeStatus
import com.example.data.RequestStatus
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatRelativeTime
import com.example.ui.RequestDetailViewModel
import com.example.ui.components.BloodTypeBadge
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.StatusPill
import com.example.ui.components.UrgencyPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestDetailScreen(
    viewModel: RequestDetailViewModel,
    profile: UserProfile,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val requestState by viewModel.requestState.collectAsStateWithLifecycle()
    val pledgesState by viewModel.pledgesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val selectedDonorId by viewModel.selectedDonorId.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showPledgeSheet by remember { mutableStateOf(false) }
    var messageDraft by remember { mutableStateOf("") }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeFeedback()
    }

    val request = (requestState as? UiState.Success)?.data
    val pledges = (pledgesState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    val isRequester = request?.requesterId == viewModel.currentUserId
    val myPledge = pledges.firstOrNull { it.donorId == viewModel.currentUserId }
    val activeThreadDonorId = when {
        request == null -> null
        isRequester -> selectedDonorId ?: pledges.firstOrNull()?.donorId
        myPledge != null -> viewModel.currentUserId
        else -> null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Request Details") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            if (request != null && activeThreadDonorId != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = messageDraft,
                            onValueChange = { if (it.length <= 400) messageDraft = it },
                            placeholder = { Text("Message to coordinate arrival...") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input"),
                            shape = RoundedCornerShape(20.dp),
                        )
                        FilledIconButton(
                            onClick = {
                                val text = messageDraft.trim()
                                if (text.isNotEmpty()) {
                                    viewModel.sendMessage(
                                        request = request,
                                        donorId = activeThreadDonorId,
                                        senderName = profile.displayName,
                                        text = text,
                                        onSent = { messageDraft = "" },
                                    )
                                }
                            },
                            enabled = messageDraft.isNotBlank(),
                            modifier = Modifier.testTag("send_message_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        when (requestState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(innerPadding)) {
                    ErrorRetryCard(message = (requestState as UiState.Error).message)
                }
            }
            is UiState.Success -> {
                if (request == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "This blood request is no longer available.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Summary Header
                        item(key = "header") {
                            RequestSummaryCard(
                                request = request,
                                userBloodType = profile.bloodTypeEnum,
                                isRequester = isRequester,
                            )
                        }

                        // Action panel
                        item(key = "actions") {
                            if (isRequester) {
                                RequesterActionCard(
                                    request = request,
                                    isBusy = isBusy,
                                    onMarkFulfilled = { viewModel.closeRequest(RequestStatus.FULFILLED) },
                                    onCancel = { viewModel.closeRequest(RequestStatus.CANCELLED) },
                                )
                            } else {
                                DonorActionCard(
                                    request = request,
                                    myPledge = myPledge,
                                    isBusy = isBusy,
                                    onPledgeClick = { showPledgeSheet = true },
                                    onUpdateStatus = { status -> viewModel.updateMyPledgeStatus(status) },
                                    onWithdraw = { viewModel.withdraw(request) },
                                )
                            }
                        }

                        // Requester's live pledged donors list
                        if (isRequester) {
                            item(key = "pledges_header") {
                                Text(
                                    text = "Pledged Donors (${pledges.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            if (pledges.isEmpty()) {
                                item(key = "no_pledges") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Text(
                                            text = "Waiting for compatible donors to pledge. This screen updates automatically in real time.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(16.dp),
                                        )
                                    }
                                }
                            } else {
                                items(pledges, key = { it.donorId }) { pledge ->
                                    PledgeRowCard(
                                        pledge = pledge,
                                        selected = pledge.donorId == activeThreadDonorId,
                                        requestActive = request.statusEnum.active,
                                        isBusy = isBusy,
                                        onSelectThread = { viewModel.selectDonorThread(pledge.donorId) },
                                        onConfirmDonation = { viewModel.confirmDonation(request, pledge) },
                                    )
                                }
                            }
                        }

                        // Private 1-to-1 Coordination Thread
                        if (activeThreadDonorId != null) {
                            item(key = "chat_header") {
                                val peerName = if (isRequester) {
                                    pledges.firstOrNull { it.donorId == activeThreadDonorId }?.donorName ?: "Donor"
                                } else {
                                    request.requesterName
                                }
                                Text(
                                    text = "Private Coordination · $peerName",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }

                            if (messages.isEmpty()) {
                                item(key = "chat_empty") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Text(
                                            text = "Share arrival gate, blood bank desk number, or ETA updates here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(14.dp),
                                        )
                                    }
                                }
                            } else {
                                items(messages, key = { it.id }) { msg ->
                                    MessageBubble(
                                        message = msg,
                                        isMine = msg.senderId == viewModel.currentUserId,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPledgeSheet && request != null) {
        PledgeModalSheet(
            request = request,
            isBusy = isBusy,
            onDismiss = { showPledgeSheet = false },
            onConfirm = { eta, note ->
                viewModel.pledge(request, profile, eta, note)
                showPledgeSheet = false
            },
        )
    }
}

@Composable
private fun RequestSummaryCard(
    request: BloodRequest,
    userBloodType: BloodType,
    isRequester: Boolean,
) {
    val needed = request.unitsNeeded.coerceAtLeast(1L)
    val progress = ((request.unitsFulfilled + request.unitsPledged).toFloat() / needed.toFloat())
        .coerceIn(0f, 1f)
    val compatible = !isRequester && BloodType.canDonateTo(userBloodType, request.bloodTypeEnum)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                BloodTypeBadge(bloodType = request.bloodType, size = 60.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UrgencyPill(urgency = request.urgencyEnum)
                        StatusPill(status = request.statusEnum)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = request.caseLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${request.componentEnum.label} · Posted ${formatRelativeTime(request.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (compatible && request.statusEnum.active) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Your ${userBloodType.code} blood is compatible with this patient.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.LocalHospital, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = request.hospital, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = request.city, style = MaterialTheme.typography.bodyMedium)
            }
            if (request.instructions.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = request.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${request.unitsPledged} pledged · ${request.unitsFulfilled} donated of $needed unit${if (needed == 1L) "" else "s"} needed",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DonorActionCard(
    request: BloodRequest,
    myPledge: DonorPledge?,
    isBusy: Boolean,
    onPledgeClick: () -> Unit,
    onUpdateStatus: (PledgeStatus) -> Unit,
    onWithdraw: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when {
                myPledge != null -> {
                    Text(
                        text = "Your pledge · ${myPledge.statusEnum.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = "ETA: ${myPledge.etaLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (myPledge.statusEnum != PledgeStatus.DONATED) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                PledgeStatus.PLEDGED,
                                PledgeStatus.ON_THE_WAY,
                                PledgeStatus.ARRIVED,
                            ).forEach { st ->
                                FilterChip(
                                    selected = myPledge.statusEnum == st,
                                    onClick = { onUpdateStatus(st) },
                                    label = { Text(st.label) },
                                    enabled = !isBusy,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onWithdraw,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_pledge_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(stringResource(R.string.action_withdraw))
                        }
                    }
                }
                !request.statusEnum.active -> {
                    Text(
                        text = "This request is ${request.statusEnum.label.lowercase()}. Thank you for checking in!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    Button(
                        onClick = onPledgeClick,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pledge_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.action_pledge),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequesterActionCard(
    request: BloodRequest,
    isBusy: Boolean,
    onMarkFulfilled: () -> Unit,
    onCancel: () -> Unit,
) {
    if (!request.statusEnum.active) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onMarkFulfilled,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("mark_fulfilled_button"),
            ) {
                Text("Mark Fulfilled")
            }
            OutlinedButton(
                onClick = onCancel,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("cancel_request_button"),
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun PledgeRowCard(
    pledge: DonorPledge,
    selected: Boolean,
    requestActive: Boolean,
    isBusy: Boolean,
    onSelectThread: () -> Unit,
    onConfirmDonation: () -> Unit,
) {
    Surface(
        onClick = onSelectThread,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BloodTypeBadge(
                    bloodType = pledge.donorBloodType,
                    size = 44.dp,
                    emphasized = pledge.statusEnum == PledgeStatus.DONATED,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pledge.donorName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${pledge.statusEnum.label} · ETA: ${pledge.etaLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pledge.note.isNotBlank()) {
                        Text(
                            text = pledge.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (requestActive && pledge.statusEnum != PledgeStatus.DONATED) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onConfirmDonation,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                    ),
                ) {
                    Text("Confirm Donation Received")
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: CoordinationMessage,
    isMine: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 290.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp,
            ),
            color = if (isMine) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMine) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${if (isMine) "You" else message.senderName} · ${formatRelativeTime(message.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMine) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PledgeModalSheet(
    request: BloodRequest,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (etaLabel: String, note: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val etaChoices = listOf("20 mins", "45 mins", "1 hour", "Today")
    var selectedEta by remember { mutableStateOf("45 mins") }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Pledge 1 unit (${request.bloodType})",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${request.hospital} · ${request.city}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text("Estimated arrival", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                etaChoices.forEach { eta ->
                    FilterChip(
                        selected = selectedEta == eta,
                        onClick = { selectedEta = eta },
                        label = { Text(eta) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 160) note = it },
                label = { Text("Arrival note (optional)") },
                placeholder = { Text("e.g., Leaving now, will check in at blood bank") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = { onConfirm(selectedEta, note) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_pledge_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = "Confirm Pledge",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}
