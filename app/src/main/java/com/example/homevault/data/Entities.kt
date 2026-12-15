package com.example.homevault.data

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
)

enum class DocType(val label: String) {
    INVOICE("Invoice / bill"),
    WARRANTY("Warranty card"),
    AMC("AMC contract"),
    MANUAL("Manual"),
    PHOTO("Photo"),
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
)
