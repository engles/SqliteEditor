package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ColumnSchema
import com.example.data.ForeignKeySchema
import com.example.data.IndexSchema
import com.example.data.TableSummary

@Composable
fun SchemaTab(
    tables: List<TableSummary>,
    selectedTable: TableSummary?,
    columns: List<ColumnSchema>,
    indexes: List<IndexSchema>,
    foreignKeys: List<ForeignKeySchema>,
    createSql: String,
    onSelectTable: (TableSummary) -> Unit,
    onAddColumn: (String, String, Boolean, String, () -> Unit) -> Unit,
    onChangeColumnType: (String, String, Boolean, () -> Unit) -> Unit,
    onRenameTable: (String, String, () -> Unit) -> Unit,
    onCreateIndex: (String, String, Boolean, () -> Unit) -> Unit,
    onCopySqlToConsole: (String) -> Unit
) {
    var showAddColumnDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showCreateIndexDialog by remember { mutableStateOf(false) }
    var editTypeTarget by remember { mutableStateOf<ColumnSchema?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (tables.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tables, key = { it.name }) { table ->
                    FilterChip(
                        selected = selectedTable?.name == table.name,
                        onClick = { onSelectTable(table) },
                        label = {
                            Text(
                                text = table.name,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }
        }

        if (selectedTable == null) {
            BoxEmptySchema()
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!selectedTable.isView && !selectedTable.isSystemTable) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddColumnDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_column_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kolom")
                        }
                        FilledTonalButton(
                            onClick = { showCreateIndexDialog = true },
                            enabled = columns.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_index_button")
                        ) {
                            Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Indeks")
                        }
                        OutlinedButton(
                            onClick = { showRenameDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rename_table_button")
                        ) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ubah")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Struktur Kolom (${columns.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(columns, key = { "${it.cid}_${it.name}" }) { col ->
                val canEditType = !selectedTable.isView && !selectedTable.isSystemTable
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (canEditType) {
                                Modifier.clickable { editTypeTarget = col }
                            } else {
                                Modifier
                            }
                        )
                        .testTag("schema_column_card_${col.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (col.isPrimaryKey) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = "Primary Key",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = col.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SchemaBadge(
                                    text = col.type.ifBlank { "ANY" },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (col.isPrimaryKey) {
                                    SchemaBadge(
                                        text = "PK #${col.primaryKeyOrder}",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                if (col.notNull) {
                                    SchemaBadge(
                                        text = "NOT NULL",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                col.defaultValue?.let { dflt ->
                                    SchemaBadge(
                                        text = "DEFAULT $dflt",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "#${col.cid}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (canEditType) {
                                androidx.compose.material3.IconButton(
                                    onClick = { editTypeTarget = col },
                                    modifier = Modifier.testTag("edit_column_type_${col.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Ubah tipe data kolom ${col.name}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Indeks (${indexes.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (indexes.isEmpty()) {
                item {
                    Text(
                        text = "Tidak ada indeks khusus pada tabel ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(indexes, key = { it.name }) { idx ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = idx.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Kolom: ${idx.columns.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx.unique) {
                                SchemaBadge(
                                    text = "UNIQUE",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            if (foreignKeys.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Foreign Keys (${foreignKeys.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(foreignKeys) { fk ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = "${fk.fromColumn} → ${fk.table}(${fk.toColumn})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = "ON UPDATE ${fk.onUpdate} • ON DELETE ${fk.onDelete}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (createSql.isNotBlank()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Definisi DDL",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = { onCopySqlToConsole(createSql) }) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka di Konsol")
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = createSql,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }

    selectedTable?.let { table ->
        if (showAddColumnDialog) {
            AddColumnDialog(
                tableName = table.name,
                onDismiss = { showAddColumnDialog = false },
                onConfirm = { name, type, notNull, dflt ->
                    onAddColumn(name, type, notNull, dflt) { showAddColumnDialog = false }
                }
            )
        }

        if (showRenameDialog) {
            RenameDialog(
                title = "Ubah Nama Tabel",
                initialName = table.name,
                label = "Nama Tabel Baru",
                onDismiss = { showRenameDialog = false },
                onConfirm = { newName ->
                    onRenameTable(table.name, newName) { showRenameDialog = false }
                }
            )
        }

        if (showCreateIndexDialog) {
            CreateIndexDialog(
                tableName = table.name,
                columns = columns,
                onDismiss = { showCreateIndexDialog = false },
                onConfirm = { idxName, colName, unique ->
                    onCreateIndex(idxName, colName, unique) { showCreateIndexDialog = false }
                }
            )
        }

        editTypeTarget?.let { targetCol ->
            ChangeColumnTypeDialog(
                tableName = table.name,
                column = targetCol,
                onDismiss = { editTypeTarget = null },
                onConfirm = { newType, castExisting ->
                    onChangeColumnType(targetCol.name, newType, castExisting) {
                        editTypeTarget = null
                    }
                }
            )
        }
    }
}

@Composable
private fun ChangeColumnTypeDialog(
    tableName: String,
    column: ColumnSchema,
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> Unit
) {
    val presetTypes = listOf("INTEGER", "TEXT", "REAL", "BLOB", "NUMERIC")
    var selectedType by remember(column) {
        mutableStateOf(column.type.ifBlank { "TEXT" }.uppercase())
    }
    var castExisting by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Tipe Data Kolom") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tabel '$tableName' • Kolom '${column.name}' (saat ini: ${column.type.ifBlank { "ANY" }})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetTypes.forEach { preset ->
                        FilterChip(
                            selected = selectedType.equals(preset, ignoreCase = true),
                            onClick = { selectedType = preset },
                            label = { Text(preset.take(4), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("column_type_chip_$preset")
                        )
                    }
                }

                OutlinedTextField(
                    value = selectedType,
                    onValueChange = { selectedType = it.uppercase() },
                    label = { Text("Tipe Data SQLite") },
                    placeholder = { Text("mis. INTEGER, TEXT, VARCHAR(100)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_column_type_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { castExisting = !castExisting }
                ) {
                    Checkbox(
                        checked = castExisting,
                        onCheckedChange = { castExisting = it },
                        modifier = Modifier.testTag("cast_existing_values_checkbox")
                    )
                    Text(
                        text = "Konversi nilai yang sudah ada (CAST)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    text = "SQLite akan membangun ulang tabel secara atomik dalam transaksi sambil mempertahankan Primary Key, Foreign Key, dan Indeks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedType, castExisting) },
                enabled = selectedType.isNotBlank(),
                modifier = Modifier.testTag("confirm_change_column_type_button")
            ) {
                Text("Simpan Tipe")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun BoxEmptySchema() {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Pilih tabel dari tab Tabel untuk melihat atau mengubah skemanya.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SchemaBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AddColumnDialog(
    tableName: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Boolean, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("TEXT") }
    var notNull by remember { mutableStateOf(false) }
    var defaultVal by remember { mutableStateOf("") }
    val types = listOf("TEXT", "INTEGER", "REAL", "BLOB", "NUMERIC")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kolom ke '$tableName'") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Kolom") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_column_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.take(4), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { notNull = !notNull }
                ) {
                    Checkbox(checked = notNull, onCheckedChange = { notNull = it })
                    Text("NOT NULL (wajib isi nilai Default)", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = defaultVal,
                    onValueChange = { defaultVal = it },
                    label = { Text("Nilai Default") },
                    placeholder = { Text(if (notNull) "Wajib untuk NOT NULL" else "Opsional") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, type, notNull, defaultVal) },
                enabled = name.isNotBlank() && (!notNull || defaultVal.isNotBlank()),
                modifier = Modifier.testTag("confirm_add_column_button")
            ) {
                Text("Tambah")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun CreateIndexDialog(
    tableName: String,
    columns: List<ColumnSchema>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Boolean) -> Unit
) {
    var selectedCol by remember(columns) { mutableStateOf(columns.firstOrNull()?.name ?: "") }
    var indexName by remember(selectedCol) { mutableStateOf("idx_${tableName}_$selectedCol") }
    var unique by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Indeks Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pilih Kolom:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(columns) { col ->
                        FilterChip(
                            selected = selectedCol == col.name,
                            onClick = { selectedCol = col.name },
                            label = { Text(col.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = indexName,
                    onValueChange = { indexName = it },
                    label = { Text("Nama Indeks") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { unique = !unique }
                ) {
                    Checkbox(checked = unique, onCheckedChange = { unique = it })
                    Text("UNIQUE INDEX", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(indexName, selectedCol, unique) },
                enabled = indexName.isNotBlank() && selectedCol.isNotBlank()
            ) {
                Text("Buat Indeks")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
