package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CellDraftInput
import com.example.data.CellInputMode
import com.example.data.CellValue
import com.example.data.ColumnSchema
import com.example.data.RowRecord
import com.example.data.TablePageData
import com.example.data.TableSummary
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataTab(
    tables: List<TableSummary>,
    selectedTable: TableSummary?,
    tablePage: TablePageData?,
    searchQuery: String,
    sortColumn: String?,
    sortAscending: Boolean,
    showInsertSheet: Boolean,
    onSelectTable: (TableSummary) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSortColumn: (String) -> Unit,
    onPageChange: (Int) -> Unit,
    onExportCsv: (TableSummary) -> Unit,
    onInsertRow: (List<CellDraftInput>, () -> Unit) -> Unit,
    onUpdateRow: (RowRecord, List<CellDraftInput>, () -> Unit) -> Unit,
    onDeleteRow: (RowRecord, () -> Unit) -> Unit,
    onDismissInsertSheet: () -> Unit,
    onOpenInsertSheet: () -> Unit
) {
    var editingRow by remember { mutableStateOf<RowRecord?>(null) }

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
                                text = "${table.name} (${table.rowCount})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("data_table_chip_${table.name}")
                    )
                }
            }
        }

        if (selectedTable == null || tablePage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TableRows,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Pilih atau Buat Tabel Terlebih Dahulu",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Buka tab Tabel untuk membuat tabel baru atau memilih tabel yang ingin diedit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // Toolbar: Search + CSV Export
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Cari di '${selectedTable.name}'...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(id = R.string.cd_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("data_search_input")
            )

            OutlinedButton(
                onClick = { onExportCsv(selectedTable) },
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("export_csv_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("CSV")
            }
        }

        if (tablePage.isView) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "Mode baca-saja: '${tablePage.tableName}' adalah VIEW SQLite.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Spreadsheet Data Grid
        val hScroll = rememberScrollState()
        val colWidths = remember(tablePage.columns) {
            tablePage.columns.map { col ->
                when {
                    col.isPrimaryKey && col.type.contains("INT", true) -> 96.dp
                    col.type.contains("INT", true) || col.type.contains("REAL", true) -> 124.dp
                    else -> 164.dp
                }
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = MaterialTheme.shapes.medium
                ),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .horizontalScroll(hScroll)
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(50.dp)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = if (tablePage.hasRowId) "rowid" else "#",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    tablePage.columns.forEachIndexed { idx, col ->
                        val width = colWidths[idx]
                        val isSorted = sortColumn == col.name
                        Row(
                            modifier = Modifier
                                .width(width)
                                .height(50.dp)
                                .clickable { onToggleSortColumn(col.name) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (col.isPrimaryKey) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = "Primary Key",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = col.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = col.type.ifBlank { "ANY" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            if (isSorted) {
                                Icon(
                                    imageVector = if (sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                    contentDescription = "Urutan aktif",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (tablePage.rows.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "Tidak ada baris yang cocok" else "Tabel masih kosong",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (!tablePage.isView && searchQuery.isBlank()) {
                                Button(
                                    onClick = onOpenInsertSheet,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tambah Baris Pertama")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(tablePage.rows) { rowIdx, row ->
                            val rowBg = if (rowIdx % 2 == 0) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .clickable(enabled = !tablePage.isView) {
                                        editingRow = row
                                    }
                                    .horizontalScroll(hScroll)
                                    .testTag("data_row_$rowIdx"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .heightIn(min = 46.dp)
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = (row.internalRowId ?: (tablePage.page * tablePage.pageSize + rowIdx + 1)).toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                row.cells.forEachIndexed { colIdx, cell ->
                                    val width: Dp = colWidths.getOrElse(colIdx) { 150.dp }
                                    DataGridCell(cell = cell, width = width)
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Pagination footer
        val totalPages = ceil(tablePage.totalFilteredRows.toDouble() / tablePage.pageSize.toDouble())
            .toInt()
            .coerceAtLeast(1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${tablePage.totalFilteredRows} baris • Ketuk baris untuk edit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onPageChange(tablePage.page - 1) },
                    enabled = tablePage.page > 0,
                    modifier = Modifier.testTag("prev_page_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Halaman sebelumnya")
                }
                Text(
                    text = "${tablePage.page + 1} / $totalPages",
                    style = MaterialTheme.typography.labelMedium
                )
                IconButton(
                    onClick = { onPageChange(tablePage.page + 1) },
                    enabled = (tablePage.page + 1) < totalPages,
                    modifier = Modifier.testTag("next_page_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Halaman berikutnya")
                }
            }
        }
    }

    tablePage?.let { page ->
        if (showInsertSheet && !page.isView) {
            RowEditorSheet(
                title = "Tambah Baris ke '${page.tableName}'",
                columns = page.columns,
                existingRow = null,
                onDismiss = onDismissInsertSheet,
                onSave = { inputs ->
                    onInsertRow(inputs, onDismissInsertSheet)
                },
                onDelete = null
            )
        }

        editingRow?.let { row ->
            RowEditorSheet(
                title = "Edit Baris${row.internalRowId?.let { " (rowid $it)" } ?: ""}",
                columns = page.columns,
                existingRow = row,
                onDismiss = { editingRow = null },
                onSave = { inputs ->
                    onUpdateRow(row, inputs) { editingRow = null }
                },
                onDelete = {
                    onDeleteRow(row) { editingRow = null }
                }
            )
        }
    }
}

@Composable
private fun DataGridCell(cell: CellValue, width: Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = 46.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        when (cell) {
            is CellValue.NullValue -> {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "NULL",
                        style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            is CellValue.BlobValue -> {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = cell.displayString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            is CellValue.IntegerValue, is CellValue.RealValue -> {
                Text(
                    text = cell.displayString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            is CellValue.TextValue -> {
                Text(
                    text = cell.value,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowEditorSheet(
    title: String,
    columns: List<ColumnSchema>,
    existingRow: RowRecord?,
    onDismiss: () -> Unit,
    onSave: (List<CellDraftInput>) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }

    val drafts = remember(columns, existingRow) {
        mutableStateListOf<CellDraftInput>().apply {
            columns.forEachIndexed { idx, col ->
                val cell = existingRow?.cells?.getOrNull(idx)
                val initialIsNull = when {
                    cell != null -> cell.isNull
                    col.isPrimaryKey -> false
                    col.defaultValue != null -> false
                    !col.notNull -> true
                    else -> false
                }
                val initialText = when {
                    cell != null -> cell.editableText()
                    col.defaultValue != null -> col.defaultValue.trim('\'')
                    else -> ""
                }
                add(
                    CellDraftInput(
                        columnName = col.name,
                        textValue = initialText,
                        isNull = initialIsNull,
                        mode = CellInputMode.AUTO
                    )
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("delete_row_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus baris",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                columns.forEachIndexed { idx, col ->
                    val draft = drafts[idx]
                    val isBlob = existingRow?.cells?.getOrNull(idx) is CellValue.BlobValue
                    val isAutoPkHint = existingRow == null && col.isPrimaryKey && col.type.contains("INT", true)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = col.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = col.type.ifBlank { "ANY" },
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                if (col.isPrimaryKey) {
                                    Text(
                                        text = "PK",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                if (col.notNull) {
                                    Text(
                                        text = "NOT NULL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (!col.notNull && !col.isPrimaryKey) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        drafts[idx] = draft.copy(isNull = !draft.isNull)
                                    }
                                ) {
                                    Checkbox(
                                        checked = draft.isNull,
                                        onCheckedChange = { checked ->
                                            drafts[idx] = draft.copy(isNull = checked)
                                        }
                                    )
                                    Text("NULL", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        val keyboardType = when {
                            draft.mode == CellInputMode.INTEGER || (draft.mode == CellInputMode.AUTO && col.type.contains("INT", true)) -> KeyboardType.Number
                            draft.mode == CellInputMode.REAL || (draft.mode == CellInputMode.AUTO && (col.type.contains("REAL", true) || col.type.contains("FLOA", true))) -> KeyboardType.Decimal
                            else -> KeyboardType.Text
                        }

                        OutlinedTextField(
                            value = if (draft.isNull) "" else draft.textValue,
                            onValueChange = { newText ->
                                drafts[idx] = draft.copy(textValue = newText, isNull = false)
                            },
                            enabled = !draft.isNull && !isBlob,
                            placeholder = {
                                Text(
                                    when {
                                        draft.isNull -> "NULL"
                                        isBlob -> "Data biner (BLOB)"
                                        isAutoPkHint -> "Kosongkan untuk auto-increment"
                                        else -> "Masukkan nilai ${col.name}"
                                    }
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("row_field_${col.name}")
                        )

                        if (!draft.isNull && !isBlob) {
                            val cellModes = listOf(
                                CellInputMode.AUTO to "AUTO",
                                CellInputMode.TEXT to "TEXT",
                                CellInputMode.INTEGER to "INT",
                                CellInputMode.REAL to "REAL"
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tipe nilai:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                cellModes.forEach { (mode, label) ->
                                    FilterChip(
                                        selected = draft.mode == mode,
                                        onClick = { drafts[idx] = draft.copy(mode = mode) },
                                        label = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.testTag("field_mode_${col.name}_${label.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = { onSave(drafts.toList()) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_row_button")
                ) {
                    Text("Simpan")
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus Baris Ini?") },
            text = { Text("Data pada baris yang dipilih akan dihapus permanen dari tabel.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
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
                TextButton(onClick = { confirmDelete = false }) { Text("Batal") }
            }
        )
    }
}
