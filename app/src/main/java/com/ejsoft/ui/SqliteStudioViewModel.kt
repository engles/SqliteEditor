package com.ejsoft.ui

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ejsoft.data.CellDraftInput
import com.ejsoft.data.ColumnSchema
import com.ejsoft.data.DatabaseEntry
import com.ejsoft.data.DatabaseStorageManager
import com.ejsoft.data.ForeignKeySchema
import com.ejsoft.data.IndexSchema
import com.ejsoft.data.NewColumnDraft
import com.ejsoft.data.RowRecord
import com.ejsoft.data.SqlExecutionResult
import com.ejsoft.data.SqlHistoryItem
import com.ejsoft.data.SqliteEngine
import com.ejsoft.data.TablePageData
import com.ejsoft.data.TableSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class WorkspaceTab {
    TABLES,
    DATA,
    SCHEMA,
    SQL
}

data class SqliteStudioUiState(
    val entries: List<DatabaseEntry> = emptyList(),
    val activeEntry: DatabaseEntry? = null,
    val activeTab: WorkspaceTab = WorkspaceTab.TABLES,
    val tables: List<TableSummary> = emptyList(),
    val includeSystemTables: Boolean = false,
    val selectedTable: TableSummary? = null,
    val tablePage: TablePageData? = null,
    val searchQuery: String = "",
    val sortColumn: String? = null,
    val sortAscending: Boolean = true,
    val currentPage: Int = 0,
    val pageSize: Int = 40,
    val schemaColumns: List<ColumnSchema> = emptyList(),
    val schemaIndexes: List<IndexSchema> = emptyList(),
    val schemaForeignKeys: List<ForeignKeySchema> = emptyList(),
    val schemaCreateSql: String = "",
    val sqlInput: String = "SELECT name, type FROM sqlite_master WHERE type IN ('table', 'view') ORDER BY name;",
    val loadedSqlFileName: String? = null,
    val loadedSqlFileStatementCount: Int = 0,
    val loadedLargeSqlContent: String? = null,
    val sqlResult: SqlExecutionResult? = null,
    val sqlHistory: List<SqlHistoryItem> = emptyList(),
    val isBusy: Boolean = false,
    val snackbarMessage: String? = null,
    val errorDialogMessage: String? = null
)

class SqliteStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = DatabaseStorageManager(application)
    private val dbMutex = Mutex()
    private var activeDb: SQLiteDatabase? = null

    private val _uiState = MutableStateFlow(SqliteStudioUiState())
    val uiState: StateFlow<SqliteStudioUiState> = _uiState.asStateFlow()

    init {
        loadDatabaseRegistry()
    }

    fun loadDatabaseRegistry() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { storage.loadEntries() }
            _uiState.update { it.copy(entries = loaded) }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearErrorDialog() {
        _uiState.update { it.copy(errorDialogMessage = null) }
    }

    fun importDatabaseUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) { storage.importFromUri(uri) }
            }.onSuccess { entry ->
                _uiState.update {
                    it.copy(
                        entries = storage.loadEntries(),
                        isBusy = false,
                        snackbarMessage = "Berhasil membuka '${entry.displayName}'"
                    )
                }
                openDatabase(entry)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorDialogMessage = err.message ?: "Gagal membuka file database."
                    )
                }
            }
        }
    }

    fun createNewDatabase(name: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) { storage.createNewDatabase(name) }
            }.onSuccess { entry ->
                _uiState.update {
                    it.copy(
                        entries = storage.loadEntries(),
                        isBusy = false,
                        snackbarMessage = "Database '${entry.displayName}' dibuat"
                    )
                }
                openDatabase(entry)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorDialogMessage = err.message ?: "Gagal membuat database."
                    )
                }
            }
        }
    }

    fun createSampleDatabase() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) { storage.createSampleDatabase() }
            }.onSuccess { entry ->
                _uiState.update {
                    it.copy(
                        entries = storage.loadEntries(),
                        isBusy = false,
                        snackbarMessage = "Database contoh 'toko_contoh.db' siap digunakan"
                    )
                }
                openDatabase(entry)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorDialogMessage = err.message ?: "Gagal membuat database contoh."
                    )
                }
            }
        }
    }

    fun deleteDatabaseEntry(entry: DatabaseEntry) {
        viewModelScope.launch {
            dbMutex.withLock {
                withContext(Dispatchers.IO) {
                    if (_uiState.value.activeEntry?.id == entry.id) {
                        runCatching { activeDb?.close() }
                        activeDb = null
                    }
                    storage.deleteEntry(entry)
                }
                val updated = withContext(Dispatchers.IO) { storage.loadEntries() }
                _uiState.update { state ->
                    if (state.activeEntry?.id == entry.id) {
                        SqliteStudioUiState(entries = updated, snackbarMessage = "Database '${entry.displayName}' dihapus")
                    } else {
                        state.copy(entries = updated, snackbarMessage = "Database '${entry.displayName}' dihapus")
                    }
                }
            }
        }
    }

    fun renameDatabaseEntry(entry: DatabaseEntry, newName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                storage.renameEntry(entry.id, newName)
            }
            val updated = withContext(Dispatchers.IO) { storage.loadEntries() }
            _uiState.update { state ->
                state.copy(
                    entries = updated,
                    activeEntry = if (state.activeEntry?.id == entry.id) {
                        updated.find { it.id == entry.id }
                    } else state.activeEntry,
                    snackbarMessage = "Nama database diperbarui"
                )
            }
        }
    }

    fun openDatabase(entry: DatabaseEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            dbMutex.withLock {
                runCatching {
                    withContext(Dispatchers.IO) {
                        runCatching { activeDb?.close() }
                        val db = SqliteEngine.openDatabase(entry.localPath)
                        activeDb = db
                        val tables = SqliteEngine.listTables(db, _uiState.value.includeSystemTables)
                        val firstTable = tables.firstOrNull { !it.isSystemTable } ?: tables.firstOrNull()
                        val page = firstTable?.let {
                            SqliteEngine.queryTablePage(
                                db = db,
                                tableName = it.name,
                                isView = it.isView,
                                searchQuery = "",
                                sortColumn = null,
                                sortAscending = true,
                                page = 0,
                                pageSize = _uiState.value.pageSize
                            )
                        }
                        val cols = firstTable?.let { SqliteEngine.getTableColumns(db, it.name) } ?: emptyList()
                        val idxs = firstTable?.let { SqliteEngine.getTableIndexes(db, it.name) } ?: emptyList()
                        val fks = firstTable?.let { SqliteEngine.getTableForeignKeys(db, it.name) } ?: emptyList()
                        val ddl = firstTable?.let { SqliteEngine.getTableCreateSql(db, it.name) } ?: ""
                        Triple(tables, firstTable, listOf(page, cols, idxs, fks, ddl))
                    }
                }.onSuccess { (tables, firstTable, details) ->
                    val page = details[0] as? TablePageData
                    @Suppress("UNCHECKED_CAST")
                    val cols = details[1] as List<ColumnSchema>
                    @Suppress("UNCHECKED_CAST")
                    val idxs = details[2] as List<IndexSchema>
                    @Suppress("UNCHECKED_CAST")
                    val fks = details[3] as List<ForeignKeySchema>
                    val ddl = details[4] as String
                    val defaultSql = if (firstTable != null) {
                        "SELECT * FROM ${SqliteEngine.quoteIdentifier(firstTable.name)} LIMIT 50;"
                    } else {
                        "SELECT name, type FROM sqlite_master WHERE type IN ('table', 'view') ORDER BY name;"
                    }
                    _uiState.update {
                        it.copy(
                            activeEntry = entry,
                            activeTab = WorkspaceTab.TABLES,
                            tables = tables,
                            selectedTable = firstTable,
                            tablePage = page,
                            searchQuery = "",
                            sortColumn = null,
                            sortAscending = true,
                            currentPage = 0,
                            schemaColumns = cols,
                            schemaIndexes = idxs,
                            schemaForeignKeys = fks,
                            schemaCreateSql = ddl,
                            sqlInput = defaultSql,
                            loadedSqlFileName = null,
                            loadedSqlFileStatementCount = 0,
                            loadedLargeSqlContent = null,
                            sqlResult = null,
                            isBusy = false
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorDialogMessage = "Gagal membuka database: ${err.message}"
                        )
                    }
                }
            }
        }
    }

    fun closeActiveDatabase() {
        viewModelScope.launch {
            dbMutex.withLock {
                withContext(Dispatchers.IO) {
                    activeDb?.let { SqliteEngine.checkpointDatabase(it) }
                    runCatching { activeDb?.close() }
                    activeDb = null
                }
                val refreshed = withContext(Dispatchers.IO) { storage.loadEntries() }
                _uiState.update {
                    it.copy(
                        entries = refreshed,
                        activeEntry = null,
                        tables = emptyList(),
                        selectedTable = null,
                        tablePage = null,
                        loadedSqlFileName = null,
                        loadedSqlFileStatementCount = 0,
                        loadedLargeSqlContent = null,
                        sqlResult = null
                    )
                }
            }
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleIncludeSystemTables(include: Boolean) {
        _uiState.update { it.copy(includeSystemTables = include) }
        refreshWorkspaceData()
    }

    fun selectTable(table: TableSummary, targetTab: WorkspaceTab? = null) {
        _uiState.update {
            it.copy(
                selectedTable = table,
                searchQuery = "",
                sortColumn = null,
                sortAscending = true,
                currentPage = 0,
                activeTab = targetTab ?: it.activeTab
            )
        }
        refreshSelectedTableOnly()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query, currentPage = 0) }
        refreshSelectedTableOnly()
    }

    fun toggleSortColumn(columnName: String) {
        _uiState.update { state ->
            val nextAsc = if (state.sortColumn == columnName) !state.sortAscending else true
            state.copy(sortColumn = columnName, sortAscending = nextAsc, currentPage = 0)
        }
        refreshSelectedTableOnly()
    }

    fun goToPage(page: Int) {
        _uiState.update { it.copy(currentPage = page.coerceAtLeast(0)) }
        refreshSelectedTableOnly()
    }

    private fun refreshSelectedTableOnly() {
        val state = _uiState.value
        val table = state.selectedTable ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        val page = SqliteEngine.queryTablePage(
                            db = db,
                            tableName = table.name,
                            isView = table.isView,
                            searchQuery = state.searchQuery,
                            sortColumn = state.sortColumn,
                            sortAscending = state.sortAscending,
                            page = state.currentPage,
                            pageSize = state.pageSize
                        )
                        val cols = SqliteEngine.getTableColumns(db, table.name)
                        val idxs = SqliteEngine.getTableIndexes(db, table.name)
                        val fks = SqliteEngine.getTableForeignKeys(db, table.name)
                        val ddl = SqliteEngine.getTableCreateSql(db, table.name)
                        listOf(page, cols, idxs, fks, ddl)
                    }
                }.onSuccess { details ->
                    @Suppress("UNCHECKED_CAST")
                    _uiState.update {
                        it.copy(
                            tablePage = details[0] as TablePageData,
                            schemaColumns = details[1] as List<ColumnSchema>,
                            schemaIndexes = details[2] as List<IndexSchema>,
                            schemaForeignKeys = details[3] as List<ForeignKeySchema>,
                            schemaCreateSql = details[4] as String
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorDialogMessage = err.message ?: "Gagal memuat data tabel.")
                    }
                }
            }
        }
    }

    fun refreshWorkspaceData(preferredTableName: String? = null) {
        val state = _uiState.value
        val entry = state.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        val tables = SqliteEngine.listTables(db, _uiState.value.includeSystemTables)
                        val targetName = preferredTableName ?: _uiState.value.selectedTable?.name
                        val nextSelected = tables.find { it.name == targetName }
                            ?: tables.firstOrNull { !it.isSystemTable }
                            ?: tables.firstOrNull()
                        val page = nextSelected?.let {
                            SqliteEngine.queryTablePage(
                                db = db,
                                tableName = it.name,
                                isView = it.isView,
                                searchQuery = _uiState.value.searchQuery,
                                sortColumn = _uiState.value.sortColumn,
                                sortAscending = _uiState.value.sortAscending,
                                page = _uiState.value.currentPage,
                                pageSize = _uiState.value.pageSize
                            )
                        }
                        val cols = nextSelected?.let { SqliteEngine.getTableColumns(db, it.name) } ?: emptyList()
                        val idxs = nextSelected?.let { SqliteEngine.getTableIndexes(db, it.name) } ?: emptyList()
                        val fks = nextSelected?.let { SqliteEngine.getTableForeignKeys(db, it.name) } ?: emptyList()
                        val ddl = nextSelected?.let { SqliteEngine.getTableCreateSql(db, it.name) } ?: ""
                        val entries = storage.loadEntries()
                        val updatedActive = entries.find { it.id == entry.id } ?: entry
                        listOf(tables, nextSelected, page, cols, idxs, fks, ddl, entries, updatedActive)
                    }
                }.onSuccess { result ->
                    @Suppress("UNCHECKED_CAST")
                    _uiState.update {
                        it.copy(
                            tables = result[0] as List<TableSummary>,
                            selectedTable = result[1] as? TableSummary,
                            tablePage = result[2] as? TablePageData,
                            schemaColumns = result[3] as List<ColumnSchema>,
                            schemaIndexes = result[4] as List<IndexSchema>,
                            schemaForeignKeys = result[5] as List<ForeignKeySchema>,
                            schemaCreateSql = result[6] as String,
                            entries = result[7] as List<DatabaseEntry>,
                            activeEntry = result[8] as DatabaseEntry
                        )
                    }
                }
            }
        }
    }

    fun insertRow(inputs: List<CellDraftInput>, onSuccess: () -> Unit) {
        val state = _uiState.value
        val table = state.selectedTable ?: return
        val cols = state.tablePage?.columns ?: state.schemaColumns
        val entry = state.activeEntry ?: return

        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.insertRow(db, table.name, cols, inputs)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Baris baru ditambahkan ke '${table.name}'") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal menambahkan baris.") }
                }
            }
            refreshWorkspaceData()
        }
    }

    fun updateRow(originalRow: RowRecord, inputs: List<CellDraftInput>, onSuccess: () -> Unit) {
        val state = _uiState.value
        val pageData = state.tablePage ?: return
        val entry = state.activeEntry ?: return

        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.updateRow(
                            db = db,
                            tableName = pageData.tableName,
                            columns = pageData.columns,
                            originalRow = originalRow,
                            hasRowId = pageData.hasRowId,
                            inputs = inputs
                        )
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Perubahan baris disimpan") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal memperbarui baris.") }
                }
            }
            refreshWorkspaceData()
        }
    }

    fun deleteRow(row: RowRecord, onSuccess: () -> Unit) {
        val state = _uiState.value
        val pageData = state.tablePage ?: return
        val entry = state.activeEntry ?: return

        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.deleteRow(
                            db = db,
                            tableName = pageData.tableName,
                            columns = pageData.columns,
                            row = row,
                            hasRowId = pageData.hasRowId
                        )
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Baris dihapus") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal menghapus baris.") }
                }
            }
            refreshWorkspaceData()
        }
    }

    fun createTable(tableName: String, drafts: List<NewColumnDraft>, onSuccess: () -> Unit) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.createTable(db, tableName, drafts)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Tabel '${tableName.trim()}' dibuat") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal membuat tabel.") }
                }
            }
            refreshWorkspaceData(preferredTableName = tableName.trim())
        }
    }

    fun addColumn(
        columnName: String,
        columnType: String,
        notNull: Boolean,
        defaultValue: String,
        onSuccess: () -> Unit
    ) {
        val state = _uiState.value
        val table = state.selectedTable ?: return
        val entry = state.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.addColumn(db, table.name, columnName, columnType, notNull, defaultValue)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Kolom '${columnName.trim()}' ditambahkan") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal menambah kolom.") }
                }
            }
            refreshWorkspaceData(preferredTableName = table.name)
        }
    }

    fun changeColumnType(
        columnName: String,
        newType: String,
        castExistingValues: Boolean,
        onSuccess: () -> Unit
    ) {
        val state = _uiState.value
        val table = state.selectedTable ?: return
        val entry = state.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.changeColumnType(
                            db = db,
                            tableName = table.name,
                            columnName = columnName,
                            newType = newType,
                            castExistingValues = castExistingValues
                        )
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update {
                        it.copy(snackbarMessage = "Tipe kolom '$columnName' diubah menjadi ${newType.trim().uppercase()}")
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorDialogMessage = err.message ?: "Gagal mengubah tipe data kolom.")
                    }
                }
            }
            refreshWorkspaceData(preferredTableName = table.name)
        }
    }

    fun renameTable(oldName: String, newName: String, onSuccess: () -> Unit) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.renameTable(db, oldName, newName)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Tabel diubah menjadi '${newName.trim()}'") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal mengubah nama tabel.") }
                }
            }
            refreshWorkspaceData(preferredTableName = newName.trim())
        }
    }

    fun createIndex(indexName: String, columnName: String, unique: Boolean, onSuccess: () -> Unit) {
        val state = _uiState.value
        val table = state.selectedTable ?: return
        val entry = state.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.createIndex(db, table.name, indexName, columnName, unique)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    onSuccess()
                    _uiState.update { it.copy(snackbarMessage = "Indeks '${indexName.trim()}' dibuat") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal membuat indeks.") }
                }
            }
            refreshWorkspaceData(preferredTableName = table.name)
        }
    }

    fun dropTable(table: TableSummary) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.dropTableOrView(db, table.name, table.isView)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    _uiState.update { it.copy(snackbarMessage = "'${table.name}' dihapus") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal menghapus tabel.") }
                }
            }
            refreshWorkspaceData()
        }
    }

    fun truncateTable(table: TableSummary) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        SqliteEngine.truncateTable(db, table.name)
                        storage.markModified(entry.id, hasExternalChanges = true)
                    }
                }.onSuccess {
                    _uiState.update { it.copy(snackbarMessage = "Semua baris di '${table.name}' dikosongkan") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorDialogMessage = err.message ?: "Gagal mengosongkan tabel.") }
                }
            }
            refreshWorkspaceData(preferredTableName = table.name)
        }
    }

    fun updateSqlInput(sql: String) {
        _uiState.update { state ->
            state.copy(
                sqlInput = sql,
                loadedLargeSqlContent = null,
                loadedSqlFileName = if (sql.isEmpty()) null else state.loadedSqlFileName,
                loadedSqlFileStatementCount = if (sql.isEmpty()) 0 else state.loadedSqlFileStatementCount
            )
        }
    }

    fun clearLoadedSqlFile() {
        _uiState.update {
            it.copy(
                loadedSqlFileName = null,
                loadedSqlFileStatementCount = 0,
                loadedLargeSqlContent = null
            )
        }
    }

    fun importAndMaybeExecuteSqlUri(uri: Uri, executeImmediately: Boolean) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val fileContent = storage.readSqlFileFromUri(uri)
                    val stmtCount = SqliteEngine.splitSqlStatements(fileContent.content).size
                    fileContent to stmtCount
                }
            }.onSuccess { (fileContent, stmtCount) ->
                val maxEditorChars = 100_000
                val isLarge = fileContent.content.length > maxEditorChars
                val editorPreview = if (isLarge) {
                    fileContent.content.take(4_000) +
                        "\n\n-- ... Pratinjau dipotong (${fileContent.content.length} karakter). Ketuk 'Jalankan SQL' untuk mengeksekusi seluruh file."
                } else {
                    fileContent.content
                }

                _uiState.update {
                    it.copy(
                        activeTab = WorkspaceTab.SQL,
                        sqlInput = editorPreview,
                        loadedSqlFileName = fileContent.fileName,
                        loadedSqlFileStatementCount = stmtCount,
                        loadedLargeSqlContent = if (isLarge) fileContent.content else null,
                        isBusy = executeImmediately
                    )
                }

                if (executeImmediately) {
                    executeSqlInternal(
                        entry = entry,
                        sqlToRun = fileContent.content,
                        historyLabel = "-- [File: ${fileContent.fileName}]\n${fileContent.content.take(300)}",
                        successSnackbar = "File '${fileContent.fileName}' selesai dijalankan"
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            snackbarMessage = "File '${fileContent.fileName}' dimuat ($stmtCount perintah)"
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorDialogMessage = err.message ?: "Gagal membaca file .sql."
                    )
                }
            }
        }
    }

    fun executeSql() {
        val state = _uiState.value
        val entry = state.activeEntry ?: return
        val effectiveSql = state.loadedLargeSqlContent ?: state.sqlInput
        val historyText = state.loadedSqlFileName?.let { fileName ->
            if (state.loadedLargeSqlContent != null) {
                "-- [File: $fileName]\n${effectiveSql.take(300)}"
            } else {
                effectiveSql
            }
        } ?: effectiveSql
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            executeSqlInternal(
                entry = entry,
                sqlToRun = effectiveSql,
                historyLabel = historyText,
                successSnackbar = null
            )
        }
    }

    private suspend fun executeSqlInternal(
        entry: DatabaseEntry,
        sqlToRun: String,
        historyLabel: String,
        successSnackbar: String?
    ) {
        var ranMutation = false
        dbMutex.withLock {
            val db = activeDb ?: run {
                _uiState.update { it.copy(isBusy = false) }
                return@withLock
            }
            val result = withContext(Dispatchers.IO) {
                SqliteEngine.executeRawSql(db, sqlToRun)
            }
            val historySummary = when (result) {
                is SqlExecutionResult.QueryResult -> "${result.rows.size} baris (${result.elapsedMs} ms)"
                is SqlExecutionResult.MutationResult -> "${result.affectedRows} terpengaruh (${result.elapsedMs} ms)"
                is SqlExecutionResult.ErrorResult -> "Galat (${result.elapsedMs} ms)"
            }
            if (result !is SqlExecutionResult.ErrorResult && SqliteEngine.hasNonQueryStatement(sqlToRun)) {
                ranMutation = true
                withContext(Dispatchers.IO) {
                    storage.markModified(entry.id, hasExternalChanges = true)
                }
            }
            val cleanHistorySql = historyLabel.trim()
            val newHistory = (listOf(
                SqlHistoryItem(
                    sql = cleanHistorySql,
                    timestampMillis = System.currentTimeMillis(),
                    isSuccess = result !is SqlExecutionResult.ErrorResult,
                    summary = historySummary
                )
            ) + _uiState.value.sqlHistory.filterNot { it.sql == cleanHistorySql }).take(25)

            _uiState.update {
                it.copy(
                    sqlResult = result,
                    sqlHistory = newHistory,
                    isBusy = false,
                    snackbarMessage = if (result !is SqlExecutionResult.ErrorResult && successSnackbar != null) {
                        successSnackbar
                    } else {
                        it.snackbarMessage
                    }
                )
            }
        }
        if (ranMutation) {
            refreshWorkspaceData()
        }
    }

    fun syncToOriginalExternalFile() {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            dbMutex.withLock {
                runCatching {
                    withContext(Dispatchers.IO) {
                        activeDb?.let { SqliteEngine.checkpointDatabase(it) }
                        storage.syncToExternalUri(entry)
                    }
                }.onSuccess {
                    val refreshed = withContext(Dispatchers.IO) { storage.loadEntries() }
                    _uiState.update { state ->
                        state.copy(
                            entries = refreshed,
                            activeEntry = refreshed.find { it.id == entry.id } ?: entry.copy(hasUnsavedExternalChanges = false),
                            isBusy = false,
                            snackbarMessage = "Perubahan disimpan ke file asli '${entry.displayName}'"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorDialogMessage = "Tidak dapat menimpa file asli secara langsung (${err.message}). Gunakan 'Ekspor .db' untuk menyimpan salinan baru."
                        )
                    }
                }
            }
        }
    }

    fun exportActiveDatabaseToUri(targetUri: Uri) {
        val entry = _uiState.value.activeEntry ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            dbMutex.withLock {
                runCatching {
                    withContext(Dispatchers.IO) {
                        activeDb?.let { SqliteEngine.checkpointDatabase(it) }
                        storage.exportToUri(entry, targetUri)
                    }
                }.onSuccess {
                    _uiState.update {
                        it.copy(isBusy = false, snackbarMessage = "Database diekspor ke file .db")
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorDialogMessage = err.message ?: "Gagal mengekspor database.")
                    }
                }
            }
        }
    }

    fun exportTableCsvToUri(tableName: String, targetUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            dbMutex.withLock {
                val db = activeDb ?: return@withLock
                runCatching {
                    withContext(Dispatchers.IO) {
                        getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { os ->
                            SqliteEngine.exportTableToCsv(db, tableName, os)
                        } ?: throw IllegalStateException("Gagal membuka file tujuan CSV.")
                    }
                }.onSuccess {
                    _uiState.update {
                        it.copy(isBusy = false, snackbarMessage = "Tabel '$tableName' diekspor ke CSV")
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorDialogMessage = err.message ?: "Gagal mengekspor CSV.")
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { activeDb?.close() }
        activeDb = null
    }
}
