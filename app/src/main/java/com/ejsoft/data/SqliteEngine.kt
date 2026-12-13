package com.ejsoft.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

object SqliteEngine {

    private const val ROWID_ALIAS = "__sqlite_studio_rowid__"

    fun quoteIdentifier(identifier: String): String {
        val escaped = identifier.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun openDatabase(path: String): SQLiteDatabase {
        return SQLiteDatabase.openDatabase(
            path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).apply {
            // Enable foreign keys by default for data integrity visibility
            runCatching { execSQL("PRAGMA foreign_keys = ON") }
        }
    }

    fun checkpointDatabase(db: SQLiteDatabase) {
        runCatching {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)?.use { cursor ->
                while (cursor.moveToNext()) { /* consume */ }
            }
        }
    }

    fun countUserTables(path: String): Int {
        return runCatching {
            SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type IN ('table', 'view') AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'",
                    null
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }
        }.getOrDefault(0)
    }

    fun listTables(db: SQLiteDatabase, includeSystem: Boolean): List<TableSummary> {
        val tables = mutableListOf<TableSummary>()
        val sql = if (includeSystem) {
            "SELECT name, type, COALESCE(sql, '') FROM sqlite_master WHERE type IN ('table', 'view') ORDER BY CASE WHEN name LIKE 'sqlite_%' OR name = 'android_metadata' THEN 1 ELSE 0 END, name COLLATE NOCASE ASC"
        } else {
            "SELECT name, type, COALESCE(sql, '') FROM sqlite_master WHERE type IN ('table', 'view') AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' ORDER BY name COLLATE NOCASE ASC"
        }

        val rawEntries = mutableListOf<Triple<String, String, String>>()
        db.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                rawEntries.add(
                    Triple(
                        cursor.getString(0),
                        cursor.getString(1),
                        cursor.getString(2)
                    )
                )
            }
        }

        for ((name, type, createSql) in rawEntries) {
            val cols = runCatching { getTableColumns(db, name).size }.getOrDefault(0)
            val rows = runCatching {
                db.rawQuery("SELECT COUNT(*) FROM ${quoteIdentifier(name)}", null).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else 0L
                }
            }.getOrDefault(0L)
            tables.add(
                TableSummary(
                    name = name,
                    type = type,
                    rowCount = rows,
                    columnCount = cols,
                    createSql = createSql
                )
            )
        }
        return tables
    }

    fun getTableColumns(db: SQLiteDatabase, tableName: String): List<ColumnSchema> {
        val columns = mutableListOf<ColumnSchema>()
        db.rawQuery("PRAGMA table_info(${quoteIdentifier(tableName)})", null).use { cursor ->
            val cidIdx = cursor.getColumnIndex("cid")
            val nameIdx = cursor.getColumnIndex("name")
            val typeIdx = cursor.getColumnIndex("type")
            val notNullIdx = cursor.getColumnIndex("notnull")
            val dfltIdx = cursor.getColumnIndex("dflt_value")
            val pkIdx = cursor.getColumnIndex("pk")
            while (cursor.moveToNext()) {
                columns.add(
                    ColumnSchema(
                        cid = if (cidIdx >= 0) cursor.getInt(cidIdx) else 0,
                        name = if (nameIdx >= 0) cursor.getString(nameIdx) else "",
                        type = if (typeIdx >= 0) (cursor.getString(typeIdx) ?: "") else "",
                        notNull = notNullIdx >= 0 && cursor.getInt(notNullIdx) != 0,
                        defaultValue = if (dfltIdx >= 0 && !cursor.isNull(dfltIdx)) cursor.getString(dfltIdx) else null,
                        primaryKeyOrder = if (pkIdx >= 0) cursor.getInt(pkIdx) else 0
                    )
                )
            }
        }
        return columns
    }

    fun getTableIndexes(db: SQLiteDatabase, tableName: String): List<IndexSchema> {
        val result = mutableListOf<IndexSchema>()
        val rawIndexes = mutableListOf<Triple<String, Boolean, String>>()
        db.rawQuery("PRAGMA index_list(${quoteIdentifier(tableName)})", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            val uniqueIdx = cursor.getColumnIndex("unique")
            val originIdx = cursor.getColumnIndex("origin")
            while (cursor.moveToNext()) {
                rawIndexes.add(
                    Triple(
                        cursor.getString(nameIdx),
                        uniqueIdx >= 0 && cursor.getInt(uniqueIdx) != 0,
                        if (originIdx >= 0) (cursor.getString(originIdx) ?: "") else ""
                    )
                )
            }
        }
        for ((idxName, isUnique, origin) in rawIndexes) {
            val cols = mutableListOf<String>()
            db.rawQuery("PRAGMA index_info(${quoteIdentifier(idxName)})", null).use { c ->
                val colNameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (colNameIdx >= 0 && !c.isNull(colNameIdx)) {
                        cols.add(c.getString(colNameIdx))
                    }
                }
            }
            result.add(IndexSchema(name = idxName, unique = isUnique, origin = origin, columns = cols))
        }
        return result
    }

    fun getTableForeignKeys(db: SQLiteDatabase, tableName: String): List<ForeignKeySchema> {
        val fks = mutableListOf<ForeignKeySchema>()
        db.rawQuery("PRAGMA foreign_key_list(${quoteIdentifier(tableName)})", null).use { cursor ->
            val idIdx = cursor.getColumnIndex("id")
            val tableIdx = cursor.getColumnIndex("table")
            val fromIdx = cursor.getColumnIndex("from")
            val toIdx = cursor.getColumnIndex("to")
            val onUpdateIdx = cursor.getColumnIndex("on_update")
            val onDeleteIdx = cursor.getColumnIndex("on_delete")
            while (cursor.moveToNext()) {
                fks.add(
                    ForeignKeySchema(
                        id = if (idIdx >= 0) cursor.getInt(idIdx) else 0,
                        table = if (tableIdx >= 0) (cursor.getString(tableIdx) ?: "") else "",
                        fromColumn = if (fromIdx >= 0) (cursor.getString(fromIdx) ?: "") else "",
                        toColumn = if (toIdx >= 0) (cursor.getString(toIdx) ?: "") else "",
                        onUpdate = if (onUpdateIdx >= 0) (cursor.getString(onUpdateIdx) ?: "") else "",
                        onDelete = if (onDeleteIdx >= 0) (cursor.getString(onDeleteIdx) ?: "") else ""
                    )
                )
            }
        }
        return fks
    }

    fun getTableCreateSql(db: SQLiteDatabase, tableName: String): String {
        db.rawQuery(
            "SELECT COALESCE(sql, '') FROM sqlite_master WHERE name = ? AND type IN ('table', 'view')",
            arrayOf(tableName)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else ""
        }
    }

    fun checkHasRowId(db: SQLiteDatabase, tableName: String, isView: Boolean): Boolean {
        if (isView) return false
        return runCatching {
            db.rawQuery("SELECT _rowid_ FROM ${quoteIdentifier(tableName)} LIMIT 0", null).use { }
            true
        }.getOrDefault(false)
    }

    fun queryTablePage(
        db: SQLiteDatabase,
        tableName: String,
        isView: Boolean,
        searchQuery: String,
        sortColumn: String?,
        sortAscending: Boolean,
        page: Int,
        pageSize: Int
    ): TablePageData {
        val columns = getTableColumns(db, tableName)
        val hasRowId = checkHasRowId(db, tableName, isView)
        val quotedTable = quoteIdentifier(tableName)

        val trimmedSearch = searchQuery.trim()
        val whereArgs = mutableListOf<String>()
        val whereClause = if (trimmedSearch.isNotEmpty() && columns.isNotEmpty()) {
            val escapedPattern = "%" + trimmedSearch
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_") + "%"
            val predicates = columns.joinToString(" OR ") { col ->
                whereArgs.add(escapedPattern)
                "CAST(${quoteIdentifier(col.name)} AS TEXT) LIKE ? ESCAPE '\\'"
            }
            " WHERE ($predicates)"
        } else {
            ""
        }

        val totalCount = db.rawQuery(
            "SELECT COUNT(*) FROM $quotedTable$whereClause",
            whereArgs.toTypedArray()
        ).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }

        val validSortColumn = sortColumn?.takeIf { candidate ->
            columns.any { it.name == candidate }
        }
        val orderClause = if (validSortColumn != null) {
            val dir = if (sortAscending) "ASC" else "DESC"
            " ORDER BY ${quoteIdentifier(validSortColumn)} $dir"
        } else if (hasRowId) {
            " ORDER BY _rowid_ ASC"
        } else {
            ""
        }

        val selectPrefix = if (hasRowId) {
            "SELECT _rowid_ AS $ROWID_ALIAS, * FROM $quotedTable"
        } else {
            "SELECT * FROM $quotedTable"
        }

        val offset = page.coerceAtLeast(0) * pageSize
        val queryArgs = whereArgs + listOf(pageSize.toString(), offset.toString())
        val rows = mutableListOf<RowRecord>()

        db.rawQuery(
            "$selectPrefix$whereClause$orderClause LIMIT ? OFFSET ?",
            queryArgs.toTypedArray()
        ).use { cursor ->
            val startColIndex = if (hasRowId) 1 else 0
            while (cursor.moveToNext()) {
                val rowId = if (hasRowId && !cursor.isNull(0)) cursor.getLong(0) else null
                val cells = ArrayList<CellValue>(columns.size)
                for (i in columns.indices) {
                    val cursorIdx = startColIndex + i
                    if (cursorIdx < cursor.columnCount) {
                        cells.add(readCellValue(cursor, cursorIdx))
                    } else {
                        cells.add(CellValue.NullValue)
                    }
                }
                rows.add(RowRecord(internalRowId = rowId, cells = cells))
            }
        }

        return TablePageData(
            tableName = tableName,
            isView = isView,
            columns = columns,
            rows = rows,
            totalFilteredRows = totalCount,
            page = page,
            pageSize = pageSize,
            hasRowId = hasRowId
        )
    }

    private fun readCellValue(cursor: Cursor, colIndex: Int): CellValue {
        return when (cursor.getType(colIndex)) {
            Cursor.FIELD_TYPE_NULL -> CellValue.NullValue
            Cursor.FIELD_TYPE_INTEGER -> CellValue.IntegerValue(cursor.getLong(colIndex))
            Cursor.FIELD_TYPE_FLOAT -> CellValue.RealValue(cursor.getDouble(colIndex))
            Cursor.FIELD_TYPE_STRING -> CellValue.TextValue(cursor.getString(colIndex) ?: "")
            Cursor.FIELD_TYPE_BLOB -> CellValue.BlobValue(cursor.getBlob(colIndex) ?: ByteArray(0))
            else -> CellValue.TextValue(cursor.getString(colIndex) ?: "")
        }
    }

    fun insertRow(
        db: SQLiteDatabase,
        tableName: String,
        columns: List<ColumnSchema>,
        inputs: List<CellDraftInput>
    ): Long {
        val pairs = mutableListOf<Pair<String, Any?>>()
        for ((index, col) in columns.withIndex()) {
            val input = inputs.getOrNull(index) ?: continue
            if (col.isPrimaryKey && col.type.contains("INT", ignoreCase = true) && !input.isNull && input.textValue.isBlank()) {
                continue
            }
            if (input.isNull) {
                pairs.add(col.name to null)
            } else {
                pairs.add(col.name to parseTypedValue(col, input))
            }
        }
        val sql = if (pairs.isEmpty()) {
            "INSERT INTO ${quoteIdentifier(tableName)} DEFAULT VALUES"
        } else {
            val colSql = pairs.joinToString(", ") { quoteIdentifier(it.first) }
            val placeholders = pairs.joinToString(", ") { "?" }
            "INSERT INTO ${quoteIdentifier(tableName)} ($colSql) VALUES ($placeholders)"
        }
        val stmt = db.compileStatement(sql)
        return stmt.use {
            pairs.forEachIndexed { idx, (_, value) ->
                bindAny(it, idx + 1, value)
            }
            val rowId = it.executeInsert()
            if (rowId == -1L) {
                throw SQLiteException("Gagal menyisipkan baris baru ke tabel $tableName.")
            }
            rowId
        }
    }

    fun updateRow(
        db: SQLiteDatabase,
        tableName: String,
        columns: List<ColumnSchema>,
        originalRow: RowRecord,
        hasRowId: Boolean,
        inputs: List<CellDraftInput>
    ): Int {
        val pairs = mutableListOf<Pair<String, Any?>>()
        for ((index, col) in columns.withIndex()) {
            val input = inputs.getOrNull(index) ?: continue
            val orig = originalRow.cells.getOrNull(index)
            if (orig is CellValue.BlobValue && !input.isNull && input.textValue == orig.editableText()) {
                continue
            }
            if (input.isNull) {
                pairs.add(col.name to null)
            } else {
                pairs.add(col.name to parseTypedValue(col, input))
            }
        }
        if (pairs.isEmpty()) return 0

        val (whereClause, whereArgs) = buildRowLocator(columns, originalRow, hasRowId)
        val setClause = pairs.joinToString(", ") { "${quoteIdentifier(it.first)} = ?" }
        val sql = "UPDATE ${quoteIdentifier(tableName)} SET $setClause WHERE $whereClause"
        val stmt = db.compileStatement(sql)
        return stmt.use {
            var bindIndex = 1
            for ((_, value) in pairs) {
                bindAny(it, bindIndex++, value)
            }
            for (arg in whereArgs) {
                it.bindString(bindIndex++, arg)
            }
            it.executeUpdateDelete()
        }
    }

    private fun bindAny(stmt: android.database.sqlite.SQLiteStatement, index: Int, value: Any?) {
        when (value) {
            null -> stmt.bindNull(index)
            is Long -> stmt.bindLong(index, value)
            is Double -> stmt.bindDouble(index, value)
            is ByteArray -> stmt.bindBlob(index, value)
            else -> stmt.bindString(index, value.toString())
        }
    }

    fun deleteRow(
        db: SQLiteDatabase,
        tableName: String,
        columns: List<ColumnSchema>,
        row: RowRecord,
        hasRowId: Boolean
    ): Int {
        val (whereClause, whereArgs) = buildRowLocator(columns, row, hasRowId)
        return db.delete(quoteIdentifier(tableName), whereClause, whereArgs)
    }

    private fun buildRowLocator(
        columns: List<ColumnSchema>,
        row: RowRecord,
        hasRowId: Boolean
    ): Pair<String, Array<String>> {
        if (hasRowId && row.internalRowId != null) {
            return "_rowid_ = ?" to arrayOf(row.internalRowId.toString())
        }
        val pkColumns = columns.withIndex().filter { it.value.isPrimaryKey }
        val targetCols = if (pkColumns.isNotEmpty()) pkColumns else columns.withIndex().toList()
        val args = mutableListOf<String>()
        val clause = targetCols.joinToString(" AND ") { (idx, col) ->
            val cell = row.cells.getOrNull(idx) ?: CellValue.NullValue
            val qCol = quoteIdentifier(col.name)
            when (cell) {
                is CellValue.NullValue -> "$qCol IS NULL"
                is CellValue.IntegerValue -> {
                    args.add(cell.value.toString())
                    "$qCol = ?"
                }
                is CellValue.RealValue -> {
                    args.add(cell.value.toString())
                    "$qCol = ?"
                }
                is CellValue.TextValue -> {
                    args.add(cell.value)
                    "$qCol = ?"
                }
                is CellValue.BlobValue -> "$qCol IS NOT NULL"
            }
        }
        return clause to args.toTypedArray()
    }

    private fun parseTypedValue(col: ColumnSchema, input: CellDraftInput): Any? {
        val text = input.textValue
        val upperType = col.type.uppercase()
        return when (input.mode) {
            CellInputMode.NULL -> null
            CellInputMode.TEXT -> text
            CellInputMode.INTEGER -> text.trim().toLongOrNull()
                ?: throw IllegalArgumentException("Kolom '${col.name}' harus berupa bilangan bulat (INTEGER).")
            CellInputMode.REAL -> text.trim().toDoubleOrNull()
                ?: throw IllegalArgumentException("Kolom '${col.name}' harus berupa angka desimal (REAL).")
            CellInputMode.AUTO -> {
                when {
                    upperType.contains("INT") -> text.trim().toLongOrNull() ?: text
                    upperType.contains("REAL") || upperType.contains("FLOA") || upperType.contains("DOUB") ->
                        text.trim().toDoubleOrNull() ?: text
                    else -> text
                }
            }
        }
    }

    fun buildCreateTableSql(tableName: String, drafts: List<NewColumnDraft>): String {
        val sanitizedTable = tableName.trim()
        val colDefs = drafts.map { col ->
            val parts = mutableListOf<String>()
            parts.add(quoteIdentifier(col.name.trim()))
            if (col.type.isNotBlank()) parts.add(col.type.trim().uppercase())
            if (col.isPrimaryKey) {
                parts.add("PRIMARY KEY")
                if (col.isAutoIncrement && col.type.uppercase().contains("INT")) {
                    parts.add("AUTOINCREMENT")
                }
            }
            if (col.isNotNull && !col.isPrimaryKey) {
                parts.add("NOT NULL")
            }
            if (col.defaultValue.isNotBlank()) {
                val dflt = col.defaultValue.trim()
                val formatted = if (dflt.toDoubleOrNull() != null ||
                    dflt.equals("NULL", true) ||
                    dflt.equals("CURRENT_TIMESTAMP", true) ||
                    dflt.startsWith("(") ||
                    (dflt.startsWith("'") && dflt.endsWith("'"))
                ) {
                    dflt
                } else {
                    "'${dflt.replace("'", "''")}'"
                }
                parts.add("DEFAULT $formatted")
            }
            parts.joinToString(" ")
        }
        return "CREATE TABLE ${quoteIdentifier(sanitizedTable)} (\n  ${colDefs.joinToString(",\n  ")}\n);"
    }

    fun createTable(db: SQLiteDatabase, tableName: String, drafts: List<NewColumnDraft>) {
        if (tableName.isBlank()) throw IllegalArgumentException("Nama tabel tidak boleh kosong.")
        if (drafts.isEmpty()) throw IllegalArgumentException("Minimal harus ada 1 kolom.")
        if (drafts.any { it.name.isBlank() }) throw IllegalArgumentException("Semua nama kolom wajib diisi.")
        val sql = buildCreateTableSql(tableName, drafts)
        db.execSQL(sql)
    }

    fun addColumn(
        db: SQLiteDatabase,
        tableName: String,
        columnName: String,
        columnType: String,
        notNull: Boolean,
        defaultValue: String
    ) {
        if (columnName.isBlank()) throw IllegalArgumentException("Nama kolom tidak boleh kosong.")
        if (notNull && defaultValue.isBlank()) {
            throw IllegalArgumentException("Kolom NOT NULL pada tabel yang sudah ada membutuhkan nilai DEFAULT.")
        }
        val sb = StringBuilder()
        sb.append("ALTER TABLE ${quoteIdentifier(tableName)} ADD COLUMN ${quoteIdentifier(columnName.trim())} ${columnType.trim().uppercase()}")
        if (notNull) sb.append(" NOT NULL")
        if (defaultValue.isNotBlank()) {
            val dflt = defaultValue.trim()
            val formatted = if (dflt.toDoubleOrNull() != null ||
                dflt.equals("NULL", true) ||
                dflt.equals("CURRENT_TIMESTAMP", true) ||
                (dflt.startsWith("'") && dflt.endsWith("'"))
            ) {
                dflt
            } else {
                "'${dflt.replace("'", "''")}'"
            }
            sb.append(" DEFAULT $formatted")
        }
        db.execSQL(sb.toString())
    }

    fun changeColumnType(
        db: SQLiteDatabase,
        tableName: String,
        columnName: String,
        newType: String,
        castExistingValues: Boolean
    ) {
        val targetType = newType.trim().uppercase()
        if (targetType.isBlank()) throw IllegalArgumentException("Tipe data baru tidak boleh kosong.")

        val columns = getTableColumns(db, tableName)
        if (columns.none { it.name == columnName }) {
            throw IllegalArgumentException("Kolom '$columnName' tidak ditemukan di tabel '$tableName'.")
        }

        val originalCreateSql = getTableCreateSql(db, tableName)
        val foreignKeys = getTableForeignKeys(db, tableName)
        val indexes = getTableIndexes(db, tableName)

        // Collect user-created indexes and triggers to recreate after table rebuild
        val dependentObjectsSql = mutableListOf<String>()
        db.rawQuery(
            "SELECT sql FROM sqlite_master WHERE type IN ('index', 'trigger') AND tbl_name = ? AND sql IS NOT NULL",
            arrayOf(tableName)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val objSql = cursor.getString(0)
                if (!objSql.isNullOrBlank()) {
                    dependentObjectsSql.add(objSql)
                }
            }
        }

        val pkColumns = columns.filter { it.isPrimaryKey }.sortedBy { it.primaryKeyOrder }
        val hasSinglePk = pkColumns.size == 1
        val hadAutoIncrement = originalCreateSql.uppercase().contains("AUTOINCREMENT")
        val hasWithoutRowId = originalCreateSql.uppercase().contains("WITHOUT ROWID")

        val tempTable = "__sqlite_studio_rebuild_${System.currentTimeMillis()}"
        val definitions = mutableListOf<String>()

        for (col in columns) {
            val colType = if (col.name == columnName) targetType else col.type.trim()
            val parts = mutableListOf<String>()
            parts.add(quoteIdentifier(col.name))
            if (colType.isNotBlank()) parts.add(colType)

            if (hasSinglePk && col.isPrimaryKey) {
                parts.add("PRIMARY KEY")
                if (hadAutoIncrement && colType.equals("INTEGER", ignoreCase = true)) {
                    parts.add("AUTOINCREMENT")
                }
            } else if (col.notNull) {
                parts.add("NOT NULL")
            }

            if (col.defaultValue != null) {
                parts.add("DEFAULT ${col.defaultValue}")
            }
            definitions.add(parts.joinToString(" "))
        }

        if (pkColumns.size > 1) {
            val pkColsSql = pkColumns.joinToString(", ") { quoteIdentifier(it.name) }
            definitions.add("PRIMARY KEY ($pkColsSql)")
        }

        for (idx in indexes.filter { it.origin == "u" && it.columns.isNotEmpty() }) {
            val uCols = idx.columns.joinToString(", ") { quoteIdentifier(it) }
            definitions.add("UNIQUE ($uCols)")
        }

        val fkGroups = foreignKeys.groupBy { it.id }
        for ((_, group) in fkGroups) {
            val first = group.first()
            val fromCols = group.joinToString(", ") { quoteIdentifier(it.fromColumn) }
            val toCols = group.joinToString(", ") { quoteIdentifier(it.toColumn) }
            val fkBuilder = StringBuilder("FOREIGN KEY ($fromCols) REFERENCES ${quoteIdentifier(first.table)} ($toCols)")
            if (first.onUpdate.isNotBlank() && !first.onUpdate.equals("NO ACTION", ignoreCase = true)) {
                fkBuilder.append(" ON UPDATE ${first.onUpdate}")
            }
            if (first.onDelete.isNotBlank() && !first.onDelete.equals("NO ACTION", ignoreCase = true)) {
                fkBuilder.append(" ON DELETE ${first.onDelete}")
            }
            definitions.add(fkBuilder.toString())
        }

        val withoutRowIdSuffix = if (hasWithoutRowId) " WITHOUT ROWID" else ""
        val createTempSql = "CREATE TABLE ${quoteIdentifier(tempTable)} (${definitions.joinToString(", ")})$withoutRowIdSuffix;"

        val colNamesSql = columns.joinToString(", ") { quoteIdentifier(it.name) }
        val selectExprSql = columns.joinToString(", ") { col ->
            val qCol = quoteIdentifier(col.name)
            if (col.name == columnName && castExistingValues) {
                "CASE WHEN $qCol IS NULL THEN NULL ELSE CAST($qCol AS $targetType) END"
            } else {
                qCol
            }
        }

        val fkWasEnabled = db.rawQuery("PRAGMA foreign_keys", null).use { c ->
            c.moveToFirst() && c.getInt(0) != 0
        }

        if (fkWasEnabled) {
            db.execSQL("PRAGMA foreign_keys = OFF")
        }
        try {
            db.beginTransaction()
            try {
                db.execSQL(createTempSql)
                db.execSQL("INSERT INTO ${quoteIdentifier(tempTable)} ($colNamesSql) SELECT $selectExprSql FROM ${quoteIdentifier(tableName)}")
                db.execSQL("DROP TABLE ${quoteIdentifier(tableName)}")
                db.execSQL("ALTER TABLE ${quoteIdentifier(tempTable)} RENAME TO ${quoteIdentifier(tableName)}")
                for (depSql in dependentObjectsSql) {
                    db.execSQL(depSql)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            if (fkWasEnabled) {
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }
    }

    fun renameTable(db: SQLiteDatabase, oldName: String, newName: String) {
        if (newName.isBlank()) throw IllegalArgumentException("Nama tabel baru tidak boleh kosong.")
        db.execSQL("ALTER TABLE ${quoteIdentifier(oldName)} RENAME TO ${quoteIdentifier(newName.trim())}")
    }

    fun createIndex(
        db: SQLiteDatabase,
        tableName: String,
        indexName: String,
        columnName: String,
        unique: Boolean
    ) {
        if (indexName.isBlank()) throw IllegalArgumentException("Nama indeks tidak boleh kosong.")
        val uniqueKeyword = if (unique) "UNIQUE " else ""
        db.execSQL(
            "CREATE ${uniqueKeyword}INDEX ${quoteIdentifier(indexName.trim())} ON ${quoteIdentifier(tableName)} (${quoteIdentifier(columnName)})"
        )
    }

    fun dropTableOrView(db: SQLiteDatabase, name: String, isView: Boolean) {
        val kind = if (isView) "VIEW" else "TABLE"
        db.execSQL("DROP $kind IF EXISTS ${quoteIdentifier(name)}")
    }

    fun truncateTable(db: SQLiteDatabase, tableName: String) {
        db.execSQL("DELETE FROM ${quoteIdentifier(tableName)}")
    }

    fun hasNonQueryStatement(rawSql: String): Boolean {
        val statements = splitSqlStatements(rawSql)
        return statements.any { !isQueryStatement(it) }
    }

    fun executeRawSql(db: SQLiteDatabase, rawSql: String): SqlExecutionResult {
        val start = System.nanoTime()
        val statements = splitSqlStatements(rawSql)
        if (statements.isEmpty()) {
            return SqlExecutionResult.ErrorResult("Masukkan perintah SQL terlebih dahulu.", 0L)
        }

        val executableStatements = statements.filterNot { isTransactionControlStatement(it) }
        if (executableStatements.isEmpty()) {
            val elapsed = (System.nanoTime() - start) / 1_000_000L
            return SqlExecutionResult.MutationResult(
                affectedRows = 0L,
                elapsedMs = elapsed,
                message = "Blok transaksi selesai (0 baris terpengaruh)."
            )
        }

        val disablesForeignKeys = executableStatements.any { isForeignKeysOffPragma(it) }
        val fkWasEnabled = if (disablesForeignKeys) {
            db.rawQuery("PRAGMA foreign_keys", null).use { c ->
                c.moveToFirst() && c.getInt(0) != 0
            }
        } else {
            false
        }

        return try {
            if (executableStatements.size == 1 && isQueryStatement(executableStatements.first())) {
                val sql = executableStatements.first()
                val maxRows = 500
                db.rawQuery(sql, null).use { cursor ->
                    val colNames = cursor.columnNames.toList()
                    val rows = mutableListOf<List<CellValue>>()
                    var truncated = false
                    while (cursor.moveToNext()) {
                        if (rows.size >= maxRows) {
                            truncated = true
                            break
                        }
                        val row = ArrayList<CellValue>(colNames.size)
                        for (i in colNames.indices) {
                            row.add(readCellValue(cursor, i))
                        }
                        rows.add(row)
                    }
                    val elapsed = (System.nanoTime() - start) / 1_000_000L
                    SqlExecutionResult.QueryResult(
                        columns = colNames,
                        rows = rows,
                        elapsedMs = elapsed,
                        truncated = truncated
                    )
                }
            } else {
                if (disablesForeignKeys && fkWasEnabled) {
                    db.execSQL("PRAGMA foreign_keys = OFF")
                }
                var totalAffected = 0L
                var executedCount = 0
                var lastQueryResult: SqlExecutionResult.QueryResult? = null
                try {
                    db.beginTransaction()
                    try {
                        for ((idx, stmt) in executableStatements.withIndex()) {
                            if (isForeignKeysPragma(stmt)) {
                                continue
                            }
                            if (idx == executableStatements.lastIndex && isQueryStatement(stmt)) {
                                val maxRows = 500
                                db.rawQuery(stmt, null).use { cursor ->
                                    val colNames = cursor.columnNames.toList()
                                    val rows = mutableListOf<List<CellValue>>()
                                    var truncated = false
                                    while (cursor.moveToNext()) {
                                        if (rows.size >= maxRows) {
                                            truncated = true
                                            break
                                        }
                                        val row = ArrayList<CellValue>(colNames.size)
                                        for (i in colNames.indices) {
                                            row.add(readCellValue(cursor, i))
                                        }
                                        rows.add(row)
                                    }
                                    val elapsed = (System.nanoTime() - start) / 1_000_000L
                                    lastQueryResult = SqlExecutionResult.QueryResult(
                                        columns = colNames,
                                        rows = rows,
                                        elapsedMs = elapsed,
                                        truncated = truncated
                                    )
                                }
                            } else {
                                db.execSQL(stmt)
                                db.rawQuery("SELECT changes()", null).use { c ->
                                    if (c.moveToFirst()) totalAffected += c.getLong(0)
                                }
                            }
                            executedCount++
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                } finally {
                    if (disablesForeignKeys && fkWasEnabled) {
                        runCatching { db.execSQL("PRAGMA foreign_keys = ON") }
                    }
                }
                val elapsed = (System.nanoTime() - start) / 1_000_000L
                lastQueryResult ?: SqlExecutionResult.MutationResult(
                    affectedRows = totalAffected,
                    elapsedMs = elapsed,
                    message = "${executedCount.coerceAtLeast(executableStatements.size)} perintah berhasil dijalankan ($totalAffected baris terpengaruh)."
                )
            }
        } catch (e: Exception) {
            val elapsed = (System.nanoTime() - start) / 1_000_000L
            SqlExecutionResult.ErrorResult(
                errorMessage = e.message ?: "Terjadi kesalahan saat mengeksekusi SQL.",
                elapsedMs = elapsed
            )
        }
    }

    fun exportTableToCsv(db: SQLiteDatabase, tableName: String, outputStream: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8))
        db.rawQuery("SELECT * FROM ${quoteIdentifier(tableName)}", null).use { cursor ->
            val colNames = cursor.columnNames
            writer.write(colNames.joinToString(",") { escapeCsv(it) })
            writer.newLine()
            while (cursor.moveToNext()) {
                val rowValues = ArrayList<String>(colNames.size)
                for (i in colNames.indices) {
                    val cell = readCellValue(cursor, i)
                    rowValues.add(
                        when (cell) {
                            is CellValue.NullValue -> ""
                            else -> escapeCsv(cell.displayString())
                        }
                    )
                }
                writer.write(rowValues.joinToString(","))
                writer.newLine()
            }
        }
        writer.flush()
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    private fun isQueryStatement(sql: String): Boolean {
        val stripped = stripLeadingComments(sql).trimStart()
        val firstWord = stripped.takeWhile { it.isLetter() }.uppercase()
        return firstWord in setOf("SELECT", "PRAGMA", "WITH", "EXPLAIN", "VALUES")
    }

    private fun isTransactionControlStatement(sql: String): Boolean {
        val normalized = stripLeadingComments(sql)
            .trim()
            .replace(Regex("\\s+"), " ")
            .uppercase()
        return normalized == "BEGIN" ||
            normalized == "BEGIN TRANSACTION" ||
            normalized == "BEGIN DEFERRED" ||
            normalized == "BEGIN DEFERRED TRANSACTION" ||
            normalized == "BEGIN IMMEDIATE" ||
            normalized == "BEGIN IMMEDIATE TRANSACTION" ||
            normalized == "BEGIN EXCLUSIVE" ||
            normalized == "BEGIN EXCLUSIVE TRANSACTION" ||
            normalized == "COMMIT" ||
            normalized == "COMMIT TRANSACTION" ||
            normalized == "END" ||
            normalized == "END TRANSACTION"
    }

    private fun isForeignKeysPragma(sql: String): Boolean {
        val normalized = stripLeadingComments(sql)
            .trim()
            .replace(Regex("\\s+"), "")
            .uppercase()
        return normalized.startsWith("PRAGMAFOREIGN_KEYS=")
    }

    private fun isForeignKeysOffPragma(sql: String): Boolean {
        val normalized = stripLeadingComments(sql)
            .trim()
            .replace(Regex("\\s+"), "")
            .uppercase()
        return normalized == "PRAGMAFOREIGN_KEYS=OFF" || normalized == "PRAGMAFOREIGN_KEYS=0"
    }

    private fun stripLeadingComments(sql: String): String {
        var i = 0
        while (i < sql.length) {
            when {
                sql[i] == '\uFEFF' || sql[i].isWhitespace() -> i++
                sql.startsWith("--", i) -> {
                    val nl = sql.indexOf('\n', i)
                    i = if (nl == -1) sql.length else nl + 1
                }
                sql.startsWith("/*", i) -> {
                    val end = sql.indexOf("*/", i + 2)
                    i = if (end == -1) sql.length else end + 2
                }
                else -> break
            }
        }
        return sql.substring(i)
    }

    fun splitSqlStatements(sql: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        var inSingleQuote = false
        var inDoubleQuote = false
        var inLineComment = false
        var inBlockComment = false

        while (i < sql.length) {
            val c = sql[i]
            val next = if (i + 1 < sql.length) sql[i + 1] else '\u0000'
            when {
                inLineComment -> {
                    current.append(c)
                    if (c == '\n') inLineComment = false
                }
                inBlockComment -> {
                    current.append(c)
                    if (c == '*' && next == '/') {
                        current.append('/')
                        i++
                        inBlockComment = false
                    }
                }
                inSingleQuote -> {
                    current.append(c)
                    if (c == '\'' && next == '\'') {
                        current.append('\'')
                        i++
                    } else if (c == '\'') {
                        inSingleQuote = false
                    }
                }
                inDoubleQuote -> {
                    current.append(c)
                    if (c == '"' && next == '"') {
                        current.append('"')
                        i++
                    } else if (c == '"') {
                        inDoubleQuote = false
                    }
                }
                c == '-' && next == '-' -> {
                    current.append("--")
                    i++
                    inLineComment = true
                }
                c == '/' && next == '*' -> {
                    current.append("/*")
                    i++
                    inBlockComment = true
                }
                c == '\'' -> {
                    current.append(c)
                    inSingleQuote = true
                }
                c == '"' -> {
                    current.append(c)
                    inDoubleQuote = true
                }
                c == ';' -> {
                    val cleaned = stripLeadingComments(current.toString()).trim()
                    if (cleaned.isNotEmpty()) {
                        result.add(cleaned)
                    }
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        val tailCleaned = stripLeadingComments(current.toString()).trim()
        if (tailCleaned.isNotEmpty()) {
            result.add(tailCleaned)
        }
        return result
    }
}
