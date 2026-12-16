package com.example.homevault.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Something the household owns. Dates are local-midnight epoch millis. */
@Entity(tableName = "items")
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: Category = Category.APPLIANCE,
    val brand: String = "",
    val model: String = "",
    val serialNumber: String = "",
    val location: String = "",
    val purchaseDate: Long? = null,
    val price: Double? = null,
    /** Sum insured / IDV, for insurance. */
    val coverAmount: Double? = null,
    val seller: String = "",
    val warrantyUntil: Long? = null,
    val notes: String = "",
    val photoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Days before [warrantyUntil] to start reminding; null = the default for its kind, [REMIND_OFF] = never. */
    val remindDays: Int? = null,
    /** Vehicles: the latest odometer reading entered outside a service, and the day it was read. */
    val odometerKm: Int? = null,
    val odometerAt: Long? = null,
)

/** A remindDays value meaning "don't remind me about this one". */
const val REMIND_OFF = -1

enum class DocType(val label: String) {
    INVOICE("Invoice / bill"),
    WARRANTY("Warranty card"),
    AMC("AMC contract"),
    MANUAL("Manual"),
    PHOTO("Photo / scan"),
    OTHER("Other"),
}

/** A file kept in the app's private storage (filesDir/vault) and attached to an item. */
@Entity(
    tableName = "documents",
    foreignKeys = [ForeignKey(Item::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("itemId")],
)
data class ItemDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val type: DocType,
    val title: String,
    val filePath: String,
    val mimeType: String,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Annual maintenance contract. */
@Entity(
    tableName = "amcs",
    foreignKeys = [ForeignKey(Item::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("itemId")],
)
data class Amc(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val provider: String,
    val contractNumber: String = "",
    val phone: String = "",
    val startDate: Long,
    val endDate: Long,
    val cost: Double? = null,
    val visitsIncluded: Int? = null,
    val notes: String = "",
    /** Override for the AMC-end reminder; see [Item.remindDays]. */
    val remindDays: Int? = null,
)

/** A service visit or repair. [nextDueDate] drives "service due" reminders. */
@Entity(
    tableName = "services",
    foreignKeys = [ForeignKey(Item::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("itemId")],
)
data class ServiceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val date: Long,
    val description: String,
    val provider: String = "",
    val cost: Double? = null,
    val nextDueDate: Long? = null,
    val coveredByAmc: Boolean = false,
    /** Vehicles: odometer reading at this service, and the reading the next one is due at. */
    val odometerKm: Int? = null,
    val nextDueKm: Int? = null,
    /** Override for the next-service reminder; see [Item.remindDays]. */
    val remindDays: Int? = null,
)

/** A free-form note, not tied to any item. */
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Private: title blurred in lists, content needs the phone's screen lock to open. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)
