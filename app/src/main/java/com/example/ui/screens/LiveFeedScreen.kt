package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BloodRequest
import com.example.data.BloodType
import com.example.data.UiState
import com.example.data.UrgencyLevel
import com.example.data.UserProfile
import com.example.ui.components.BloodRequestCard
import com.example.ui.components.EmptyFeedArtwork
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.LivePulseDot

private enum class FeedFilter(val label: String) {
    ALL("All Live"),
    COMPATIBLE("Matches You"),
    CRITICAL("Critical"),
}

@Composable
fun LiveFeedScreen(
    profile: UserProfile,
    currentUserId: String,
    requestsState: UiState<List<BloodRequest>>,
    onToggleAvailability: (Boolean) -> Unit,
    onOpenRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(FeedFilter.ALL) }
    var selectedBloodType by remember { mutableStateOf<BloodType?>(null) }

    val allRequests = (requestsState as? UiState.Success)?.data.orEmpty()
    val matchingCount by remember(allRequests, profile.bloodType) {
        derivedStateOf {
            allRequests.count { req ->
                req.requesterId != currentUserId &&
                    BloodType.canDonateTo(profile.bloodTypeEnum, req.bloodTypeEnum)
            }
        }
    }
    val criticalCount by remember(allRequests) {
        derivedStateOf {
            allRequests.count { it.urgencyEnum == UrgencyLevel.CRITICAL }
        }
    }

    val filteredRequests by remember(allRequests, selectedFilter, selectedBloodType, profile.bloodType) {
        derivedStateOf {
            allRequests.filter { req ->
                val matchesFeed = when (selectedFilter) {
                    FeedFilter.ALL -> true
                    FeedFilter.COMPATIBLE -> req.requesterId != currentUserId &&
                        BloodType.canDonateTo(profile.bloodTypeEnum, req.bloodTypeEnum)
                    FeedFilter.CRITICAL -> req.urgencyEnum == UrgencyLevel.CRITICAL
                }
                val matchesType = selectedBloodType == null || req.bloodTypeEnum == selectedBloodType
                matchesFeed && matchesType
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hero live donor status card
        item(key = "hero_banner") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.surface,
                                )
                            )
                        )
                        .padding(18.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LivePulseDot(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "LIVE NETWORK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onToggleAvailability(!profile.available) }
                                    .testTag("availability_toggle_pill"),
                                shape = RoundedCornerShape(999.dp),
                                color = if (profile.available) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (profile.available) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Filled.Bolt
                                        },
                                        contentDescription = null,
                                        tint = if (profile.available) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (profile.available) "Available" else "Paused",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (profile.available) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier.size(58.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = profile.bloodType,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (matchingCount > 0) {
                                        "$matchingCount compatible request${if (matchingCount == 1) "" else "s"} open"
                                    } else {
                                        "Ready when someone needs ${profile.bloodType}"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${allRequests.size} active · $criticalCount critical · ${profile.city}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary filters
        item(key = "filter_row") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FeedFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("feed_filter_${filter.name.lowercase()}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedBloodType == null,
                        onClick = { selectedBloodType = null },
                        label = { Text("All types") },
                    )
                    BloodType.entries.forEach { bt ->
                        FilterChip(
                            selected = selectedBloodType == bt,
                            onClick = {
                                selectedBloodType = if (selectedBloodType == bt) null else bt
                            },
                            label = { Text(bt.code) },
                        )
                    }
                }
            }
        }

        when (requestsState) {
            is UiState.Loading -> {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item(key = "error") {
                    ErrorRetryCard(message = requestsState.message)
                }
            }
            is UiState.Success -> {
                if (filteredRequests.isEmpty()) {
                    item(key = "empty") {
                        EmptyFeedArtwork(
                            title = stringResource(R.string.empty_requests_title),
                            body = stringResource(R.string.empty_requests_body),
                        )
                    }
                } else {
                    items(filteredRequests, key = { it.id }) { request ->
                        BloodRequestCard(
                            request = request,
                            userBloodType = profile.bloodTypeEnum,
                            isOwnRequest = request.requesterId == currentUserId,
                            hasPledged = request.pledgedDonorIds.contains(currentUserId),
                            onClick = { onOpenRequest(request.id) },
                        )
                    }
                }
            }
        }
    }
}
