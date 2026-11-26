package com.kiyp.app.data.nlp

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NlpDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "kiyp_nlp.db"
        private const val DATABASE_VERSION = 2

        private const val TABLE_BIGRAMS = "bigrams"
        private const val TABLE_TRIGRAMS = "trigrams"
        private const val COL_WORD1 = "word1"
        private const val COL_WORD2 = "word2"
        private const val COL_WORD3 = "word3"
        private const val COL_COUNT = "count"
        private const val COL_LAST_USED = "last_used"

        private const val MAX_BIGRAM_CAPACITY = 100000
        private const val MAX_TRIGRAM_CAPACITY = 100000
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableQuery = """
            CREATE TABLE IF NOT EXISTS $TABLE_BIGRAMS (
                $COL_WORD1 TEXT NOT NULL,
                $COL_WORD2 TEXT NOT NULL,
                $COL_COUNT INTEGER NOT NULL DEFAULT 1,
                $COL_LAST_USED INTEGER NOT NULL,
                PRIMARY KEY ($COL_WORD1, $COL_WORD2)
            )
        """.trimIndent()
        db.execSQL(createTableQuery)

        val createIndexQuery = """
            CREATE INDEX IF NOT EXISTS idx_word1_count ON $TABLE_BIGRAMS ($COL_WORD1, $COL_COUNT DESC, $COL_LAST_USED DESC)
        """.trimIndent()
        db.execSQL(createIndexQuery)

        createTrigramsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createTrigramsTable(db)
        }
    }

    private fun createTrigramsTable(db: SQLiteDatabase) {
        val createTrigramsSql = """
            CREATE TABLE IF NOT EXISTS $TABLE_TRIGRAMS (
                $COL_WORD1 TEXT NOT NULL,
                $COL_WORD2 TEXT NOT NULL,
                $COL_WORD3 TEXT NOT NULL,
                $COL_COUNT INTEGER NOT NULL DEFAULT 1,
                $COL_LAST_USED INTEGER NOT NULL,
                PRIMARY KEY ($COL_WORD1, $COL_WORD2, $COL_WORD3)
            )
        """.trimIndent()
        db.execSQL(createTrigramsSql)

        val createTrigramIdxSql = """
            CREATE INDEX IF NOT EXISTS idx_trigram_w1_w2 ON $TABLE_TRIGRAMS ($COL_WORD1, $COL_WORD2, $COL_COUNT DESC, $COL_LAST_USED DESC)
        """.trimIndent()
        db.execSQL(createTrigramIdxSql)
    }

    fun insertOrUpdateBatch(pairs: List<Pair<String, String>>) {
        if (pairs.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val sql = """
                INSERT INTO $TABLE_BIGRAMS ($COL_WORD1, $COL_WORD2, $COL_COUNT, $COL_LAST_USED)
                VALUES (?, ?, 1, ?)
                ON CONFLICT($COL_WORD1, $COL_WORD2) DO UPDATE SET
                    $COL_COUNT = $COL_COUNT + 1,
                    $COL_LAST_USED = ?
            """.trimIndent()
            val stmt = db.compileStatement(sql)

            for (pair in pairs) {
                stmt.bindString(1, pair.first)
                stmt.bindString(2, pair.second)
                stmt.bindLong(3, now)
                stmt.bindLong(4, now)
                stmt.execute()
                stmt.clearBindings()
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            db.endTransaction()
        }

        pruneIfNeeded(db, TABLE_BIGRAMS, MAX_BIGRAM_CAPACITY)
    }

    fun insertOrUpdateTrigramBatch(triples: List<Triple<String, String, String>>) {
        if (triples.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val sql = """
                INSERT INTO $TABLE_TRIGRAMS ($COL_WORD1, $COL_WORD2, $COL_WORD3, $COL_COUNT, $COL_LAST_USED)
                VALUES (?, ?, ?, 1, ?)
                ON CONFLICT($COL_WORD1, $COL_WORD2, $COL_WORD3) DO UPDATE SET
                    $COL_COUNT = $COL_COUNT + 1,
                    $COL_LAST_USED = ?
            """.trimIndent()
            val stmt = db.compileStatement(sql)

            for (triple in triples) {
                stmt.bindString(1, triple.first)
                stmt.bindString(2, triple.second)
                stmt.bindString(3, triple.third)
                stmt.bindLong(4, now)
                stmt.bindLong(5, now)
                stmt.execute()
                stmt.clearBindings()
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            db.endTransaction()
        }

        pruneIfNeeded(db, TABLE_TRIGRAMS, MAX_TRIGRAM_CAPACITY)
    }

    fun getBigramCount(): Int {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_BIGRAMS", null)
        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0)
            }
        }
        return 0
    }

    fun getPredictions(word1: String, limit: Int = 30): List<String> {
        val predictions = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_BIGRAMS,
            arrayOf(COL_WORD2),
            "$COL_WORD1 = ?",
            arrayOf(word1),
            null,
            null,
            "$COL_COUNT DESC, $COL_LAST_USED DESC",
            limit.toString()
        )
        cursor.use {
            val colIndex = it.getColumnIndex(COL_WORD2)
            while (it.moveToNext() && colIndex >= 0) {
                predictions.add(it.getString(colIndex))
            }
        }
        return predictions
    }

    fun getTrigramPredictions(word1: String, word2: String, limit: Int = 30): List<String> {
        val predictions = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_TRIGRAMS,
            arrayOf(COL_WORD3),
            "$COL_WORD1 = ? AND $COL_WORD2 = ?",
            arrayOf(word1, word2),
            null,
            null,
            "$COL_COUNT DESC, $COL_LAST_USED DESC",
            limit.toString()
        )
        cursor.use {
            val colIndex = it.getColumnIndex(COL_WORD3)
            while (it.moveToNext() && colIndex >= 0) {
                predictions.add(it.getString(colIndex))
            }
        }
        return predictions
    }

    fun loadAllTopBigrams(maxEntries: Int = 20000): MutableMap<String, MutableMap<String, Int>> {
        val map = mutableMapOf<String, MutableMap<String, Int>>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_BIGRAMS,
            arrayOf(COL_WORD1, COL_WORD2, COL_COUNT),
            null,
            null,
            null,
            null,
            "$COL_COUNT DESC",
            maxEntries.toString()
        )
        cursor.use { c ->
            val idx1 = c.getColumnIndex(COL_WORD1)
            val idx2 = c.getColumnIndex(COL_WORD2)
            val idxCount = c.getColumnIndex(COL_COUNT)
            if (idx1 >= 0 && idx2 >= 0 && idxCount >= 0) {
                while (c.moveToNext()) {
                    val w1 = c.getString(idx1)
                    val w2 = c.getString(idx2)
                    val cnt = c.getInt(idxCount)
                    val nextMap = map.getOrPut(w1) { mutableMapOf() }
                    nextMap[w2] = cnt
                }
            }
        }
        return map
    }

    fun loadAllTopTrigrams(maxEntries: Int = 20000): MutableMap<String, MutableMap<String, Int>> {
        val map = mutableMapOf<String, MutableMap<String, Int>>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_TRIGRAMS,
            arrayOf(COL_WORD1, COL_WORD2, COL_WORD3, COL_COUNT),
            null,
            null,
            null,
            null,
            "$COL_COUNT DESC",
            maxEntries.toString()
        )
        cursor.use { c ->
            val idx1 = c.getColumnIndex(COL_WORD1)
            val idx2 = c.getColumnIndex(COL_WORD2)
            val idx3 = c.getColumnIndex(COL_WORD3)
            val idxCount = c.getColumnIndex(COL_COUNT)
            if (idx1 >= 0 && idx2 >= 0 && idx3 >= 0 && idxCount >= 0) {
                while (c.moveToNext()) {
                    val w1 = c.getString(idx1)
                    val w2 = c.getString(idx2)
                    val w3 = c.getString(idx3)
                    val cnt = c.getInt(idxCount)
                    val key = "$w1\u0000$w2"
                    val nextMap = map.getOrPut(key) { mutableMapOf() }
                    nextMap[w3] = cnt
                }
            }
        }
        return map
    }

    private fun pruneIfNeeded(db: SQLiteDatabase, tableName: String, maxCapacity: Int) {
        val countCursor = db.rawQuery("SELECT COUNT(*) FROM $tableName", null)
        var count = 0
        countCursor.use {
            if (it.moveToFirst()) {
                count = it.getInt(0)
            }
        }

        if (count > maxCapacity) {
            val toRemove = count - maxCapacity + 2000
            val deleteSql = """
                DELETE FROM $tableName WHERE ROWID IN (
                    SELECT ROWID FROM $tableName ORDER BY $COL_COUNT ASC, $COL_LAST_USED ASC LIMIT $toRemove
                )
            """.trimIndent()
            db.execSQL(deleteSql)
        }
    }
}
