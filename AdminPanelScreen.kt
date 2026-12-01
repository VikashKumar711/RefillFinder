package com.example.myapplication

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    state: RefillUiState,
    onMarkStationWorking: (Int) -> Unit,
    onSendBrokenNotification: (WaterRefillerStation, String) -> Unit,
    onSetFilter: (RefillViewFilter) -> Unit,
    onSwitchToStudentView: () -> Unit,
    onLogout: () -> Unit,
    onClearBanner: () -> Unit
) {
    var selectedStationForAlert by remember { mutableStateOf<WaterRefillerStation?>(null) }
    var alertMessageInput by remember { mutableStateOf("") }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    val openReports = state.feedbackReports.filter { !it.isResolved }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Admin Control Panel", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = state.userProfile?.email ?: "Admin",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onSwitchToStudentView) {
                        Text("Campus View")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.Logout, contentDescription = "Logout")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFFFF3E0)
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Banner feedback
            if (!state.statusBannerMessage.isNullOrBlank()) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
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
                                color = Color(0xFF1B5E20),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearBanner, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Admin Summary Header
            item {
                Spacer(modifier = Modifier.height(2.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "BROKEN WATER REFILLERS & ALERTS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB71C1C)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Broken: ${state.notWorkingCount}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFD32F2F)
                            )
                            Text(
                                text = "Open Feedbacks: ${openReports.size}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Only Admin can change a broken water refiller back to Working.",
                            fontSize = 12.sp,
                            color = Color(0xFF5D4037)
                        )
                    }
                }
            }

            // Student Feedback Inbox
            item {
                Text(
                    text = "Student Feedback Messages (${openReports.size} Pending)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (openReports.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "No pending broken refiller feedback reports from students.",
                            modifier = Modifier.padding(14.dp),
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(openReports) { report ->
                    AdminFeedbackReportCard(
                        report = report,
                        onMarkWorking = { onMarkStationWorking(report.stationId) }
                    )
                }
            }

            // Station Management & Send Broken Notification
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manage Stations (${state.recommendations.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box {
                        OutlinedButton(
                            onClick = { filterMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                when (state.filter) {
                                    RefillViewFilter.ALL -> "All (${state.totalCount})"
                                    RefillViewFilter.NOT_WORKING -> "Broken (${state.notWorkingCount})"
                                    RefillViewFilter.WORKING -> "Working (${state.workingCount})"
                                }
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }

                        DropdownMenu(
                            expanded = filterMenuExpanded,
                            onDismissRequest = { filterMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Not Working (${state.notWorkingCount})") },
                                onClick = {
                                    onSetFilter(RefillViewFilter.NOT_WORKING)
                                    filterMenuExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Working (${state.workingCount})") },
                                onClick = {
                                    onSetFilter(RefillViewFilter.WORKING)
                                    filterMenuExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("All (${state.totalCount})") },
                                onClick = {
                                    onSetFilter(RefillViewFilter.ALL)
                                    filterMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            items(state.recommendations) { rec ->
                val station = rec.station
                val isBroken = !station.isWorking
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBroken) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${station.blockName} • ${formatFloorName(station.floor)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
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

                        Text(
                            text = station.wingLocation,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    selectedStationForAlert = station
                                    alertMessageInput = "${station.blockName} (${formatFloorName(station.floor)}) is under maintenance. Please use nearby refillers."
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Send Alert", fontSize = 12.sp)
                            }

                            if (isBroken) {
                                Button(
                                    onClick = { onMarkStationWorking(station.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Change to Working", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Dialog for Admin to send Broken Water Refiller Notification
    selectedStationForAlert?.let { station ->
        AlertDialog(
            onDismissRequest = { selectedStationForAlert = null },
            title = { Text("Send Broken Refiller Notification") },
            text = {
                Column {
                    Text(
                        text = "${station.blockName} • ${formatFloorName(station.floor)}",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = alertMessageInput,
                        onValueChange = { alertMessageInput = it },
                        label = { Text("Notification Message") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendBrokenNotification(station, alertMessageInput)
                        selectedStationForAlert = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                ) {
                    Text("Send Notification", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedStationForAlert = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AdminFeedbackReportCard(
    report: BrokenFeedbackReport,
    onMarkWorking: () -> Unit
) {
    val formattedTime = remember(report.timestamp) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(report.timestamp))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${report.blockName} • ${formatFloorName(report.floor)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFFE65100)
                )
                Text(text = formattedTime, fontSize = 11.sp, color = Color.Gray)
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Issue: ${report.issueCategory}",
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = Color(0xFFB71C1C)
            )
            if (report.messageToAdmin.isNotBlank() && report.messageToAdmin != report.issueCategory) {
                Text(
                    text = "Message: ${report.messageToAdmin}",
                    fontSize = 12.sp,
                    color = Color(0xFF424242)
                )
            }
            Text(
                text = "Reported by: ${report.reportedByEmail}",
                fontSize = 11.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onMarkWorking,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fixed • Mark Working", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}
