package com.example.data

data class DatabaseEntry(
    val id: String,
    val displayName: String,
    val localPath: String,
    val externalUriString: String? = null,
    val lastModifiedMillis: Long = System.currentTimeMillis(),
    val sizeBytes: Long = 0L,
    val tableCount: Int = 0,
    val hasUnsavedExternalChanges: Boolean = false
)

data class TableSummary(
    val name: String,
    val type: String, // "table" or "view"
    val rowCount: Long,
    val columnCount: Int,
    val createSql: String
) {
    val isView: Boolean get() = type.equals("view", ignoreCase = true)
    val isSystemTable: Boolean get() = name.startsWith("sqlite_") || name == "android_metadata"
}

data class ColumnSchema(
    val cid: Int,
    val name: String,
    val type: String,
    val notNull: Boolean,
    val defaultValue: String?,
    val primaryKeyOrder: Int
) {
    val isPrimaryKey: Boolean get() = primaryKeyOrder > 0
}

data class IndexSchema(
    val name: String,
    val unique: Boolean,
    val origin: String,
    val columns: List<String>
)

data class ForeignKeySchema(
    val id: Int,
    val table: String,
    val fromColumn: String,
    val toColumn: String,
    val onUpdate: String,
    val onDelete: String
)

sealed class CellValue {
    data object NullValue : CellValue()
    data class IntegerValue(val value: Long) : CellValue()
    data class RealValue(val value: Double) : CellValue()
    data class TextValue(val value: String) : CellValue()
    data class BlobValue(val bytes: ByteArray) : CellValue() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is BlobValue) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    val isNull: Boolean get() = this is NullValue

    fun displayString(): String = when (this) {
        is NullValue -> "NULL"
        is IntegerValue -> value.toString()
        is RealValue -> if (value % 1.0 == 0.0 && value in -9e15..9e15) {
            value.toString()
        } else {
            value.toString()
        }
        is TextValue -> value
        is BlobValue -> "<BLOB ${bytes.size} B>"
    }

    fun editableText(): String = when (this) {
        is NullValue -> ""
        is IntegerValue -> value.toString()
        is RealValue -> value.toString()
        is TextValue -> value
        is BlobValue -> bytes.joinToString("") { "%02X".format(it) }
    }

    fun typeBadge(): String = when (this) {
        is NullValue -> "NULL"
        is IntegerValue -> "INT"
        is RealValue -> "REAL"
        is TextValue -> "TEXT"
        is BlobValue -> "BLOB"
    }
}

data class RowRecord(
    val internalRowId: Long?,
    val cells: List<CellValue>
)

data class TablePageData(
    val tableName: String,
    val isView: Boolean,
    val columns: List<ColumnSchema>,
    val rows: List<RowRecord>,
    val totalFilteredRows: Long,
    val page: Int,
    val pageSize: Int,
    val hasRowId: Boolean
)

enum class CellInputMode {
    AUTO,
    TEXT,
    INTEGER,
    REAL,
    NULL
}

data class CellDraftInput(
    val columnName: String,
    val textValue: String,
    val isNull: Boolean,
    val mode: CellInputMode = CellInputMode.AUTO
)

data class NewColumnDraft(
    val id: String,
    val name: String,
    val type: String = "TEXT",
    val isPrimaryKey: Boolean = false,
    val isAutoIncrement: Boolean = false,
    val isNotNull: Boolean = false,
    val defaultValue: String = ""
)

sealed class SqlExecutionResult {
    data class QueryResult(
        val columns: List<String>,
        val rows: List<List<CellValue>>,
        val elapsedMs: Long,
        val truncated: Boolean
    ) : SqlExecutionResult()

    data class MutationResult(
        val affectedRows: Long,
        val elapsedMs: Long,
        val message: String
    ) : SqlExecutionResult()

    data class ErrorResult(
        val errorMessage: String,
        val elapsedMs: Long
    ) : SqlExecutionResult()
}

data class SqlHistoryItem(
    val sql: String,
    val timestampMillis: Long,
    val isSuccess: Boolean,
    val summary: String
)
