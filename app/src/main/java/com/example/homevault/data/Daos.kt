package com.example.homevault.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Query("SELECT * FROM items ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Item>>

    @Query("SELECT * FROM items WHERE id = :id")
    fun observe(id: Long): Flow<Item?>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun get(id: Long): Item?

    @Query("SELECT * FROM items")
    suspend fun allOnce(): List<Item>

    @Query("UPDATE items SET photoPath = :path WHERE id = :id")
    suspend fun setPhotoPath(id: Long, path: String)

    @Insert
    suspend fun insert(item: Item): Long

    @Upsert
    suspend fun upsert(item: Item)

    @Delete
    suspend fun delete(item: Item)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<ItemDocument>>

    @Query("SELECT * FROM documents WHERE itemId = :itemId ORDER BY addedAt DESC")
    fun forItem(itemId: Long): Flow<List<ItemDocument>>

    @Query("SELECT * FROM documents WHERE itemId = :itemId")
    suspend fun forItemOnce(itemId: Long): List<ItemDocument>

    @Query("SELECT * FROM documents")
    suspend fun allOnce(): List<ItemDocument>

    @Query("UPDATE documents SET filePath = :path WHERE id = :id")
    suspend fun setFilePath(id: Long, path: String)

    @Insert
    suspend fun insert(doc: ItemDocument): Long

    @Delete
    suspend fun delete(doc: ItemDocument)
}

@Dao
interface AmcDao {
    @Query("SELECT * FROM amcs ORDER BY endDate DESC")
    fun observeAll(): Flow<List<Amc>>

    @Query("SELECT * FROM amcs WHERE itemId = :itemId ORDER BY endDate DESC")
    fun forItem(itemId: Long): Flow<List<Amc>>

    @Upsert
    suspend fun upsert(amc: Amc)

    @Delete
    suspend fun delete(amc: Amc)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): Note?

    @Insert
    suspend fun insert(note: Note): Long

    @Upsert
    suspend fun upsert(note: Note)

    @Delete
    suspend fun delete(note: Note)
}

@Dao
interface ServiceDao {
    @Query("SELECT * FROM services ORDER BY date DESC")
    fun observeAll(): Flow<List<ServiceRecord>>

    @Query("SELECT * FROM services WHERE itemId = :itemId ORDER BY date DESC")
    fun forItem(itemId: Long): Flow<List<ServiceRecord>>

    @Upsert
    suspend fun upsert(record: ServiceRecord)

    @Delete
    suspend fun delete(record: ServiceRecord)
}
