package md.alexlab.finpulse.presentation.categories

import md.alexlab.finpulse.core.designsystem.OnEmerald
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.bounceClick
import md.alexlab.finpulse.core.ui.CategoryIconBadge
import md.alexlab.finpulse.core.ui.FinPulseCard
import md.alexlab.finpulse.core.ui.FinPulseEmptyState
import md.alexlab.finpulse.core.ui.getDisplayName
import md.alexlab.finpulse.core.ui.getLocalizedName
import md.alexlab.finpulse.domain.model.Category
import md.alexlab.finpulse.domain.model.CategoryType
import md.alexlab.finpulse.domain.repository.CategoryRepository
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    categoryRepository: CategoryRepository,
    onNavigateBack: () -> Unit,
    syncAction: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val categories by categoryRepository.getAllCategoriesFlow().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var isAddDialogVisible by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.categories_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    syncAction()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isAddDialogVisible = true },
                containerColor = EmeraldPrimary,
                contentColor = OnEmerald,
                modifier = Modifier.bounceClick(onClick = { isAddDialogVisible = true })
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.category_add_title))
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories, key = { it.id }) { cat ->
                FinPulseCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { editingCategory = cat }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(
                            iconName = cat.icon,
                            colorHex = cat.colorHex
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.getDisplayName(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${cat.type.getLocalizedName()} • ${if (cat.isDefault) stringResource(R.string.category_default_label) else stringResource(R.string.category_custom_label)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        if (isAddDialogVisible || editingCategory != null) {
            val editing = editingCategory
            CategoryEditorDialog(
                category = editing,
                allCategories = categories,
                onDismiss = {
                    isAddDialogVisible = false
                    editingCategory = null
                },
                onSave = { name, type, icon, colorHex, parentId ->
                    scope.launch {
                        val cat = editing?.copy(
                            // Built-in names are shown from resources by id; keep the stored one.
                            name = if (editing.isDefault) editing.name else name,
                            type = type,
                            icon = icon,
                            colorHex = colorHex,
                            parentCategoryId = parentId
                        ) ?: Category(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            type = type,
                            icon = icon,
                            colorHex = colorHex,
                            parentCategoryId = parentId,
                            isDefault = false
                        )
                        categoryRepository.saveCategory(cat)
                        isAddDialogVisible = false
                        editingCategory = null
                    }
                }
            )
        }
    }
}

private val categoryIconChoices = listOf(
    "category", "restaurant", "cafe", "shopping_cart", "shopping", "clothing",
    "home", "utilities", "wifi", "phone", "transport", "fuel",
    "taxi", "health", "pharmacy", "fitness", "movie", "subscriptions",
    "gifts", "education", "children", "pets", "flight", "hotel",
    "beauty", "charity", "salary", "investments", "bank", "creditcard",
    "transfer", "receipt"
)

private val categoryColorChoices = listOf(
    0xFF009688, 0xFF4CAF50, 0xFF8BC34A, 0xFFFFC107, 0xFFFF9800, 0xFFFF5722,
    0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF673AB7, 0xFF3F51B5, 0xFF2196F3,
    0xFF03A9F4, 0xFF00BCD4, 0xFF795548, 0xFF607D8B
)

/** Create (category == null) or edit a category: name, type, icon, colour and parent. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorDialog(
    category: Category?,
    allCategories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (name: String, type: CategoryType, icon: String, colorHex: Long, parentId: String?) -> Unit
) {
    val isBuiltIn = category?.isDefault == true
    val builtInName = category?.getDisplayName().orEmpty()
    var name by remember { mutableStateOf(category?.name.orEmpty()) }
    var selectedType by remember { mutableStateOf(category?.type ?: CategoryType.EXPENSE) }
    var icon by remember { mutableStateOf(category?.icon ?: "category") }
    var colorHex by remember { mutableStateOf(category?.colorHex ?: 0xFF009688) }
    var parentId by remember { mutableStateOf(category?.parentCategoryId) }
    var parentExpanded by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }

    // One level of nesting: a category that has children can't get a parent itself.
    val hasChildren = category != null && allCategories.any { it.parentCategoryId == category.id }
    val parentOptions = allCategories.filter {
        it.type == selectedType && it.parentCategoryId == null && it.id != category?.id
    }
    val iconChoices = remember(category) {
        (listOfNotNull(category?.icon) + categoryIconChoices).distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (category == null) R.string.category_create_custom else R.string.category_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = if (isBuiltIn) builtInName else name,
                    onValueChange = { name = it; isError = false },
                    label = { Text(stringResource(R.string.category_name_hint)) },
                    isError = isError,
                    readOnly = isBuiltIn,
                    enabled = !isBuiltIn,
                    supportingText = if (isBuiltIn) {
                        { Text(stringResource(R.string.category_builtin_name_note)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(CategoryType.EXPENSE, CategoryType.INCOME).forEach { t ->
                        val isSel = selectedType == t
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (selectedType != t) {
                                        selectedType = t
                                        parentId = null
                                    }
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isSel) OnEmerald else MaterialTheme.colorScheme.onSurface
                        ) {
                            Text(
                                text = t.getLocalizedName(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (!hasChildren) {
                    ExposedDropdownMenuBox(
                        expanded = parentExpanded,
                        onExpandedChange = { parentExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val parentName = parentOptions.find { it.id == parentId }?.getDisplayName()
                            ?: stringResource(R.string.category_parent_none)
                        OutlinedTextField(
                            value = parentName,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text(stringResource(R.string.category_parent_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentExpanded) },
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = parentExpanded,
                            onDismissRequest = { parentExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.category_parent_none)) },
                                onClick = { parentId = null; parentExpanded = false }
                            )
                            parentOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.getDisplayName()) },
                                    leadingIcon = { CategoryIconBadge(option.icon, option.colorHex, size = 28.dp, iconSize = 16.dp) },
                                    onClick = { parentId = option.id; parentExpanded = false }
                                )
                            }
                        }
                    }
                }

                Text(stringResource(R.string.category_icon_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    iconChoices.forEach { choice ->
                        val selected = choice == icon
                        CategoryIconBadge(
                            iconName = choice,
                            colorHex = if (selected) colorHex else 0xFF9E9E9E,
                            size = 40.dp,
                            modifier = Modifier
                                .then(
                                    if (selected) Modifier.border(2.dp, Color(colorHex), RoundedCornerShape(14.dp)) else Modifier
                                )
                                .clickable { icon = choice }
                        )
                    }
                }

                Text(stringResource(R.string.category_color_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf(colorHex) + categoryColorChoices).distinct().forEach { c ->
                        val selected = c == colorHex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = c },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isBuiltIn && name.isBlank()) {
                        isError = true
                        return@Button
                    }
                    onSave(name.trim(), selectedType, icon, colorHex, if (hasChildren) null else parentId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text(
                    stringResource(if (category == null) R.string.action_create else R.string.action_save),
                    color = OnEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
