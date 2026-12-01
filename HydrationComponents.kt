package com.example.myapplication

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// =========================================================================
// 1. HYDRATION SLOGAN CARDS (3 DISTINCT CARDS)
// =========================================================================

data class HydrationSlogan(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val bgColor: Color,
    val accentColor: Color
)

private val hydrationSlogans = listOf(
    HydrationSlogan(
        title = "Drink Water, Stay Hydrated",
        subtitle = "Your body performs best when fueled with clean water every hour.",
        icon = Icons.Default.WaterDrop,
        bgColor = Color(0xFFE1F5FE),
        accentColor = Color(0xFF0277BD)
    ),
    HydrationSlogan(
        title = "Sip Smart, Stay Sharp",
        subtitle = "Even mild dehydration drops focus. Refill between your classes!",
        icon = Icons.Default.Bolt,
        bgColor = Color(0xFFE8F5E9),
        accentColor = Color(0xFF2E7D32)
    ),
    HydrationSlogan(
        title = "Refill, Refresh, Repeat",
        subtitle = "Carry a reusable bottle across LPU and hit your daily goal.",
        icon = Icons.Default.Autorenew,
        bgColor = Color(0xFFEDE7F6),
        accentColor = Color(0xFF5E35B1)
    )
)

@Composable
fun HydrationSloganCarousel() {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(hydrationSlogans) { slogan ->
            Card(
                modifier = Modifier.width(265.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = slogan.bgColor),
                border = BorderStroke(1.dp, slogan.accentColor.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = slogan.accentColor.copy(alpha = 0.15f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = slogan.icon,
                                contentDescription = null,
                                tint = slogan.accentColor
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = slogan.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = slogan.accentColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = slogan.subtitle,
                            fontSize = 12.sp,
                            color = Color(0xFF37474F),
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// 2. DAILY ADEQUATE WATER GOAL & HOURLY REMINDER CARD (100ml - 200ml)
// =========================================================================

@Composable
fun DailyHydrationGoalCard(
    userProfile: UserProfile,
    dailyTargetMl: Int,
    consumedMl: Int,
    hourlyReminderEnabled: Boolean,
    reminderSipMl: Int,
    onLogWater: (Int) -> Unit,
    onResetWater: () -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onChangeSipAmount: (Int) -> Unit,
    onTestNotification: () -> Unit
) {
    val progress = (consumedMl.toFloat() / dailyTargetMl.coerceAtLeast(1)).coerceIn(0f, 1f)
    val liters = "%.1f".format(dailyTargetMl / 1000.0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F8E9))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DAILY HYDRATION GOAL",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2E7D32)
                    )
                    Text(
                        text = "$consumedMl / $dailyTargetMl ml ($liters L)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1B5E20)
                    )
                    Text(
                        text = "Calculated for Age ${userProfile.age} • ${userProfile.gender.label}",
                        fontSize = 11.sp,
                        color = Color(0xFF558B2F)
                    )
                }

                IconButton(onClick = onResetWater) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset daily intake",
                        tint = Color(0xFF2E7D32)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                color = Color(0xFF2E7D32),
                trackColor = Color(0xFFC8E6C9)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Log Buttons (100ml, 150ml, 200ml)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(100, 150, 200).forEach { amount ->
                    OutlinedButton(
                        onClick = { onLogWater(amount) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text(
                            text = "+${amount}ml",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B5E20)
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFC8E6C9))

            // Hourly Notification Section (100ml - 200ml every hour)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hourly Water Reminder",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1B5E20)
                    )
                    Text(
                        text = "Notify every 1 hour to drink ${reminderSipMl}ml",
                        fontSize = 12.sp,
                        color = Color(0xFF33691E)
                    )
                }

                Switch(
                    checked = hourlyReminderEnabled,
                    onCheckedChange = onToggleReminder
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sip Target: ${reminderSipMl}ml",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2E7D32)
                )
                TextButton(onClick = onTestNotification) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = Color(0xFF0288D1)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Notification", fontSize = 12.sp, color = Color(0xFF0288D1))
                }
            }

            Slider(
                value = reminderSipMl.toFloat(),
                onValueChange = { value ->
                    val stepped = ((value / 10f).roundToInt() * 10).coerceIn(100, 200)
                    onChangeSipAmount(stepped)
                },
                valueRange = 100f..200f,
                steps = 9,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF2E7D32),
                    activeTrackColor = Color(0xFF2E7D32)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("100 ml", fontSize = 11.sp, color = Color.Gray)
                Text("150 ml", fontSize = 11.sp, color = Color.Gray)
                Text("200 ml", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
}

// =========================================================================
// 3. STUDENT BROKEN WATER REFILLER FEEDBACK BOTTOM SHEET
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrokenFeedbackBottomSheet(
    station: WaterRefillerStation,
    onDismiss: () -> Unit,
    onSubmitFeedback: (issueCategory: String, extraMessage: String) -> Unit
) {
    val feedbackOptions = listOf(
        "Water filter not working",
        "Not cooling",
        "Water refiller needs to be cleaned"
    )
    var selectedOption by remember { mutableStateOf(feedbackOptions.first()) }
    var customMessage by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ReportProblem,
                    contentDescription = null,
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Report Broken Water Refiller",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${station.blockName} • ${formatFloorName(station.floor)}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Select the issue to send to Admin:",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            feedbackOptions.forEachIndexed { index, option ->
                val isSelected = selectedOption == option
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .selectable(
                            selected = isSelected,
                            onClick = { selectedOption = option },
                            role = Role.RadioButton
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) Color(0xFFD32F2F) else Color.Transparent
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFD32F2F))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${index + 1}.) $option",
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color(0xFFB71C1C) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = customMessage,
                onValueChange = { customMessage = it },
                label = { Text("Message to Admin (optional)") },
                placeholder = { Text("e.g., Tap is leaking or low water pressure") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = { onSubmitFeedback(selectedOption, customMessage) },
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send to Admin", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}
