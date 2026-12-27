package com.kairo.agent.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

data class MemoryEntity(
    val id: String = UUID.randomUUID().toString(),
    val fact: String,
    val embedding: ByteArray,
    val createdAtMs: Long = System.currentTimeMillis()
)

class MemoryDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        val createTableQuery = """
            CREATE TABLE $TABLE_MEMORIES (
                $COLUMN_ID TEXT PRIMARY KEY,
                $COLUMN_FACT TEXT NOT NULL,
                $COLUMN_EMBEDDING BLOB NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTableQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_MEMORIES")
        onCreate(db)
    }

    fun insertMemory(memory: MemoryEntity) {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_ID, memory.id)
            put(COLUMN_FACT, memory.fact)
            put(COLUMN_EMBEDDING, memory.embedding)
            put(COLUMN_CREATED_AT, memory.createdAtMs)
        }
        db.insertWithOnConflict(TABLE_MEMORIES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllMemories(): List<MemoryEntity> {
        val memories = mutableListOf<MemoryEntity>()
        val db = this.readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_MEMORIES ORDER BY $COLUMN_CREATED_AT DESC", null).use { cursor ->
            if (cursor.moveToFirst()) {
                do {
                    val id = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ID))
                    val fact = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FACT))
                    val embedding = cursor.getBlob(cursor.getColumnIndexOrThrow(COLUMN_EMBEDDING))
                    val createdAtMs = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT))
                    memories.add(MemoryEntity(id, fact, embedding, createdAtMs))
                } while (cursor.moveToNext())
            }
        }
        return memories
    }

    fun deleteMemory(id: String) {
        val db = this.writableDatabase
        db.delete(TABLE_MEMORIES, "$COLUMN_ID = ?", arrayOf(id))
    }

    fun clearMemories() {
        val db = this.writableDatabase
        db.delete(TABLE_MEMORIES, null, null)
    }

    companion object {
        private const val DATABASE_VERSION = 1
        private const val DATABASE_NAME = "kairo_vector_memory.db"
        const val TABLE_MEMORIES = "memories"
        const val COLUMN_ID = "id"
        const val COLUMN_FACT = "fact"
        const val COLUMN_EMBEDDING = "embedding"
        const val COLUMN_CREATED_AT = "createdAtMs"

        @Volatile
        private var INSTANCE: MemoryDatabase? = null

        fun getInstance(context: Context): MemoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MemoryDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
