package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Project
import com.example.data.ProjectCategory
import com.example.data.ProjectStatus
import com.example.ui.components.CrystalPrimaryButton
import com.example.ui.components.CrystalSecondaryButton
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.iridescentBorderBrush
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.CrystalFillStrong
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.CrystalPearlAlt
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    projects: List<Project>,
    onCreateProject: (String, String, ProjectCategory, ProjectStatus, Int, String) -> Unit,
    onUpdateProject: (String, String, String, ProjectCategory, ProjectStatus, Int, String) -> Unit,
    onArchiveProject: (Project) -> Unit,
    onDeleteProject: (Project) -> Unit
) {
    var selectedFilter by remember { mutableStateOf<ProjectStatus?>(null) }
    var editingProject by remember { mutableStateOf<Project?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<Project?>(null) }

    val filtered = remember(projects, selectedFilter) {
        if (selectedFilter == null) projects else projects.filter { it.status == selectedFilter!!.name }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("projects_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            NovaScreenTopBar(
                title = "Projects",
                subtitle = "${projects.size} CLOUD RECORDS · PERSISTENT"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("All (${projects.size})") },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrystalFillStrong,
                        selectedLabelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("filter_projects_all")
                )
                ProjectStatus.entries.forEach { st ->
                    val count = projects.count { it.status == st.name }
                    FilterChip(
                        selected = selectedFilter == st,
                        onClick = { selectedFilter = st },
                        label = { Text("${st.label} ($count)") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IridescentLavender.copy(alpha = 0.24f),
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("filter_projects_${st.name.lowercase()}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 164.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.FolderOpen,
                            title = "No projects here",
                            description = "Create a project to organize video shoots, YouTube series, apps, or automation sprints.",
                            accent = IridescentCyan,
                            action = {
                                CrystalPrimaryButton(
                                    onClick = {
                                        editingProject = null
                                        showSheet = true
                                    },
                                    modifier = Modifier.testTag("empty_create_project_button")
                                ) {
                                    Icon(Icons.Rounded.Add, null, tint = OnCrystalPearl, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Create Project", style = MaterialTheme.typography.labelLarge, color = OnCrystalPearl)
                                }
                            }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { project ->
                        ProjectCard(
                            project = project,
                            onEdit = {
                                editingProject = project
                                showSheet = true
                            },
                            onArchive = { onArchiveProject(project) },
                            onDelete = { projectToDelete = project }
                        )
                    }
                }
            }
        }

        // Signature Floating Pearl-Crystal Add Project Button
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 18.dp, bottom = 98.dp)
                .size(58.dp)
                .shadow(16.dp, CircleShape, ambientColor = IridescentCyan.copy(alpha = 0.25f))
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color.White, CrystalPearl, CrystalPearlAlt)))
                .border(1.2.dp, iridescentBorderBrush(0.6f), CircleShape)
                .clickable {
                    editingProject = null
                    showSheet = true
                }
                .testTag("add_project_fab"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_add_project),
                tint = OnCrystalPearl,
                modifier = Modifier.size(26.dp)
            )
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = CharcoalElevated,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ProjectEditorSheet(
                existing = editingProject,
                onDismiss = { showSheet = false },
                onSave = { title, desc, cat, status, progress, tags ->
                    val current = editingProject
                    if (current == null) {
                        onCreateProject(title, desc, cat, status, progress, tags)
                    } else {
                        onUpdateProject(current.id, title, desc, cat, status, progress, tags)
                    }
                    showSheet = false
                }
            )
        }
    }

    projectToDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            containerColor = CharcoalElevated,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete Project?", color = TextPrimary) },
            text = {
                Text(
                    "\"${proj.title}\" will be permanently removed from your cloud workspace.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                CrystalSecondaryButton(
                    onClick = {
                        onDeleteProject(proj)
                        projectToDelete = null
                    },
                    accent = IridescentPink,
                    height = 48.dp,
                    modifier = Modifier.testTag("confirm_delete_project_button")
                ) {
                    Text("Delete", style = MaterialTheme.typography.labelLarge, color = IridescentPink)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectCard(
    project: Project,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val status = ProjectStatus.safeParse(project.status)
    val category = ProjectCategory.safeParse(project.category)
    val accent = when (status) {
        ProjectStatus.ACTIVE -> IridescentMint
        ProjectStatus.PENDING -> IridescentWarm
        ProjectStatus.COMPLETED -> IridescentCyan
        ProjectStatus.ARCHIVED -> TextMuted
    }
    val progressFloat = (project.progress.coerceIn(0L, 100L) / 100f)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}"),
        cornerRadius = 22.dp,
        accentGlow = if (status == ProjectStatus.ARCHIVED) null else accent,
        useIridescentBorder = status == ProjectStatus.ACTIVE,
        onClick = onEdit,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(text = category.label, color = IridescentLavender, dot = false)
                StatusPill(text = status.label, color = accent)
            }
            Text(
                text = "${project.progress}%",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = project.title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (project.description.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = project.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progressFloat },
            color = accent,
            trackColor = Color.White.copy(alpha = 0.10f),
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50))
        )
        if (project.tags.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                project.tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text("#$tag", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_project_${project.id}")
            ) {
                Icon(Icons.Rounded.Edit, "Edit project", tint = TextSecondary, modifier = Modifier.size(19.dp))
            }
            IconButton(
                onClick = onArchive,
                modifier = Modifier.testTag("archive_project_${project.id}")
            ) {
                Icon(
                    imageVector = if (status == ProjectStatus.ARCHIVED) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                    contentDescription = if (status == ProjectStatus.ARCHIVED) "Restore project" else "Archive project",
                    tint = IridescentWarm,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_project_${project.id}")
            ) {
                Icon(Icons.Rounded.DeleteOutline, "Delete project", tint = IridescentPink, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun ProjectEditorSheet(
    existing: Project?,
    onDismiss: () -> Unit,
    onSave: (String, String, ProjectCategory, ProjectStatus, Int, String) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var category by remember {
        mutableStateOf(existing?.let { ProjectCategory.safeParse(it.category) } ?: ProjectCategory.VIDEO)
    }
    var status by remember {
        mutableStateOf(existing?.let { ProjectStatus.safeParse(it.status) } ?: ProjectStatus.ACTIVE)
    }
    var progress by remember { mutableFloatStateOf((existing?.progress ?: 0L).toFloat()) }
    var tagsRaw by remember { mutableStateOf(existing?.tags?.joinToString(", ").orEmpty()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = IridescentCyan,
        unfocusedBorderColor = CrystalBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = IridescentCyan,
        unfocusedLabelColor = TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (existing == null) "Create Project" else "Edit Project",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
        )

        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(120) },
            label = { Text("Project Title") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("project_title_input")
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it.take(500) },
            label = { Text("Description") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("project_description_input")
        )

        Text("Category", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProjectCategory.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentLavender.copy(alpha = 0.25f),
                        selectedLabelColor = TextPrimary
                    )
                )
            }
        }

        Text("Status", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProjectStatus.entries.forEach { st ->
                FilterChip(
                    selected = status == st,
                    onClick = { status = st },
                    label = { Text(st.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IridescentMint.copy(alpha = 0.24f),
                        selectedLabelColor = TextPrimary
                    )
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Progress", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Text("${progress.toInt()}%", style = MaterialTheme.typography.labelMedium, color = IridescentCyan)
        }
        Slider(
            value = progress,
            onValueChange = { progress = it },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = CrystalPearl,
                activeTrackColor = IridescentCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )

        OutlinedTextField(
            value = tagsRaw,
            onValueChange = { tagsRaw = it },
            label = { Text("Tags (comma separated)") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("project_tags_input")
        )

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CrystalSecondaryButton(
                onClick = onDismiss,
                height = 50.dp,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel", color = TextSecondary)
            }
            CrystalPrimaryButton(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title, description, category, status, progress.toInt(), tagsRaw)
                    }
                },
                enabled = title.isNotBlank(),
                height = 50.dp,
                modifier = Modifier
                    .weight(1.6f)
                    .testTag("save_project_button")
            ) {
                Text(
                    if (existing == null) "Create Project" else "Save Changes",
                    style = MaterialTheme.typography.labelLarge,
                    color = OnCrystalPearl
                )
            }
        }
    }
}
