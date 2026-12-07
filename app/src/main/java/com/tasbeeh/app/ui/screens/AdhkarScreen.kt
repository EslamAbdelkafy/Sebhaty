package com.tasbeeh.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.data.local.DhikrEntity
import com.tasbeeh.app.ui.theme.SebhatyDesign
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun AdhkarScreen(
    viewModel: MainViewModel,
    onDhikrSelected: () -> Unit
) {
    val adhkar by viewModel.adhkar.collectAsStateWithLifecycle()
    val activeDhikr by viewModel.activeDhikr.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors

    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDhikr by remember { mutableStateOf<DhikrEntity?>(null) }
    var deletingDhikr by remember { mutableStateOf<DhikrEntity?>(null) }
    var targetSetupDhikr by remember { mutableStateOf<DhikrEntity?>(null) }

    val filtered = remember(adhkar, searchQuery) {
        val normalizedQuery = normalizeArabicForSearch(searchQuery)
        if (normalizedQuery.isBlank()) adhkar
        else adhkar.filter { normalizeArabicForSearch(it.text).contains(normalizedQuery, ignoreCase = true) }
    }
    val indexById = remember(adhkar) {
        adhkar.withIndex().associate { it.value.id to it.index }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null
                    )
                },
                text = {
                    Text(
                        text = "إضافة ذكر",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "مكتبة الأذكار",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "اختر ذكراً لبدء التسبيح أو خصّص هدفه",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = "${adhkar.size} ذكر",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "ابحث في الأذكار...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "مسح البحث",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = extColors.cardSurface,
                    unfocusedContainerColor = extColors.cardSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = extColors.cardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (filtered.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder),
                    colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(extColors.subtleSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "لا توجد أذكار مطابقة لبحثك",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isNotBlank()) {
                            TextButton(onClick = { searchQuery = "" }) {
                                Text("مسح البحث")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = filtered,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "dhikr_card" }
                    ) { _, item ->
                        val isSelected = item.id == activeDhikr?.id
                        val originalIndex = indexById[item.id] ?: -1

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    viewModel.selectDhikr(item)
                                    onDhikrSelected()
                                },
                            shape = RoundedCornerShape(20.dp),
                            border = if (isSelected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                BorderStroke(1.dp, extColors.cardBorder)
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = if (extColors.isDark) 0.42f else 0.32f
                                    )
                                } else {
                                    extColors.cardSurface
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "الذكر النشط",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.titleMedium.copy(lineHeight = 28.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { targetSetupDhikr = item },
                                        shape = CircleShape,
                                        color = extColors.goldContainer,
                                        border = BorderStroke(1.dp, extColors.gold.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Flag,
                                                contentDescription = "تحديد الهدف والبدء",
                                                tint = extColors.gold,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "الهدف: ${String.format(Locale.US, "%,d", item.targetCount)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = extColors.onGoldContainer
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = extColors.subtleSurface
                                    ) {
                                        Text(
                                            text = "الإجمالي: ${String.format(Locale.US, "%,d", item.totalCount)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = extColors.cardBorder.copy(alpha = 0.7f)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isSelected) "قيد التسبيح الآن" else "اضغط للاختيار والتسبيح",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (searchQuery.isBlank()) {
                                            IconButton(
                                                onClick = { viewModel.moveDhikrUp(originalIndex) },
                                                enabled = originalIndex > 0,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ArrowUpward,
                                                    contentDescription = "تحريك لأعلى",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.moveDhikrDown(originalIndex) },
                                                enabled = originalIndex in 0 until (adhkar.size - 1),
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ArrowDownward,
                                                    contentDescription = "تحريك لأسفل",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { editingDhikr = item },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "تعديل",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingDhikr = item },
                                            enabled = adhkar.size > 1,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "حذف",
                                                tint = if (adhkar.size > 1) {
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                },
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
            shape = RoundedCornerShape(24.dp),
            containerColor = extColors.cardSurface,
            title = {
                Text(
                    text = "حذف الذكر",
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text("هل تريد حذف «${targetItem.text}»؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDhikr(targetItem)
                        deletingDhikr = null
                    }
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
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
    val extColors = SebhatyDesign.colors
    var text by remember(initialText) { mutableStateOf(initialText) }
    var targetText by remember(initialTarget) { mutableStateOf(initialTarget.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = extColors.cardSurface,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("نص الذكر") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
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
                Text("حفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

private val ARABIC_DIACRITICS_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

private fun normalizeArabicForSearch(input: String): String {
    if (input.isBlank()) return ""
    val stripped = ARABIC_DIACRITICS_REGEX.replace(input.trim(), "")
    val sb = StringBuilder(stripped.length)
    for (ch in stripped) {
        sb.append(
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                else -> ch
            }
        )
    }
    return sb.toString()
}
