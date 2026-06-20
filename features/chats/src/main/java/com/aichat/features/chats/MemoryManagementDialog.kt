package com.aichat.features.chats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aichat.core.domain.model.LongTermMemoryDomain
import com.aichat.core.domain.model.WorkingMemoryDomain

@Composable
fun MemoryManagementDialog(
    workingMemories: List<WorkingMemoryDomain>,
    longTermMemories: List<LongTermMemoryDomain>,
    onAddWorkingMemory: () -> Unit,
    onEditWorkingMemory: (WorkingMemoryDomain) -> Unit,
    onDeleteWorkingMemory: (WorkingMemoryDomain) -> Unit,
    onAddLongTermMemory: () -> Unit,
    onEditLongTermMemory: (LongTermMemoryDomain) -> Unit,
    onDeleteLongTermMemory: (LongTermMemoryDomain) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Рабочая", "Долговременная")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🧠 Память") },
        text = {
            Column {
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> WorkingMemoryTab(
                        memories = workingMemories,
                        onAdd = onAddWorkingMemory,
                        onEdit = onEditWorkingMemory,
                        onDelete = onDeleteWorkingMemory
                    )
                    1 -> LongTermMemoryTab(
                        memories = longTermMemories,
                        onAdd = onAddLongTermMemory,
                        onEdit = onEditLongTermMemory,
                        onDelete = onDeleteLongTermMemory
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
private fun WorkingMemoryTab(
    memories: List<WorkingMemoryDomain>,
    onAdd: () -> Unit,
    onEdit: (WorkingMemoryDomain) -> Unit,
    onDelete: (WorkingMemoryDomain) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = "Добавить задачу")
            }
        }

        if (memories.isEmpty()) {
            Text("Нет задач", modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(memories, key = { it.id }) { memory ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = memory.title, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            if (memory.description.isNotBlank()) {
                                Text(text = memory.description, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            }
                        }
                        IconButton(onClick = { onEdit(memory) }) {
                            Text("✏️")
                        }
                        IconButton(onClick = { onDelete(memory) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LongTermMemoryTab(
    memories: List<LongTermMemoryDomain>,
    onAdd: () -> Unit,
    onEdit: (LongTermMemoryDomain) -> Unit,
    onDelete: (LongTermMemoryDomain) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = "Добавить запись")
            }
        }

        if (memories.isEmpty()) {
            Text("Нет записей", modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(memories, key = { it.id }) { memory ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = memory.key, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text(text = memory.value, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onEdit(memory) }) {
                            Text("✏️")
                        }
                        IconButton(onClick = { onDelete(memory) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить")
                        }
                    }
                }
            }
        }
    }
}

