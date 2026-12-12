package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.NewColumnDraft
import com.example.data.SqliteEngine
import com.example.data.TableSummary
import java.util.UUID

@Composable
fun TablesTab(
    tables: List<TableSummary>,
    selectedTable: TableSummary?,
    includeSystemTables: Boolean,
    onToggleSystemTables: (Boolean) -> Unit,
    onBrowseTableData: (TableSummary) -> Unit,
    onInspectTableSchema: (TableSummary) -> Unit,
    onExportTableCsv: (TableSummary) -> Unit,
    onTruncateTable: (TableSummary) -> Unit,
    onDropTable: (TableSummary) -> Unit,
    onCreateTable: (String, List<NewColumnDraft>, () -> Unit) -> Unit,
    showCreateDialog: Boolean,
    onDismissCreateDialog: () -> Unit,
    onOpenCreateDialog: () -> Unit
) {
    var dropTarget by remember { mutableStateOf<TableSummary?>(null) }
    var truncateTarget by remember { mutableStateOf<TableSummary?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tables.size} Objek Skema",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tampilkan tabel sistem (sqlite_*)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeSystemTables,
                        onCheckedChange = onToggleSystemTables,
                        modifier = Modifier.testTag("toggle_system_tables")
                    )
                }
            }
        }

        if (tables.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TableChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Database Belum Memiliki Tabel",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Buat tabel pertama Anda dengan perancang kolom visual atau jalankan CREATE TABLE di Konsol SQL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenCreateDialog,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                                .testTag("empty_create_table_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buat Tabel Pertama")
                        }
                    }
                }
            }
        } else {
            items(tables, key = { "${it.type}_${it.name}" }) { table ->
                TableSummaryCard(
                    table = table,
                    isSelected = selectedTable?.name == table.name,
                    onBrowseData = { onBrowseTableData(table) },
                    onInspectSchema = { onInspectTableSchema(table) },
                    onExportCsv = { onExportTableCsv(table) },
                    onTruncate = { truncateTarget = table },
                    onDrop = { dropTarget = table }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateTableDialog(
            onDismiss = onDismissCreateDialog,
            onConfirm = { name, columns ->
                onCreateTable(name, columns, onDismissCreateDialog)
            }
        )
    }

    truncateTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { truncateTarget = null },
            title = { Text("Kosongkan Tabel '${target.name}'?") },
            text = {
                Text("Semua ${target.rowCount} baris data di dalam tabel ini akan dihapus permanen, namun struktur tabel tetap dipertahankan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        truncateTarget = null
                        onTruncateTable(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Kosongkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { truncateTarget = null }) { Text("Batal") }
            }
        )
    }

    dropTarget?.let { target ->
        val kind = if (target.isView) "View" else "Tabel"
        AlertDialog(
            onDismissRequest = { dropTarget = null },
            title = { Text("Hapus $kind '${target.name}'?") },
            text = {
                Text("Perintah DROP ${if (target.isView) "VIEW" else "TABLE"} akan menghapus objek beserta seluruh isinya dari database.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        dropTarget = null
                        onDropTable(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { dropTarget = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun TableSummaryCard(
    table: TableSummary,
    isSelected: Boolean,
    onBrowseData: () -> Unit,
    onInspectSchema: () -> Unit,
    onExportCsv: () -> Unit,
    onTruncate: () -> Unit,
    onDrop: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onBrowseData)
            .testTag("table_card_${table.name}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (table.isView) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (table.isView) Icons.Default.Visibility else Icons.Default.TableChart,
                            contentDescription = null,
                            tint = if (table.isView) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = table.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = if (table.isView) "VIEW" else "TABLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${table.rowCount} baris  •  ${table.columnCount} kolom",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(id = R.string.cd_more_options)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Lihat / Edit Data") },
                            leadingIcon = { Icon(Icons.Default.TableChart, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onBrowseData()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Perancang Skema") },
                            leadingIcon = { Icon(Icons.Default.Schema, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onInspectSchema()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Ekspor CSV") },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onExportCsv()
                            }
                        )
                        if (!table.isView && !table.isSystemTable) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Kosongkan Isi Tabel") },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onTruncate()
                                }
                            )
                        }
                        if (!table.isSystemTable) {
                            DropdownMenuItem(
                                text = { Text("Hapus ${if (table.isView) "View" else "Tabel"}", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDrop()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBrowseData,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Text("Buka Data")
                }
                OutlinedButton(
                    onClick = onInspectSchema,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Text("Skema")
                }
            }
        }
    }
}

@Composable
private fun CreateTableDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, List<NewColumnDraft>) -> Unit
) {
    var tableName by remember { mutableStateOf("") }
    val columns = remember {
        mutableStateListOf(
            NewColumnDraft(
                id = UUID.randomUUID().toString(),
                name = "id",
                type = "INTEGER",
                isPrimaryKey = true,
                isAutoIncrement = true,
                isNotNull = true
            ),
            NewColumnDraft(
                id = UUID.randomUUID().toString(),
                name = "nama",
                type = "TEXT",
                isNotNull = true
            )
        )
    }

    val previewSql = remember(tableName, columns.toList()) {
        val safeName = tableName.ifBlank { "tabel_baru" }
        runCatching { SqliteEngine.buildCreateTableSql(safeName, columns.toList()) }
            .getOrDefault("")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Tabel Baru") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = tableName,
                    onValueChange = { tableName = it },
                    label = { Text("Nama Tabel") },
                    placeholder = { Text("mis. transaksi") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_table_name_input")
                )

                Text(
                    text = "Daftar Kolom",
                    style = MaterialTheme.typography.titleSmall
                )

                columns.forEachIndexed { idx, col ->
                    ColumnDraftCard(
                        draft = col,
                        canRemove = columns.size > 1,
                        onUpdate = { updated -> columns[idx] = updated },
                        onRemove = { columns.removeAt(idx) }
                    )
                }

                OutlinedButton(
                    onClick = {
                        columns.add(
                            NewColumnDraft(
                                id = UUID.randomUUID().toString(),
                                name = "kolom_${columns.size + 1}",
                                type = "TEXT"
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Kolom")
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Pratinjau DDL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = previewSql,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tableName, columns.toList()) },
                enabled = tableName.isNotBlank() && columns.all { it.name.isNotBlank() },
                modifier = Modifier.testTag("confirm_create_table_button")
            ) {
                Text("Buat Tabel")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun ColumnDraftCard(
    draft: NewColumnDraft,
    canRemove: Boolean,
    onUpdate: (NewColumnDraft) -> Unit,
    onRemove: () -> Unit
) {
    val types = listOf("INTEGER", "TEXT", "REAL", "BLOB", "NUMERIC")
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onUpdate(draft.copy(name = it)) },
                    label = { Text("Nama Kolom") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (canRemove) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus kolom",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                types.forEach { t ->
                    FilterChip(
                        selected = draft.type.equals(t, ignoreCase = true),
                        onClick = { onUpdate(draft.copy(type = t)) },
                        label = { Text(t.take(4), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        onUpdate(draft.copy(isPrimaryKey = !draft.isPrimaryKey))
                    }
                ) {
                    Checkbox(
                        checked = draft.isPrimaryKey,
                        onCheckedChange = { onUpdate(draft.copy(isPrimaryKey = it)) }
                    )
                    Text("PK", style = MaterialTheme.typography.bodySmall)
                }

                if (draft.isPrimaryKey && draft.type.contains("INT", ignoreCase = true)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            onUpdate(draft.copy(isAutoIncrement = !draft.isAutoIncrement))
                        }
                    ) {
                        Checkbox(
                            checked = draft.isAutoIncrement,
                            onCheckedChange = { onUpdate(draft.copy(isAutoIncrement = it)) }
                        )
                        Text("AUTO", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        onUpdate(draft.copy(isNotNull = !draft.isNotNull))
                    }
                ) {
                    Checkbox(
                        checked = draft.isNotNull,
                        onCheckedChange = { onUpdate(draft.copy(isNotNull = it)) }
                    )
                    Text("NOT NULL", style = MaterialTheme.typography.bodySmall)
                }
            }

            OutlinedTextField(
                value = draft.defaultValue,
                onValueChange = { onUpdate(draft.copy(defaultValue = it)) },
                label = { Text("Default (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
