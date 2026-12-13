package com.ejsoft.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dataset
import androidx.compose.material.icons.outlined.Schema
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ejsoft.R
import com.ejsoft.data.CellDraftInput
import com.ejsoft.data.NewColumnDraft
import com.ejsoft.data.RowRecord
import com.ejsoft.data.TableSummary
import com.ejsoft.ui.SqliteStudioUiState
import com.ejsoft.ui.WorkspaceTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    uiState: SqliteStudioUiState,
    snackbarHostState: SnackbarHostState,
    onCloseDatabase: () -> Unit,
    onSelectTab: (WorkspaceTab) -> Unit,
    onToggleSystemTables: (Boolean) -> Unit,
    onSelectTable: (TableSummary, WorkspaceTab?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSortColumn: (String) -> Unit,
    onPageChange: (Int) -> Unit,
    onCreateTable: (String, List<NewColumnDraft>, () -> Unit) -> Unit,
    onInsertRow: (List<CellDraftInput>, () -> Unit) -> Unit,
    onUpdateRow: (RowRecord, List<CellDraftInput>, () -> Unit) -> Unit,
    onDeleteRow: (RowRecord, () -> Unit) -> Unit,
    onAddColumn: (String, String, Boolean, String, () -> Unit) -> Unit,
    onChangeColumnType: (String, String, Boolean, () -> Unit) -> Unit,
    onRenameTable: (String, String, () -> Unit) -> Unit,
    onCreateIndex: (String, String, Boolean, () -> Unit) -> Unit,
    onDropTable: (TableSummary) -> Unit,
    onTruncateTable: (TableSummary) -> Unit,
    onSqlInputChange: (String) -> Unit,
    onExecuteSql: () -> Unit,
    onOpenSqlFile: () -> Unit,
    onOpenAndRunSqlFile: () -> Unit,
    onClearLoadedSqlFile: () -> Unit,
    onSyncExternalFile: () -> Unit,
    onExportDatabase: () -> Unit,
    onExportTableCsv: (TableSummary) -> Unit
) {
    val activeEntry = uiState.activeEntry ?: return
    var showCreateTableDialog by remember { mutableStateOf(false) }
    var showInsertRowSheet by remember { mutableStateOf(false) }

    BackHandler {
        onCloseDatabase()
    }

    val navItems = listOf(
        Triple(WorkspaceTab.TABLES, "Tabel", Pair(Icons.Filled.TableChart, Icons.Outlined.TableChart)),
        Triple(WorkspaceTab.DATA, "Data", Pair(Icons.Filled.Dataset, Icons.Outlined.Dataset)),
        Triple(WorkspaceTab.SCHEMA, "Skema", Pair(Icons.Filled.Schema, Icons.Outlined.Schema)),
        Triple(WorkspaceTab.SQL, "SQL", Pair(Icons.Filled.Code, Icons.Outlined.Code))
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onCloseDatabase,
                            modifier = Modifier.testTag("close_db_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(id = R.string.cd_close_database)
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = activeEntry.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.tables.size} objek" + if (activeEntry.externalUriString != null) {
                                    if (activeEntry.hasUnsavedExternalChanges) " • Belum disinkron" else " • Tersinkron"
                                } else {
                                    " • Ruang kerja lokal"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeEntry.hasUnsavedExternalChanges) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    },
                    actions = {
                        if (activeEntry.externalUriString != null) {
                            IconButton(
                                onClick = onSyncExternalFile,
                                modifier = Modifier.testTag("sync_external_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (activeEntry.hasUnsavedExternalChanges) {
                                            Badge(containerColor = MaterialTheme.colorScheme.tertiary)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Save,
                                        contentDescription = stringResource(id = R.string.cd_save_external),
                                        tint = if (activeEntry.hasUnsavedExternalChanges) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onExportDatabase,
                            modifier = Modifier.testTag("export_db_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = stringResource(id = R.string.cd_export_database)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = uiState.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (uiState.activeTab) {
                    WorkspaceTab.TABLES -> {
                        ExtendedFloatingActionButton(
                            onClick = { showCreateTableDialog = true },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Tabel Baru") },
                            modifier = Modifier.testTag("fab_create_table")
                        )
                    }
                    WorkspaceTab.DATA -> {
                        val table = uiState.selectedTable
                        if (table != null && !table.isView) {
                            ExtendedFloatingActionButton(
                                onClick = { showInsertRowSheet = true },
                                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                                text = { Text("Tambah Baris") },
                                modifier = Modifier.testTag("fab_insert_row")
                            )
                        }
                    }
                    else -> Unit
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = uiState.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.activeTab) {
                        WorkspaceTab.TABLES -> {
                            TablesTab(
                                tables = uiState.tables,
                                selectedTable = uiState.selectedTable,
                                includeSystemTables = uiState.includeSystemTables,
                                onToggleSystemTables = onToggleSystemTables,
                                onBrowseTableData = { table ->
                                    onSelectTable(table, WorkspaceTab.DATA)
                                },
                                onInspectTableSchema = { table ->
                                    onSelectTable(table, WorkspaceTab.SCHEMA)
                                },
                                onExportTableCsv = onExportTableCsv,
                                onTruncateTable = onTruncateTable,
                                onDropTable = onDropTable,
                                onCreateTable = onCreateTable,
                                showCreateDialog = showCreateTableDialog,
                                onDismissCreateDialog = { showCreateTableDialog = false },
                                onOpenCreateDialog = { showCreateTableDialog = true }
                            )
                        }
                        WorkspaceTab.DATA -> {
                            DataTab(
                                tables = uiState.tables,
                                selectedTable = uiState.selectedTable,
                                tablePage = uiState.tablePage,
                                searchQuery = uiState.searchQuery,
                                sortColumn = uiState.sortColumn,
                                sortAscending = uiState.sortAscending,
                                showInsertSheet = showInsertRowSheet,
                                onSelectTable = { table -> onSelectTable(table, null) },
                                onSearchQueryChange = onSearchQueryChange,
                                onToggleSortColumn = onToggleSortColumn,
                                onPageChange = onPageChange,
                                onExportCsv = onExportTableCsv,
                                onInsertRow = onInsertRow,
                                onUpdateRow = onUpdateRow,
                                onDeleteRow = onDeleteRow,
                                onDismissInsertSheet = { showInsertRowSheet = false },
                                onOpenInsertSheet = { showInsertRowSheet = true }
                            )
                        }
                        WorkspaceTab.SCHEMA -> {
                            SchemaTab(
                                tables = uiState.tables,
                                selectedTable = uiState.selectedTable,
                                columns = uiState.schemaColumns,
                                indexes = uiState.schemaIndexes,
                                foreignKeys = uiState.schemaForeignKeys,
                                createSql = uiState.schemaCreateSql,
                                onSelectTable = { table -> onSelectTable(table, null) },
                                onAddColumn = onAddColumn,
                                onChangeColumnType = onChangeColumnType,
                                onRenameTable = onRenameTable,
                                onCreateIndex = onCreateIndex,
                                onCopySqlToConsole = { sql ->
                                    onSqlInputChange(sql)
                                    onSelectTab(WorkspaceTab.SQL)
                                }
                            )
                        }
                        WorkspaceTab.SQL -> {
                            SqlConsoleTab(
                                sqlInput = uiState.sqlInput,
                                loadedSqlFileName = uiState.loadedSqlFileName,
                                loadedSqlFileStatementCount = uiState.loadedSqlFileStatementCount,
                                isLargeSqlFile = uiState.loadedLargeSqlContent != null,
                                tables = uiState.tables,
                                result = uiState.sqlResult,
                                history = uiState.sqlHistory,
                                onSqlInputChange = onSqlInputChange,
                                onExecuteSql = onExecuteSql,
                                onOpenSqlFile = onOpenSqlFile,
                                onOpenAndRunSqlFile = onOpenAndRunSqlFile,
                                onClearLoadedSqlFile = onClearLoadedSqlFile
                            )
                        }
                    }
                }
            }
        }
    }
}
