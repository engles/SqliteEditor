package com.ejsoft

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ejsoft.ui.SqliteStudioViewModel
import com.ejsoft.ui.screens.DatabaseHubScreen
import com.ejsoft.ui.screens.WorkspaceScreen
import com.ejsoft.ui.theme.SqliteStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SqliteStudioTheme {
                SqliteStudioApp()
            }
        }
    }
}

@Composable
fun SqliteStudioApp(
    viewModel: SqliteStudioViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCsvTableName by remember { mutableStateOf<String?>(null) }

    val openDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importDatabaseUri(it) }
    }

    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let { viewModel.exportActiveDatabaseToUri(it) }
    }

    var runSqlAfterOpen by remember { mutableStateOf(false) }

    val openSqlFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val executeImmediately = runSqlAfterOpen
        runSqlAfterOpen = false
        uri?.let { viewModel.importAndMaybeExecuteSqlUri(it, executeImmediately) }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val tableName = pendingCsvTableName
        pendingCsvTableName = null
        if (uri != null && tableName != null) {
            viewModel.exportTableCsvToUri(tableName, uri)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = uiState.activeEntry != null,
            label = "hub_workspace_transition"
        ) { hasActiveDb ->
            if (!hasActiveDb) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    DatabaseHubScreen(
                        entries = uiState.entries,
                        snackbarHostState = snackbarHostState,
                        onOpenExternalFile = { openDbLauncher.launch(arrayOf("*/*")) },
                        onCreateNewDatabase = { name -> viewModel.createNewDatabase(name) },
                        onCreateSampleDatabase = { viewModel.createSampleDatabase() },
                        onSelectEntry = { entry -> viewModel.openDatabase(entry) },
                        onDeleteEntry = { entry -> viewModel.deleteDatabaseEntry(entry) },
                        onRenameEntry = { entry, newName -> viewModel.renameDatabaseEntry(entry, newName) }
                    )
                }
            } else {
                WorkspaceScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onCloseDatabase = { viewModel.closeActiveDatabase() },
                    onSelectTab = { tab -> viewModel.selectTab(tab) },
                    onToggleSystemTables = { include -> viewModel.toggleIncludeSystemTables(include) },
                    onSelectTable = { table, tab -> viewModel.selectTable(table, tab) },
                    onSearchQueryChange = { query -> viewModel.updateSearchQuery(query) },
                    onToggleSortColumn = { col -> viewModel.toggleSortColumn(col) },
                    onPageChange = { page -> viewModel.goToPage(page) },
                    onCreateTable = { name, cols, onSuccess ->
                        viewModel.createTable(name, cols, onSuccess)
                    },
                    onInsertRow = { inputs, onSuccess ->
                        viewModel.insertRow(inputs, onSuccess)
                    },
                    onUpdateRow = { row, inputs, onSuccess ->
                        viewModel.updateRow(row, inputs, onSuccess)
                    },
                    onDeleteRow = { row, onSuccess ->
                        viewModel.deleteRow(row, onSuccess)
                    },
                    onAddColumn = { name, type, notNull, dflt, onSuccess ->
                        viewModel.addColumn(name, type, notNull, dflt, onSuccess)
                    },
                    onChangeColumnType = { colName, newType, castExisting, onSuccess ->
                        viewModel.changeColumnType(colName, newType, castExisting, onSuccess)
                    },
                    onRenameTable = { oldName, newName, onSuccess ->
                        viewModel.renameTable(oldName, newName, onSuccess)
                    },
                    onCreateIndex = { idxName, colName, unique, onSuccess ->
                        viewModel.createIndex(idxName, colName, unique, onSuccess)
                    },
                    onDropTable = { table -> viewModel.dropTable(table) },
                    onTruncateTable = { table -> viewModel.truncateTable(table) },
                    onSqlInputChange = { sql -> viewModel.updateSqlInput(sql) },
                    onExecuteSql = { viewModel.executeSql() },
                    onOpenSqlFile = {
                        runSqlAfterOpen = false
                        openSqlFileLauncher.launch(arrayOf("*/*"))
                    },
                    onOpenAndRunSqlFile = {
                        runSqlAfterOpen = true
                        openSqlFileLauncher.launch(arrayOf("*/*"))
                    },
                    onClearLoadedSqlFile = { viewModel.clearLoadedSqlFile() },
                    onSyncExternalFile = { viewModel.syncToOriginalExternalFile() },
                    onExportDatabase = {
                        val fileName = uiState.activeEntry?.displayName ?: "database.db"
                        exportDbLauncher.launch(fileName)
                    },
                    onExportTableCsv = { table ->
                        pendingCsvTableName = table.name
                        exportCsvLauncher.launch("${table.name}.csv")
                    }
                )
            }
        }

        if (uiState.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }

    uiState.errorDialogMessage?.let { errorMsg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearErrorDialog() },
            title = { Text("Terjadi Kesalahan") },
            text = { Text(errorMsg) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearErrorDialog() }) {
                    Text("Tutup")
                }
            }
        )
    }
}
