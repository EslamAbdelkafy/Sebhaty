package com.tasbeeh.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.data.local.DhikrEntity
import com.tasbeeh.app.ui.viewmodel.MainViewModel

@Composable
fun AdhkarScreen(
    viewModel: MainViewModel,
    onDhikrSelected: () -> Unit
) {
    val adhkar by viewModel.adhkar.collectAsStateWithLifecycle()
    val activeDhikr by viewModel.activeDhikr.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDhikr by remember { mutableStateOf<DhikrEntity?>(null) }
    var deletingDhikr by remember { mutableStateOf<DhikrEntity?>(null) }
    var targetSetupDhikr by remember { mutableStateOf<DhikrEntity?>(null) }

    val filtered = remember(adhkar, searchQuery) {
        if (searchQuery.isBlank()) adhkar
        else adhkar.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "إضافة ذكر")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "الأذكار (${adhkar.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث في الأذكار...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { _, item ->
                    val isSelected = item.id == activeDhikr?.id
                    val originalIndex = adhkar.indexOfFirst { it.id == item.id }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.selectDhikr(item)
                                onDhikrSelected()
                            },
                        shape = RoundedCornerShape(16.dp),
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "الذكر النشط",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        modifier = Modifier.clickable { targetSetupDhikr = item },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Flag,
                                                contentDescription = "تحديد الهدف والبدء",
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "الهدف: ${item.targetCount}",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "الإجمالي: ${item.totalCount}",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (searchQuery.isBlank()) {
                                        IconButton(
                                            onClick = { viewModel.moveDhikrUp(originalIndex) },
                                            enabled = originalIndex > 0
                                        ) {
                                            Icon(
                                                Icons.Rounded.ArrowUpward,
                                                contentDescription = "تحريك لأعلى",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.moveDhikrDown(originalIndex) },
                                            enabled = originalIndex in 0 until (adhkar.size - 1)
                                        ) {
                                            Icon(
                                                Icons.Rounded.ArrowDownward,
                                                contentDescription = "تحريك لأسفل",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = { editingDhikr = item }) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "تعديل",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingDhikr = item },
                                        enabled = adhkar.size > 1
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "حذف",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    targetSetupDhikr?.let { targetItem ->
        TargetCountDialog(
            title = "تحديد الهدف قبل البدء",
            initialTarget = targetItem.targetCount,
            confirmLabel = "بدء التسبيح",
            onDismiss = { targetSetupDhikr = null },
            onConfirm = { chosenTarget ->
                viewModel.selectDhikrWithTarget(targetItem, chosenTarget)
                targetSetupDhikr = null
                onDhikrSelected()
            }
        )
    }

    if (showAddDialog) {
        DhikrEditorDialog(
            title = "إضافة ذكر جديد",
            initialText = "",
            initialTarget = 33,
            onDismiss = { showAddDialog = false },
            onSave = { text, target ->
                viewModel.addDhikr(text, target, selectImmediately = true)
                showAddDialog = false
                onDhikrSelected()
            }
        )
    }

    editingDhikr?.let { targetItem ->
        DhikrEditorDialog(
            title = "تعديل الذكر",
            initialText = targetItem.text,
            initialTarget = targetItem.targetCount,
            onDismiss = { editingDhikr = null },
            onSave = { text, target ->
                viewModel.updateDhikr(targetItem, text, target)
                editingDhikr = null
            }
        )
    }

    deletingDhikr?.let { targetItem ->
        AlertDialog(
            onDismissRequest = { deletingDhikr = null },
            title = { Text("حذف الذكر") },
            text = { Text("هل تريد حذف «${targetItem.text}»؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDhikr(targetItem)
                        deletingDhikr = null
                    }
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDhikr = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun DhikrEditorDialog(
    title: String,
    initialText: String,
    initialTarget: Int,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    var targetText by remember { mutableStateOf(initialTarget.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("نص الذكر") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { value ->
                        targetText = value.filter { it.isDigit() }
                    },
                    label = { Text("الهدف لكل دورة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = targetText.toIntOrNull()?.coerceIn(1, 100_000) ?: 33
                    onSave(text.trim(), parsed)
                },
                enabled = text.isNotBlank()
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
