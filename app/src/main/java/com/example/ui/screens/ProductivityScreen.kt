package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.NoteEntity
import com.example.data.PlannerItemEntity
import com.example.data.TodoEntity
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import com.example.ui.theme.AppIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductivityScreen(
    initialTab: Int,
    todos: List<TodoEntity>,
    notes: List<NoteEntity>,
    plannerItems: List<PlannerItemEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveTodo: (TodoEntity) -> Unit,
    onToggleTodo: (TodoEntity) -> Unit,
    onDeleteTodo: (Int) -> Unit,
    onSaveNote: (NoteEntity) -> Unit,
    onDeleteNote: (Int) -> Unit,
    onAddPlanner: (String, String, String) -> Unit,
    onTogglePlanner: (PlannerItemEntity) -> Unit,
    onDeletePlanner: (Int) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var showTodoDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showPlannerDialog by remember { mutableStateOf(false) }

    if (showTodoDialog) {
        var title by remember { mutableStateOf("") }
        var reminder by remember { mutableStateOf("Today, 6:00 PM") }
        var priority by remember { mutableIntStateOf(1) }
        AlertDialog(
            onDismissRequest = { showTodoDialog = false },
            title = { Text("New To-Do Task") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task") }, singleLine = true)
                    OutlinedTextField(value = reminder, onValueChange = { reminder = it }, label = { Text("Reminder time") }, singleLine = true)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0 to "Low", 1 to "Medium", 2 to "High").forEach { (p, lbl) ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) {
                        onSaveTodo(TodoEntity(title = title.trim(), reminderLabel = reminder.trim(), priority = priority))
                        showTodoDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showTodoDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var colorIdx by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("New Note") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Note content") }, minLines = 3)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0 to "Lavender", 1 to "Blue", 2 to "Green", 3 to "Peach").forEach { (idx, lbl) ->
                            FilterChip(selected = colorIdx == idx, onClick = { colorIdx = idx }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank() || body.isNotBlank()) {
                        onSaveNote(NoteEntity(title = title.trim().ifEmpty { "Untitled" }, body = body.trim(), colorIndex = colorIdx))
                        showNoteDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPlannerDialog) {
        var slot by remember { mutableStateOf("Morning") }
        var time by remember { mutableStateOf("09:00 AM") }
        var task by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlannerDialog = false },
            title = { Text("Add Planner Block") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Morning", "Afternoon", "Evening").forEach { s ->
                            FilterChip(selected = slot == s, onClick = { slot = s }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Time") }, singleLine = true)
                    OutlinedTextField(value = task, onValueChange = { task = it }, label = { Text("Plan item") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (task.isNotBlank()) {
                        onAddPlanner(slot, time.trim(), task.trim())
                        showPlannerDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showPlannerDialog = false }) { Text("Cancel") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Productivity",
            subtitle = "Plan & Organize • Offline",
            accentColor = CatPurpleFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatPurpleFg,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            listOf("To-Do", "Notes", "Daily Planner").forEachIndexed { idx, lbl ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(lbl) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        GradientPillButton(
                            text = "Add To-Do Task",
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showTodoDialog = true }
                        )
                    }
                    if (todos.isEmpty()) {
                        item {
                            RojCard(Modifier.fillMaxWidth()) {
                                Text("No tasks yet. Tap above to add a task with a reminder.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(todos, key = { it.id }) { todo ->
                        RojCard(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = todo.isDone, onCheckedChange = { onToggleTodo(todo) })
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        todo.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (todo.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (todo.reminderLabel.isNotBlank()) {
                                            Text(todo.reminderLabel, style = MaterialTheme.typography.bodySmall, color = CatPurpleFg)
                                        }
                                        val (pLabel, pColor) = when (todo.priority) {
                                            2 -> "High" to CatRedFg
                                            0 -> "Low" to MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> "Med" to CatPurpleFg
                                        }
                                        Text(pLabel, style = MaterialTheme.typography.labelSmall, color = pColor)
                                    }
                                }
                                IconButton(onClick = { onDeleteTodo(todo.id) }) {
                                    Icon(AppIcons.DeleteOutline, contentDescription = "Delete task")
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        GradientPillButton(
                            text = "Create Note",
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showNoteDialog = true }
                        )
                    }
                    if (notes.isEmpty()) {
                        item {
                            RojCard(Modifier.fillMaxWidth()) {
                                Text("No notes yet. Jot down ideas offline — saved automatically.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    val notePalette = listOf(
                        CatPurpleFg to CatPurpleBg,
                        CatBlueFg to CatBlueBg,
                        CatGreenFg to CatGreenBg,
                        CatOrangeFg to CatOrangeBg
                    )
                    items(notes, key = { it.id }) { note ->
                        val (fg, bg) = notePalette.getOrElse(note.colorIndex) { CatPurpleFg to CatPurpleBg }
                        RojCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = softTint(fg, bg, 0.2f)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(note.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text(note.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteNote(note.id) }) {
                                    Icon(AppIcons.DeleteOutline, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val doneCount = plannerItems.count { it.isDone }
                    val progress = if (plannerItems.isEmpty()) 0f else doneCount.toFloat() / plannerItems.size
                    item {
                        RojCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Today's Progress", style = MaterialTheme.typography.titleMedium)
                                    Text("$doneCount / ${plannerItems.size}", style = MaterialTheme.typography.titleSmall, color = CatPurpleFg)
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = CatPurpleFg,
                                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                    item {
                        GradientPillButton(
                            text = "Add Planner Item",
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showPlannerDialog = true }
                        )
                    }
                    listOf("Morning", "Afternoon", "Evening").forEach { slot ->
                        val slotItems = plannerItems.filter { it.slot == slot }
                        if (slotItems.isNotEmpty()) {
                            item {
                                Text(slot, style = MaterialTheme.typography.titleMedium, color = CatPurpleFg)
                            }
                            items(slotItems, key = { it.id }) { item ->
                                RojCard(Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(checked = item.isDone, onCheckedChange = { onTogglePlanner(item) })
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                item.task,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                                                ),
                                                color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                            )
                                            Surface(shape = RoundedCornerShape(8.dp), color = softTint(CatPurpleFg, CatPurpleBg)) {
                                                Text(
                                                    item.timeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CatPurpleFg,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeletePlanner(item.id) }) {
                                            Icon(AppIcons.DeleteOutline, contentDescription = "Delete")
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
}
