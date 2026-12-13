package com.ejsoft.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class DatabaseStorageManager(private val context: Context) {

    private val workspaceDir: File
        get() = File(context.filesDir, "sqlite_workspace").apply { mkdirs() }

    private val registryFile: File
        get() = File(workspaceDir, "registry.json")

    fun loadEntries(): List<DatabaseEntry> {
        if (!registryFile.exists()) return emptyList()
        return runCatching {
            val text = registryFile.readText()
            val array = JSONArray(text)
            val entries = mutableListOf<DatabaseEntry>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val localPath = obj.getString("localPath")
                val file = File(localPath)
                if (!file.exists()) continue
                entries.add(
                    DatabaseEntry(
                        id = obj.getString("id"),
                        displayName = obj.getString("displayName"),
                        localPath = localPath,
                        externalUriString = obj.optString("externalUriString").takeIf { it.isNotBlank() },
                        lastModifiedMillis = file.lastModified(),
                        sizeBytes = file.length(),
                        tableCount = SqliteEngine.countUserTables(localPath),
                        hasUnsavedExternalChanges = obj.optBoolean("hasUnsavedExternalChanges", false)
                    )
                )
            }
            entries.sortedByDescending { it.lastModifiedMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveEntries(entries: List<DatabaseEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("displayName", entry.displayName)
                put("localPath", entry.localPath)
                put("externalUriString", entry.externalUriString ?: "")
                put("lastModifiedMillis", entry.lastModifiedMillis)
                put("sizeBytes", entry.sizeBytes)
                put("tableCount", entry.tableCount)
                put("hasUnsavedExternalChanges", entry.hasUnsavedExternalChanges)
            }
            array.put(obj)
        }
        registryFile.writeText(array.toString())
    }

    fun importFromUri(uri: Uri): DatabaseEntry {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }

        val displayName = resolveDisplayName(uri) ?: "database_${System.currentTimeMillis()}.db"
        val id = UUID.randomUUID().toString()
        val targetFile = File(workspaceDir, "${id}.db")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(targetFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Tidak dapat membaca file yang dipilih.")

        // Validate SQLite 3 magic header (16 bytes: "SQLite format 3\u0000") or 0-byte empty file
        if (targetFile.length() > 0) {
            val header = ByteArray(16)
            val readBytes = FileInputStream(targetFile).use { it.read(header) }
            val magic = String(header, 0, readBytes.coerceAtLeast(0), Charsets.US_ASCII)
            if (!magic.startsWith("SQLite format 3")) {
                targetFile.delete()
                throw IllegalArgumentException("File '$displayName' bukan database SQLite 3 yang valid.")
            }
        }

        val entry = DatabaseEntry(
            id = id,
            displayName = displayName,
            localPath = targetFile.absolutePath,
            externalUriString = uri.toString(),
            lastModifiedMillis = targetFile.lastModified(),
            sizeBytes = targetFile.length(),
            tableCount = SqliteEngine.countUserTables(targetFile.absolutePath),
            hasUnsavedExternalChanges = false
        )
        val updated = listOf(entry) + loadEntries()
        saveEntries(updated)
        return entry
    }

    fun createNewDatabase(rawName: String): DatabaseEntry {
        val trimmed = rawName.trim()
        if (trimmed.isBlank()) throw IllegalArgumentException("Nama file database tidak boleh kosong.")
        val fileName = if (trimmed.endsWith(".db", true) ||
            trimmed.endsWith(".sqlite", true) ||
            trimmed.endsWith(".sqlite3", true)
        ) {
            trimmed
        } else {
            "$trimmed.db"
        }

        val id = UUID.randomUUID().toString()
        val targetFile = File(workspaceDir, "$id.db")
        SQLiteDatabase.openOrCreateDatabase(targetFile, null).use { db ->
            db.execSQL("PRAGMA user_version = 1;")
        }

        val entry = DatabaseEntry(
            id = id,
            displayName = fileName,
            localPath = targetFile.absolutePath,
            externalUriString = null,
            lastModifiedMillis = targetFile.lastModified(),
            sizeBytes = targetFile.length(),
            tableCount = 0,
            hasUnsavedExternalChanges = false
        )
        val updated = listOf(entry) + loadEntries()
        saveEntries(updated)
        return entry
    }

    fun createSampleDatabase(): DatabaseEntry {
        val id = UUID.randomUUID().toString()
        val targetFile = File(workspaceDir, "$id.db")
        SQLiteDatabase.openOrCreateDatabase(targetFile, null).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON;")
            db.execSQL(
                """
                CREATE TABLE kategori (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nama TEXT NOT NULL,
                    deskripsi TEXT
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE produk (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    kode TEXT NOT NULL UNIQUE,
                    nama TEXT NOT NULL,
                    harga INTEGER NOT NULL,
                    stok INTEGER NOT NULL DEFAULT 0,
                    kategori_id INTEGER REFERENCES kategori(id) ON DELETE SET NULL
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE pelanggan (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nama TEXT NOT NULL,
                    email TEXT,
                    kota TEXT NOT NULL DEFAULT 'Jakarta'
                );
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE INDEX idx_produk_nama ON produk (nama);
                """.trimIndent()
            )
            db.execSQL("INSERT INTO kategori (nama, deskripsi) VALUES ('Elektronik', 'Perangkat & aksesoris kerja');")
            db.execSQL("INSERT INTO kategori (nama, deskripsi) VALUES ('Alat Tulis', 'Kebutuhan kantor & catatan');")
            db.execSQL("INSERT INTO kategori (nama, deskripsi) VALUES ('Minuman', 'Kopi & minuman seduh');")

            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('EL-001', 'Keyboard Mekanik TKL', 650000, 14, 1);")
            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('EL-002', 'Mouse Nirkabel Silent', 245000, 28, 1);")
            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('EL-003', 'Hub USB-C 7-in-1', 389000, 9, 1);")
            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('AT-001', 'Buku Catatan Grid A5', 45000, 50, 2);")
            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('AT-002', 'Pena Gel Hitam 0.5mm', 12000, 120, 2);")
            db.execSQL("INSERT INTO produk (kode, nama, harga, stok, kategori_id) VALUES ('MN-001', 'Biji Kopi Arabika 250g', 95000, 22, 3);")

            db.execSQL("INSERT INTO pelanggan (nama, email, kota) VALUES ('Raka Pratama', 'raka@contoh.id', 'Bandung');")
            db.execSQL("INSERT INTO pelanggan (nama, email, kota) VALUES ('Sinta Dewi', 'sinta@contoh.id', 'Surabaya');")
            db.execSQL("INSERT INTO pelanggan (nama, email, kota) VALUES ('Budi Santoso', NULL, 'Yogyakarta');")
        }

        val entry = DatabaseEntry(
            id = id,
            displayName = "toko_contoh.db",
            localPath = targetFile.absolutePath,
            externalUriString = null,
            lastModifiedMillis = targetFile.lastModified(),
            sizeBytes = targetFile.length(),
            tableCount = SqliteEngine.countUserTables(targetFile.absolutePath),
            hasUnsavedExternalChanges = false
        )
        val updated = listOf(entry) + loadEntries()
        saveEntries(updated)
        return entry
    }

    fun markModified(entryId: String, hasExternalChanges: Boolean) {
        val entries = loadEntries().map { item ->
            if (item.id == entryId) {
                val file = File(item.localPath)
                item.copy(
                    lastModifiedMillis = file.lastModified(),
                    sizeBytes = file.length(),
                    tableCount = SqliteEngine.countUserTables(item.localPath),
                    hasUnsavedExternalChanges = if (item.externalUriString != null) hasExternalChanges else false
                )
            } else {
                item
            }
        }
        saveEntries(entries)
    }

    fun renameEntry(entryId: String, newDisplayName: String) {
        val trimmed = newDisplayName.trim()
        if (trimmed.isBlank()) return
        val entries = loadEntries().map {
            if (it.id == entryId) it.copy(displayName = trimmed) else it
        }
        saveEntries(entries)
    }

    fun syncToExternalUri(entry: DatabaseEntry) {
        val uriStr = entry.externalUriString
            ?: throw IllegalStateException("Database ini bersifat lokal dan belum tertaut ke file eksternal.")
        val uri = Uri.parse(uriStr)
        copyLocalDbToUri(entry.localPath, uri)
        markModified(entry.id, hasExternalChanges = false)
    }

    fun exportToUri(entry: DatabaseEntry, targetUri: Uri) {
        copyLocalDbToUri(entry.localPath, targetUri)
    }

    private fun copyLocalDbToUri(localPath: String, uri: Uri) {
        val sourceFile = File(localPath)
        if (!sourceFile.exists()) throw IllegalStateException("File database lokal tidak ditemukan.")

        val outStream = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")
        }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
        ?: throw IllegalStateException("Izin tulis ke file tujuan ditolak oleh sistem.")

        outStream.use { output ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(output)
            }
            output.flush()
        }
    }

    fun deleteEntry(entry: DatabaseEntry) {
        val base = File(entry.localPath)
        base.delete()
        File("${entry.localPath}-wal").delete()
        File("${entry.localPath}-shm").delete()
        File("${entry.localPath}-journal").delete()
        val remaining = loadEntries().filterNot { it.id == entry.id }
        saveEntries(remaining)
    }

    fun readSqlFileFromUri(uri: Uri): SqlFileContent {
        val displayName = resolveDisplayName(uri) ?: "skrip.sql"
        val maxBytes = 5 * 1024 * 1024 // 5 MB safety limit
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Ukuran file '$displayName' melebihi batas 5 MB.")
                }
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: throw IllegalStateException("Tidak dapat membaca file '$displayName'.")

        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("File '$displayName' kosong.")
        }

        if (rawBytes.any { it == 0.toByte() }) {
            throw IllegalArgumentException("File '$displayName' tampak seperti file biner, bukan skrip teks .sql.")
        }

        val text = String(rawBytes, Charsets.UTF_8).removePrefix("\uFEFF")
        if (text.isBlank()) {
            throw IllegalArgumentException("File '$displayName' tidak berisi perintah SQL.")
        }

        return SqlFileContent(
            fileName = displayName,
            content = text,
            sizeBytes = rawBytes.size.toLong()
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}

data class SqlFileContent(
    val fileName: String,
    val content: String,
    val sizeBytes: Long
)
