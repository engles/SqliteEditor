package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CellDraftInput
import com.example.data.CellInputMode
import com.example.data.CellValue
import com.example.data.DatabaseStorageManager
import com.example.data.NewColumnDraft
import com.example.data.SqlExecutionResult
import com.example.data.SqliteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SqliteEngineTest {

    @Test
    fun `splitSqlStatements respects quotes and comments`() {
        val sql = """
            -- comment with ; semicolon
            INSERT INTO users (name) VALUES ('a;b');
            /* multi
               line ; comment */
            SELECT * FROM users;
        """.trimIndent()
        val stmts = SqliteEngine.splitSqlStatements(sql)
        assertEquals(2, stmts.size)
        assertTrue(stmts[0].contains("'a;b'"))
        assertTrue(stmts[1].startsWith("SELECT"))
    }

    @Test
    fun `sample database supports CRUD, schema alteration, SQL console, and CSV export`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = DatabaseStorageManager(context)
        val entry = storage.createSampleDatabase()
        assertEquals("toko_contoh.db", entry.displayName)
        assertEquals(3, entry.tableCount)

        val db = SqliteEngine.openDatabase(entry.localPath)
        try {
            // Create custom table
            SqliteEngine.createTable(
                db = db,
                tableName = "catatan",
                drafts = listOf(
                    NewColumnDraft(id = "1", name = "id", type = "INTEGER", isPrimaryKey = true, isAutoIncrement = true),
                    NewColumnDraft(id = "2", name = "judul", type = "TEXT", isNotNull = true),
                    NewColumnDraft(id = "3", name = "skor", type = "REAL")
                )
            )
            val cols = SqliteEngine.getTableColumns(db, "catatan")
            assertEquals(3, cols.size)

            // Insert row
            val rowId = SqliteEngine.insertRow(
                db = db,
                tableName = "catatan",
                columns = cols,
                inputs = listOf(
                    CellDraftInput("id", "", isNull = false),
                    CellDraftInput("judul", "Uji Coba", isNull = false, CellInputMode.TEXT),
                    CellDraftInput("skor", "9.5", isNull = false, CellInputMode.REAL)
                )
            )
            assertTrue(rowId > 0)

            // Query page
            val page = SqliteEngine.queryTablePage(
                db = db,
                tableName = "catatan",
                isView = false,
                searchQuery = "Uji",
                sortColumn = "judul",
                sortAscending = true,
                page = 0,
                pageSize = 20
            )
            assertEquals(1, page.rows.size)
            assertEquals("Uji Coba", (page.rows[0].cells[1] as CellValue.TextValue).value)

            // Update row
            val updated = SqliteEngine.updateRow(
                db = db,
                tableName = "catatan",
                columns = cols,
                originalRow = page.rows[0],
                hasRowId = page.hasRowId,
                inputs = listOf(
                    CellDraftInput("id", page.rows[0].cells[0].editableText(), isNull = false),
                    CellDraftInput("judul", "Diperbarui", isNull = false),
                    CellDraftInput("skor", "", isNull = true)
                )
            )
            assertEquals(1, updated)

            // Verify NULL and updated value via SQL Console
            val res = SqliteEngine.executeRawSql(db, "SELECT judul, skor FROM catatan;")
            assertTrue(res is SqlExecutionResult.QueryResult)
            val queryRes = res as SqlExecutionResult.QueryResult
            assertEquals("Diperbarui", (queryRes.rows[0][0] as CellValue.TextValue).value)
            assertTrue(queryRes.rows[0][1] is CellValue.NullValue)

            // Export CSV
            val out = ByteArrayOutputStream()
            SqliteEngine.exportTableToCsv(db, "catatan", out)
            val csv = out.toString("UTF-8")
            assertTrue(csv.contains("id,judul,skor"))
            assertTrue(csv.contains("Diperbarui"))

            // Alter table add column & delete row
            SqliteEngine.addColumn(db, "catatan", "aktif", "INTEGER", notNull = true, defaultValue = "1")
            assertEquals(4, SqliteEngine.getTableColumns(db, "catatan").size)

            val reloadedPage = SqliteEngine.queryTablePage(db, "catatan", false, "", null, true, 0, 20)
            val deleted = SqliteEngine.deleteRow(db, "catatan", reloadedPage.columns, reloadedPage.rows[0], reloadedPage.hasRowId)
            assertEquals(1, deleted)

            // Test changing column type on sample table 'produk' (harga INTEGER -> REAL with CAST, preserving index & FK)
            SqliteEngine.changeColumnType(
                db = db,
                tableName = "produk",
                columnName = "harga",
                newType = "REAL",
                castExistingValues = true
            )
            val produkCols = SqliteEngine.getTableColumns(db, "produk")
            val hargaCol = produkCols.first { it.name == "harga" }
            assertEquals("REAL", hargaCol.type)
            val produkIndexes = SqliteEngine.getTableIndexes(db, "produk")
            assertTrue(produkIndexes.any { it.name == "idx_produk_nama" })
            val produkFks = SqliteEngine.getTableForeignKeys(db, "produk")
            assertEquals(1, produkFks.size)
            val produkPage = SqliteEngine.queryTablePage(db, "produk", false, "", null, true, 0, 10)
            val hargaIdx = produkCols.indexOfFirst { it.name == "harga" }
            assertTrue(produkPage.rows[0].cells[hargaIdx] is CellValue.RealValue)
        } finally {
            db.close()
            storage.deleteEntry(entry)
        }
    }
}
