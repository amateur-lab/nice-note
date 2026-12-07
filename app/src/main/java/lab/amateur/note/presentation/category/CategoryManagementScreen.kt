package lab.amateur.note.presentation.category

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab.amateur.note.R
import lab.amateur.note.domain.model.Project
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType
import lab.amateur.note.presentation.theme.NiceNoteTheme

private val categoryTabs = listOf(
    SubCategoryType.EXPENSE,
    SubCategoryType.INCOME,
)

@Composable
fun CategoryManagementRoute(
    onBack: () -> Unit,
    viewModel: CategoryManagementViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val messageRes = uiState.messageRes
    val message = if (messageRes != null) stringResource(messageRes) else null
    LaunchedEffect(messageRes) {
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    CategoryManagementScreen(
        uiState = uiState,
        onBack = onBack,
        onAdd = viewModel::openAdd,
        onEdit = viewModel::openEdit,
        onEditorNameChange = viewModel::onNameChange,
        onEditorEnabledChange = viewModel::onEnabledChange,
        onEditorProjectNameChange = viewModel::onProjectNameChange,
        onEditorProjectEnabledChange = viewModel::onProjectEnabledChange,
        onAddProjectRow = viewModel::addProjectRow,
        onRemoveProjectRow = viewModel::removeProjectRow,
        onDismissEditor = viewModel::dismissEditor,
        onSaveEditor = viewModel::saveEditor,
        onEnabledChange = viewModel::setEnabled,
        onDeleteCategory = viewModel::deleteCategory,
        onDeleteProject = viewModel::deleteProject,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagementScreen(
    uiState: CategoryManagementUiState,
    onBack: () -> Unit = {},
    onAdd: (SubCategoryType) -> Unit = {},
    onEdit: (SubCategory) -> Unit = {},
    onEditorNameChange: (String) -> Unit = {},
    onEditorEnabledChange: (Boolean) -> Unit = {},
    onEditorProjectNameChange: (Int, String) -> Unit = { _, _ -> },
    onEditorProjectEnabledChange: (Int, Boolean) -> Unit = { _, _ -> },
    onAddProjectRow: () -> Unit = {},
    onRemoveProjectRow: (Int) -> Unit = {},
    onDismissEditor: () -> Unit = {},
    onSaveEditor: () -> Unit = {},
    onEnabledChange: (SubCategory, Boolean) -> Unit = { _, _ -> },
    onDeleteCategory: (SubCategory) -> Unit = {},
    onDeleteProject: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableStateOf(0) }
    val selectedType = categoryTabs[selectedTabIndex]
    // 二次确认弹窗目标；确认后才真正执行删除与引用校验。
    var categoryPendingDelete by remember { mutableStateOf<SubCategory?>(null) }
    var projectPendingDelete by remember { mutableStateOf<ProjectEditorState?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.category_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (!uiState.isLoading) {
                FloatingActionButton(onClick = { onAdd(selectedType) }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.category_add),
                    )
                }
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.common_loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                    categoryTabs.forEachIndexed { index, type ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = stringResource(
                                        when (type) {
                                            SubCategoryType.EXPENSE ->
                                                R.string.category_expense_section

                                            SubCategoryType.INCOME ->
                                                R.string.category_income_section
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }

                CategoryList(
                    categories = uiState.categories.filter { it.type == selectedType },
                    projectsByCategory = uiState.projects.groupBy { it.subCategoryId },
                    isSaving = uiState.isSaving,
                    blockedDeleteIds = uiState.blockedCategoryDeleteIds,
                    globalError = uiState.errorMessage.takeIf { uiState.editor == null },
                    onEdit = onEdit,
                    onEnabledChange = onEnabledChange,
                    onDeleteRequest = { categoryPendingDelete = it },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val editor = uiState.editor
    if (editor != null) {
        CategoryEditorDialog(
            editor = editor,
            isSaving = uiState.isSaving,
            errorMessage = uiState.errorMessage,
            onNameChange = onEditorNameChange,
            onEnabledChange = onEditorEnabledChange,
            onProjectNameChange = onEditorProjectNameChange,
            onProjectEnabledChange = onEditorProjectEnabledChange,
            onAddProjectRow = onAddProjectRow,
            onRemoveProjectRow = onRemoveProjectRow,
            blockedProjectDeleteIds = uiState.blockedProjectDeleteIds,
            onDeleteProjectRequest = { projectPendingDelete = it },
            onDismiss = onDismissEditor,
            onSave = onSaveEditor,
        )
    }

    categoryPendingDelete?.let { category ->
        DeleteConfirmDialog(
            targetName = category.name,
            onConfirm = {
                categoryPendingDelete = null
                onDeleteCategory(category)
            },
            onDismiss = { categoryPendingDelete = null },
        )
    }

    projectPendingDelete?.let { project ->
        DeleteConfirmDialog(
            targetName = project.name,
            onConfirm = {
                projectPendingDelete = null
                project.id?.let(onDeleteProject)
            },
            onDismiss = { projectPendingDelete = null },
        )
    }
}

@Composable
private fun CategoryList(
    categories: List<SubCategory>,
    projectsByCategory: Map<String, List<Project>>,
    isSaving: Boolean,
    blockedDeleteIds: Set<String>,
    globalError: String?,
    onEdit: (SubCategory) -> Unit,
    onEnabledChange: (SubCategory, Boolean) -> Unit,
    onDeleteRequest: (SubCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            // 底部留白，避免最后一行被 FAB 遮挡
            bottom = 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (globalError != null) {
            item(key = "global-error") {
                Text(
                    text = globalError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        if (categories.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.category_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(items = categories, key = { it.id }) { category ->
                CategoryRow(
                    category = category,
                    projects = projectsByCategory[category.id].orEmpty(),
                    isSaving = isSaving,
                    deleteBlocked = category.id in blockedDeleteIds,
                    onEdit = { onEdit(category) },
                    onEnabledChange = { onEnabledChange(category, it) },
                    onDeleteRequest = { onDeleteRequest(category) },
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: SubCategory,
    projects: List<Project>,
    isSaving: Boolean,
    deleteBlocked: Boolean,
    onEdit: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val projectLabels = mutableListOf<String>()
    for (project in projects) {
        projectLabels += if (project.enabled) {
            project.name
        } else {
            stringResource(R.string.category_project_disabled, project.name)
        }
    }
    val disabledLabel = stringResource(R.string.common_disabled)
    val noProjectsLabel = stringResource(R.string.category_no_projects)
    val projectsSummary = stringResource(
        R.string.category_projects_summary,
        projectLabels.joinToString("、"),
    )
    val summary = buildList {
        if (!category.enabled) add(disabledLabel)
        add(if (projects.isEmpty()) noProjectsLabel else projectsSummary)
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (category.enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = category.enabled,
            onCheckedChange = onEnabledChange,
            enabled = !isSaving,
        )
        IconButton(
            onClick = onDeleteRequest,
            enabled = !isSaving && !deleteBlocked,
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.category_delete_desc),
                tint = if (deleteBlocked || isSaving) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }
    }
}

@Composable
private fun DeleteConfirmDialog(
    targetName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.category_delete_title)) },
        text = {
            Text(text = stringResource(R.string.category_delete_confirm, targetName))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.common_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun CategoryEditorDialog(
    editor: CategoryEditorState,
    isSaving: Boolean,
    errorMessage: String?,
    onNameChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onProjectNameChange: (Int, String) -> Unit,
    onProjectEnabledChange: (Int, Boolean) -> Unit,
    onAddProjectRow: () -> Unit,
    onRemoveProjectRow: (Int) -> Unit,
    blockedProjectDeleteIds: Set<String>,
    onDeleteProjectRequest: (ProjectEditorState) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = if (editor.categoryId == null) {
                    stringResource(R.string.category_add)
                } else {
                    stringResource(R.string.category_edit_title)
                },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.category_type_prefix,
                        editor.type.displayName(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = editor.name,
                    onValueChange = onNameChange,
                    label = { Text(text = stringResource(R.string.category_name)) },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (editor.categoryId != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.category_enabled),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.category_enabled_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = editor.enabled,
                            onCheckedChange = onEnabledChange,
                            enabled = !isSaving,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.category_projects_optional),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.category_projects_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                editor.projects.forEachIndexed { index, project ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = project.name,
                            onValueChange = { onProjectNameChange(index, it) },
                            label = { Text(text = stringResource(R.string.category_project_name)) },
                            singleLine = true,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f),
                        )
                        if (project.id != null) {
                            val deleteBlocked =
                                project.id?.let { it in blockedProjectDeleteIds } == true
                            Switch(
                                checked = project.enabled,
                                onCheckedChange = {
                                    onProjectEnabledChange(index, it)
                                },
                                enabled = !isSaving,
                            )
                            IconButton(
                                onClick = { onDeleteProjectRequest(project) },
                                enabled = !isSaving && !deleteBlocked,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription =
                                        stringResource(R.string.category_project_delete_desc),
                                    tint = if (deleteBlocked || isSaving) {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { onRemoveProjectRow(index) },
                                enabled = !isSaving,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription =
                                        stringResource(R.string.category_project_remove_desc),
                                )
                            }
                        }
                    }
                }

                TextButton(onClick = onAddProjectRow, enabled = !isSaving) {
                    Text(text = stringResource(R.string.category_add_project))
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = editor.name.isNotBlank() && !isSaving,
            ) {
                Text(
                    text = if (isSaving) {
                        stringResource(R.string.common_saving)
                    } else {
                        stringResource(R.string.common_save)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
}

private fun SubCategoryType.displayName(): String = when (this) {
    SubCategoryType.EXPENSE -> "支出"
    SubCategoryType.INCOME -> "收入"
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun CategoryManagementScreenPreview() {
    NiceNoteTheme {
        CategoryManagementScreen(
            uiState = CategoryManagementUiState(
                isLoading = false,
                categories = listOf(
                    SubCategory("food", "饮食", SubCategoryType.EXPENSE, true),
                    SubCategory("transport", "交通", SubCategoryType.EXPENSE, true),
                    SubCategory("shopping", "购物", SubCategoryType.EXPENSE, false),
                ),
                projects = listOf(
                    Project("food_fruit", "水果", "food", true),
                    Project("food_meal", "正餐", "food", true),
                    Project("transport_metro", "地铁", "transport", true),
                    Project("transport_taxi", "打车", "transport", true),
                ),
            ),
        )
    }
}
