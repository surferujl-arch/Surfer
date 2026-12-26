package com.surfer.app

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID
import kotlin.math.roundToInt

data class InstalledApp(
    val name: String,
    val packageName: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SurferHomeScreen()
                }
            }
        }
    }
}

@Composable
fun SurferHomeScreen() {
    val context = LocalContext.current

    var groups by remember { mutableStateOf(SurferStorage.getGroups(context)) }
    var useCustomMessage by remember { mutableStateOf(SurferStorage.isUseCustomMessage(context)) }
    var customMessage by remember { mutableStateOf(SurferStorage.getCustomMessage(context)) }
    var delaySeconds by remember { mutableStateOf(SurferStorage.getDelaySeconds(context).toFloat()) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Surfer",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )

        // Permissions Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Required Permissions", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    "Enable both permissions so Surfer can show the pause banner and track hourly limits.",
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Overlay", fontSize = 13.sp)
                    }
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Accessibility", fontSize = 13.sp)
                    }
                }
            }
        }

        // Pause Banner Settings Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("2. Pause Banner Settings", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

                Text("Pause Duration: ${delaySeconds.roundToInt()} seconds")
                Slider(
                    value = delaySeconds,
                    onValueChange = { delaySeconds = it },
                    onValueChangeFinished = {
                        SurferStorage.setDelaySeconds(context, delaySeconds.roundToInt())
                    },
                    valueRange = 5f..60f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Use Custom Message")
                    Switch(
                        checked = useCustomMessage,
                        onCheckedChange = {
                            useCustomMessage = it
                            SurferStorage.setUseCustomMessage(context, it)
                        }
                    )
                }

                if (useCustomMessage) {
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = {
                            customMessage = it
                            SurferStorage.setCustomMessage(context, it)
                        },
                        label = { Text("Your Custom Banner Message") },
                        placeholder = { Text(SurferStorage.DEFAULT_MESSAGE) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Default: \"${SurferStorage.DEFAULT_MESSAGE}\"",
                        fontSize = 13.sp
                    )
                }
            }
        }

        // App Groups Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("3. App Groups", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Button(onClick = { showCreateDialog = true }) {
                        Text("+ New Group")
                    }
                }

                if (groups.isEmpty()) {
                    Text(
                        "No app groups yet. Tap '+ New Group' to bundle apps (like YouTube + Telegram + Chrome) under one hourly limit.",
                        fontSize = 13.sp
                    )
                } else {
                    groups.forEach { group ->
                        val usedMins = SurferStorage.getUsedSecondsThisHour(context, group.id) / 60
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        "${group.packages.size} apps • Limit: ${group.hourlyLimitMinutes} min/hr",
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        "Used this hour: $usedMins / ${group.hourlyLimitMinutes} min",
                                        fontSize = 12.sp
                                    )
                                }
                                TextButton(onClick = {
                                    val updated = groups.filterNot { it.id == group.id }
                                    groups = updated
                                    SurferStorage.saveGroups(context, updated)
                                }) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { newGroup ->
                val updated = groups + newGroup
                groups = updated
                SurferStorage.saveGroups(context, updated)
                showCreateDialog = false
            }
        )
    }
}

@Composable
fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onSave: (AppGroup) -> Unit
) {
    val context = LocalContext.current
    var groupName by remember { mutableStateOf("") }
    var limitText by remember { mutableStateOf("15") }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }

    val installedApps = remember {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            .map { resolveInfo ->
                InstalledApp(
                    name = resolveInfo.loadLabel(pm).toString(),
                    packageName = resolveInfo.activityInfo.packageName
                )
            }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create App Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Group Name (e.g. Distractions)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Hourly Limit (minutes)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Select Apps (${selectedPackages.size} selected):",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    items(installedApps) { app ->
                        val isChecked = selectedPackages.contains(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPackages = if (isChecked) {
                                        selectedPackages - app.packageName
                                    } else {
                                        selectedPackages + app.packageName
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedPackages = if (checked) {
                                        selectedPackages + app.packageName
                                    } else {
                                        selectedPackages - app.packageName
                                    }
                                }
                            )
                            Text(app.name, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val limit = limitText.toIntOrNull()?.coerceAtLeast(1) ?: 15
                    val finalName = groupName.trim().ifEmpty { "Guarded Apps" }
                    if (selectedPackages.isNotEmpty()) {
                        onSave(
                            AppGroup(
                                id = UUID.randomUUID().toString(),
                                name = finalName,
                                packages = selectedPackages,
                                hourlyLimitMinutes = limit
                            )
                        )
                    }
                },
                enabled = selectedPackages.isNotEmpty()
            ) {
                Text("Save Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
