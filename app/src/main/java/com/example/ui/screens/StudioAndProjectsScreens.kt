package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ZipProjectEntity
import com.example.model.ZipProjectType
import com.example.ui.components.EmptyVaultCard
import com.example.ui.components.ProjectListCard
import com.example.ui.theme.StatusMissingRed
import com.example.ui.theme.StatusReadyGreen

@Composable
fun StudioHomeScreen(
    projects: List<ZipProjectEntity>,
    onPickZip: () -> Unit,
    onLoadReadySample: () -> Unit,
    onLoadIncompleteSample: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenAllProjects: () -> Unit,
    onOpenProject: (ZipProjectEntity) -> Unit,
    onPlayProject: (ZipProjectEntity) -> Unit,
    onDeleteProject: (ZipProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<ZipProjectEntity?>(null) }

    val readyCount = projects.count { it.missingRequiredCount == 0 }
    val missingCount = projects.count { it.missingRequiredCount > 0 }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_zipforge_logo),
                        contentDescription = "ZipForge লোগো",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "ZipForge Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "যেকোনো ZIP থেকে Android অ্যাপ তৈরি",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clickable(onClick = onOpenGuide)
                        .testTag("studio_guide_chip")
                ) {
                    Text(
                        text = "ZIP গাইড",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Hero Banner Card with generated artwork
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0B2E24)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(226.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = "ZIP থেকে Android অ্যাপ রূপান্তর ব্যানার",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x66061F18),
                                        Color(0xCC061F18),
                                        Color(0xF5061F18)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "সব ধরনের ZIP স্ক্যান, মিসিং চেক ও অটো-অ্যাপ",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "HTML/JS, Android, Flutter, React বা ছবি-অ্যাসেট ZIP দিন — অনুপস্থিত ফাইল দেখিয়ে লাইভ প্রিভিউ ও প্রস্তুত প্রজেক্ট বানিয়ে দেবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD6ECE3)
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onPickZip,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color(0xFF042217)
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("pick_zip_hero_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ZIP ফাইল সিলেক্ট করুন",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Quick 1-Tap Test Samples
        item {
            Text(
                text = "দ্রুত টেস্ট করুন (নমুনা ZIP)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SampleActionCard(
                    title = "রেডি ওয়েব অ্যাপ",
                    subtitle = "নোটস ও কাউন্টার • লাইভ রান",
                    icon = Icons.Outlined.RocketLaunch,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onLoadReadySample,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sample_ready_button")
                )
                SampleActionCard(
                    title = "মিসিং-চেক টেস্ট",
                    subtitle = "অসম্পূর্ণ ZIP • অটো-ফিক্স",
                    icon = Icons.Outlined.BugReport,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onLoadIncompleteSample,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sample_incomplete_button")
                )
            }
        }

        // KPI Stats Row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatTile(
                    value = projects.size.toString(),
                    label = "মোট প্রজেক্ট",
                    icon = Icons.Rounded.FolderZip,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = readyCount.toString(),
                    label = "প্রস্তুত অ্যাপ",
                    icon = Icons.Rounded.CheckCircle,
                    tint = StatusReadyGreen,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = missingCount.toString(),
                    label = "মিসিং ইস্যু",
                    icon = Icons.Rounded.ErrorOutline,
                    tint = StatusMissingRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Recent Projects Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "সাম্প্রতিক প্রজেক্টসমূহ",
                    style = MaterialTheme.typography.titleMedium
                )
                if (projects.size > 3) {
                    TextButton(onClick = onOpenAllProjects) {
                        Text("সব দেখুন (${projects.size})")
                    }
                }
            }
        }

        if (projects.isEmpty()) {
            item {
                EmptyVaultCard(
                    title = "এখনো কোনো ZIP যোগ করা হয়নি",
                    subtitle = "উপরের 'ZIP ফাইল সিলেক্ট করুন' বাটনে ট্যাপ করুন অথবা একটি নমুনা ZIP দিয়ে সাথে সাথেই পরীক্ষা করুন।"
                )
            }
        } else {
            items(projects.take(4), key = { it.id }) { project ->
                ProjectListCard(
                    project = project,
                    onOpen = { onOpenProject(project) },
                    onPlay = { onPlayProject(project) },
                    onDelete = { pendingDelete = project }
                )
            }
        }

        // Compact workflow banner
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "কীভাবে কাজ করে?",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "১. ZIP দিন → ২. মিসিং ম্যাটেরিয়াল চেক ও অটো-ফিক্স → ৩. লাইভ অ্যাপ রান → ৪. Android Studio / GitHub APK প্রজেক্ট এক্সপোর্ট!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        DeleteConfirmDialog(
            appName = target.appName,
            onConfirm = {
                onDeleteProject(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun SampleActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .height(84.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ProjectsScreen(
    projects: List<ZipProjectEntity>,
    searchQuery: String,
    filterKey: String,
    onSearchChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onPickZip: () -> Unit,
    onOpenProject: (ZipProjectEntity) -> Unit,
    onPlayProject: (ZipProjectEntity) -> Unit,
    onDeleteProject: (ZipProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<ZipProjectEntity?>(null) }

    val filtered = remember(projects, searchQuery, filterKey) {
        projects.filter { p ->
            val matchesQuery = searchQuery.isBlank() ||
                p.appName.contains(searchQuery, true) ||
                p.sourceFileName.contains(searchQuery, true) ||
                p.packageName.contains(searchQuery, true)
            val matchesFilter = when (filterKey) {
                "WEB" -> p.projectTypeKey == ZipProjectType.WEB_APP.name || p.projectTypeKey == ZipProjectType.REACT_WEB.name
                "ANDROID" -> p.projectTypeKey == ZipProjectType.ANDROID_PROJECT.name
                "MISSING" -> p.missingRequiredCount > 0
                "READY" -> p.missingRequiredCount == 0
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val filterOptions = listOf(
        "ALL" to "সব (${projects.size})",
        "READY" to "প্রস্তুত",
        "MISSING" to "মিসিং আছে",
        "WEB" to "Web",
        "ANDROID" to "Android"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(text = "আমার প্রজেক্ট ভল্ট", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "সব ইমপোর্ট করা ZIP ফাইল এখানে নিরাপদে থাকে",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onPickZip,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("projects_add_zip_button")
                ) {
                    Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("নতুন ZIP")
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("অ্যাপ বা ZIP ফাইলের নাম খুঁজুন...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "মুছুন")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("projects_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filterOptions) { (key, label) ->
                    FilterChip(
                        selected = filterKey == key,
                        onClick = { onFilterChange(key) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("filter_chip_$key")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyVaultCard(
                    title = if (projects.isEmpty()) "কোনো প্রজেক্ট পাওয়া যায়নি" else "ফিল্টার অনুযায়ী কিছু মেলেনি",
                    subtitle = if (projects.isEmpty()) "নতুন একটি ZIP ফাইল ইমপোর্ট করে শুরু করুন।" else "অন্য কিওয়ার্ড বা ফিল্টার দিয়ে চেষ্টা করুন।"
                )
            }
        } else {
            items(filtered, key = { it.id }) { project ->
                ProjectListCard(
                    project = project,
                    onOpen = { onOpenProject(project) },
                    onPlay = { onPlayProject(project) },
                    onDelete = { pendingDelete = project }
                )
            }
        }
    }

    pendingDelete?.let { target ->
        DeleteConfirmDialog(
            appName = target.appName,
            onConfirm = {
                onDeleteProject(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun DeleteConfirmDialog(
    appName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("প্রজেক্ট মুছে ফেলবেন?") },
        text = { Text("'$appName' এবং এর এক্সট্র্যাক্ট করা ফাইলগুলো ডিভাইস থেকে স্থায়ীভাবে মুছে যাবে।") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("মুছে ফেলুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
