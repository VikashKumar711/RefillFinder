package com.example.myapplication

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefillFinderScreen(
    viewModel: RefillFinderViewModel,
    state: RefillUiState,
    onOpenAdminPanel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var stationToReportBroken by remember { mutableStateOf<WaterRefillerStation?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            viewModel.fetchLiveGpsLocation(context)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setHourlyReminderEnabled(true)
        }
    }

    LaunchedEffect(Unit) {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = "Water Icon",
                            tint = Color(0xFF0288D1),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("LPU RefillFinder", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                text = state.userProfile?.email ?: "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                },
                actions = {
                    if (onOpenAdminPanel != null) {
                        TextButton(onClick = onOpenAdminPanel) {
                            Text("Admin")
                        }
                    }
                    IconButton(onClick = { viewModel.logout() }) {
                        Icon(Icons.Default.Logout, contentDescription = "Logout")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Feedback confirmation banner
            if (!state.statusBannerMessage.isNullOrBlank()) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.statusBannerMessage,
                                fontSize = 13.sp,
                                color = Color(0xFF0D47A1),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearBannerMessage() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 1. LIVE GPS CARD
            item {
                Spacer(modifier = Modifier.height(2.dp))
                LiveGpsLocationCard(
                    lat = state.liveLat,
                    lng = state.liveLng,
                    detectedBlock = state.detectedNearestBlock,
                    isGpsActive = state.isGpsActive,
                    onRefreshGps = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
            }

            // 2. HYDRATION SLOGAN CARDS
            item {
                HydrationSloganCarousel()
            }

            // 3. DAILY ADEQUATE WATER GOAL & HOURLY NOTIFICATION CARD (100ml - 200ml)
            state.userProfile?.let { profile ->
                item {
                    DailyHydrationGoalCard(
                        userProfile = profile,
                        dailyTargetMl = state.dailyWaterTargetMl,
                        consumedMl = state.consumedWaterMl,
                        hourlyReminderEnabled = state.hourlyReminderEnabled,
                        reminderSipMl = state.reminderSipMl,
                        onLogWater = { viewModel.logWaterIntake(it) },
                        onResetWater = { viewModel.resetDailyWaterIntake() },
                        onToggleReminder = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setHourlyReminderEnabled(enabled)
                            }
                        },
                        onChangeSipAmount = { viewModel.updateReminderSipAmount(it) },
                        onTestNotification = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            viewModel.triggerTestHydrationNotification()
                        }
                    )
                }
            }

            // 4. SINGLE FILTER BUTTON (ALL, NOT WORKING, WORKING)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "FILTER STATIONS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = when (state.filter) {
                                    RefillViewFilter.ALL -> "Showing: All (${state.totalCount})"
                                    RefillViewFilter.NOT_WORKING -> "Showing: Not Working (${state.notWorkingCount})"
                                    RefillViewFilter.WORKING -> "Showing: Working (${state.workingCount})"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box {
                            Button(
                                onClick = { filterMenuExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when (state.filter) {
                                        RefillViewFilter.ALL -> Color(0xFF0288D1)
                                        RefillViewFilter.NOT_WORKING -> Color(0xFFD32F2F)
                                        RefillViewFilter.WORKING -> Color(0xFF2E7D32)
                                    }
                                )
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Filter", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }

                            DropdownMenu(
                                expanded = filterMenuExpanded,
                                onDismissRequest = { filterMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Stations (${state.totalCount})") },
                                    leadingIcon = {
                                        Icon(Icons.Default.List, contentDescription = null, tint = Color(0xFF0288D1))
                                    },
                                    onClick = {
                                        viewModel.setFilter(RefillViewFilter.ALL)
                                        filterMenuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Not Working (${state.notWorkingCount})") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFD32F2F))
                                    },
                                    onClick = {
                                        viewModel.setFilter(RefillViewFilter.NOT_WORKING)
                                        filterMenuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Working (${state.workingCount})") },
                                    leadingIcon = {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32))
                                    },
                                    onClick = {
                                        viewModel.setFilter(RefillViewFilter.WORKING)
                                        filterMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 5. QUICKEST WORKING HERO CARD
            if (state.filter != RefillViewFilter.NOT_WORKING) {
                item {
                    val bestMatch = state.recommendations.firstOrNull { it.station.isWorking }
                    if (bestMatch != null) {
                        BestMatchHeroCard(
                            recommendation = bestMatch,
                            onNavigateGoogleMaps = {
                                openGoogleMapsWalkingDirections(
                                    context = context,
                                    originLat = state.liveLat,
                                    originLng = state.liveLng,
                                    destLat = bestMatch.station.latitude,
                                    destLng = bestMatch.station.longitude
                                )
                            },
                            onReportBrokenClick = {
                                stationToReportBroken = bestMatch.station
                            }
                        )
                    }
                }
            }

            // Empty State
            if (state.recommendations.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = when (state.filter) {
                                RefillViewFilter.NOT_WORKING -> "Great! Zero refillers are currently reported as not working."
                                RefillViewFilter.WORKING -> "No working refillers found nearby."
                                RefillViewFilter.ALL -> "No stations found."
                            },
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 6. STATION LIST (Students can report broken via BottomSheet; only Admin can restore Working)
            items(state.recommendations) { rec ->
                StudentStationCard(
                    recommendation = rec,
                    onNavigateGoogleMaps = {
                        openGoogleMapsWalkingDirections(
                            context = context,
                            originLat = state.liveLat,
                            originLng = state.liveLng,
                            destLat = rec.station.latitude,
                            destLng = rec.station.longitude
                        )
                    },
                    onReportBrokenClick = {
                        stationToReportBroken = rec.station
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Bottom Sheet for Broken Water Refiller Feedback
    stationToReportBroken?.let { station ->
        BrokenFeedbackBottomSheet(
            station = station,
            onDismiss = { stationToReportBroken = null },
            onSubmitFeedback = { category, message ->
                viewModel.submitBrokenFeedbackReport(station, category, message)
                stationToReportBroken = null
            }
        )
    }
}

@Composable
fun LiveGpsLocationCard(
    lat: Double,
    lng: Double,
    detectedBlock: String,
    isGpsActive: Boolean,
    onRefreshGps: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isGpsActive) Color(0xFF2E7D32) else Color(0xFFE65100))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isGpsActive) "LIVE GPS CONNECTED" else "ACQUIRING GPS...",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGpsActive) Color(0xFF2E7D32) else Color(0xFFE65100)
                    )
                }

                IconButton(
                    onClick = onRefreshGps,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh GPS",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Nearest Detected: $detectedBlock",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "GPS: %.5f° N, %.5f° E".format(lat, lng),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
fun StudentStationCard(
    recommendation: RouteRecommendation,
    onNavigateGoogleMaps: () -> Unit,
    onReportBrokenClick: () -> Unit
) {
    val station = recommendation.station
    val isBroken = !station.isWorking
    val floorName = formatFloorName(station.floor)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBroken)
                Color(0xFFFFEBEE)
            else
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${station.blockName} • $floorName",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = if (isBroken) Color(0xFFB71C1C) else MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isBroken) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                ) {
                    Text(
                        text = if (isBroken) "NOT WORKING" else "WORKING",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = station.wingLocation,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "${recommendation.distanceMeters}m walk • ~${recommendation.walkingTimeMinutes} min",
                fontSize = 12.sp,
                color = if (isBroken) Color(0xFFC62828) else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onNavigateGoogleMaps,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsWalk,
                        contentDescription = "Map Directions",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Directions", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }

                if (isBroken) {
                    // Only Admin can change Broken -> Working
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFCDD2)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Color(0xFFB71C1C)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Admin Fix Pending",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFB71C1C)
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onReportBrokenClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReportProblem,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Report Broken",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BestMatchHeroCard(
    recommendation: RouteRecommendation,
    onNavigateGoogleMaps: () -> Unit,
    onReportBrokenClick: () -> Unit
) {
    val floorName = formatFloorName(recommendation.station.floor)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE1F5FE))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF0288D1)
                ) {
                    Text(
                        text = "QUICKEST WORKING REFILL",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2E7D32))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Working", fontSize = 12.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "${recommendation.station.blockName} • $floorName",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF01579B)
            )

            Text(
                text = recommendation.directionsSummary,
                fontSize = 14.sp,
                color = Color(0xFF37474F),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Text(
                text = "~${recommendation.walkingTimeMinutes} min (${recommendation.distanceMeters}m walk)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF0277BD)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onNavigateGoogleMaps,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0288D1)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsWalk,
                        contentDescription = "Navigate",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Navigate (Google Maps)", fontWeight = FontWeight.Bold, color = Color.White)
                }

                TextButton(onClick = onReportBrokenClick) {
                    Icon(imageVector = Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFD32F2F))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Report", color = Color(0xFFD32F2F))
                }
            }
        }
    }
}
