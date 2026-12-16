package com.example.homevault.data

/**
 * What the record is. The group decides which fields, sections and wording apply.
 * Stored in the database by enum name: never rename or delete an entry. To merge one into
 * another, give it [mergedInto]: it then disappears from every picker, and the database
 * migration moves existing records over (see AppDatabase.MIGRATION_6_7).
 * Declaration order is display order.
 */
enum class Category(val label: String, val group: Group, val examples: String, val mergedInto: String? = null) {
    // Home & gadgets: kept to three plain choices.
    APPLIANCE("Electrical appliances", Group.HOME, "AC, fridge, TV, washing machine, phone, laptop, inverter, geyser"),
    FURNITURE("Furniture", Group.HOME, "Sofa, bed, mattress, wardrobe"),
    OTHER("Other", Group.HOME, "Bicycle, gym equipment, tools, anything else"),

    // Vehicles: one choice; the fields are the same for a car, bike or scooter.
    VEHICLE("Vehicle", Group.VEHICLE, "Car, bike, scooter"),

    // Retired in v7: merged into the entries above.
    KITCHEN("Electrical appliances", Group.HOME, "", mergedInto = "APPLIANCE"),
    ELECTRONICS("Electrical appliances", Group.HOME, "", mergedInto = "APPLIANCE"),
    MOBILE("Electrical appliances", Group.HOME, "", mergedInto = "APPLIANCE"),
    HOME_SYSTEMS("Electrical appliances", Group.HOME, "", mergedInto = "APPLIANCE"),
    SECURITY("Electrical appliances", Group.HOME, "", mergedInto = "APPLIANCE"),
    FITNESS("Other", Group.HOME, "", mergedInto = "OTHER"),
    TOOLS("Other", Group.HOME, "", mergedInto = "OTHER"),
    TWO_WHEELER("Vehicle", Group.VEHICLE, "", mergedInto = "VEHICLE"),
    BICYCLE("Other", Group.HOME, "", mergedInto = "OTHER"),

    // Insurance
    VEHICLE_INSURANCE("Vehicle insurance", Group.INSURANCE, "Car or bike insurance"),
    HEALTH_INSURANCE("Health insurance", Group.INSURANCE, "Family floater, parents' cover"),
    LIFE_INSURANCE("Life insurance", Group.INSURANCE, "Term plan, endowment"),
    HOME_INSURANCE("Home insurance", Group.INSURANCE, "Building or contents cover"),
    TRAVEL_INSURANCE("Travel insurance", Group.INSURANCE, "Trip or annual travel cover"),
    DEVICE_PROTECTION("Extended warranty", Group.INSURANCE, "Extended warranty, screen protection"),

    // Documents
    ID_DOCUMENT("IDs & licences", Group.DOCUMENT, "Passport, driving licence"),
    VEHICLE_PAPERS("Vehicle papers", Group.DOCUMENT, "PUC, RC, fitness certificate, FASTag"),
    CERTIFICATE("Certificates & permits", Group.DOCUMENT, "Fire NOC, lift licence, gas connection"),

    // Recurring
    SUBSCRIPTION("Bills & subscriptions", Group.SUBSCRIPTION, "Broadband, OTT, rent, maintenance, gas, electricity"),
    UTILITY("Bills & subscriptions", Group.SUBSCRIPTION, "", mergedInto = "SUBSCRIPTION"),
}

enum class Group(val label: String, val fields: Fields) {
    HOME(
        "Home & gadgets",
        Fields(
            brand = "Brand", model = "Model number", serial = "Serial number", location = "Room / location",
            purchaseSection = "Purchase", purchaseDate = "Purchase date", price = "Price paid", seller = "Bought from",
            expirySection = "Warranty", expiry = "Warranty valid until", expiryNoun = "Warranty",
            expiryFrom = "from purchase", dueKind = DueKind.WARRANTY, hasAmc = true, hasService = true,
        ),
    ),
    VEHICLE(
        "Vehicles",
        Fields(
            brand = "Make", model = "Model / variant", serial = "Chassis number (VIN)", location = "Registration number",
            purchaseSection = "Purchase", purchaseDate = "Purchase / delivery date", price = "On-road price", seller = "Dealer",
            expirySection = "Warranty", expiry = "Warranty valid until", expiryNoun = "Warranty",
            expiryFrom = "from delivery", dueKind = DueKind.WARRANTY, hasAmc = true, hasService = true, hasOdometer = true,
        ),
    ),
    INSURANCE(
        "Insurance",
        Fields(
            brand = "Insurer", model = "Plan name", serial = "Policy number", location = "Covers",
            purchaseSection = "Policy", purchaseDate = "Policy start date", price = "Premium paid", seller = "Agent / broker",
            expirySection = "Renewal", expiry = "Policy valid until", expiryNoun = "Policy",
            expiryFrom = "from start", dueKind = DueKind.RENEWAL, coverAmount = "Sum insured / IDV",
        ),
    ),
    DOCUMENT(
        "Documents",
        // Just what identifies a paper: what it is, whose it is, its number. No purchase or warranty.
        Fields(
            brand = "Issued by", model = null, serial = "Document number", location = "Belongs to",
            purchaseSection = null, purchaseDate = "Issue date", price = "Fee paid", seller = null,
            expirySection = "Expiry", expiry = "Valid until (if it expires)", expiryNoun = "Document",
            expiryFrom = "from issue", dueKind = DueKind.EXPIRY,
            name = "Document name", locationHint = "Person or thing, e.g. Papa, Riya, Honda City",
            optionalExpiry = true,
        ),
    ),
    SUBSCRIPTION(
        "Subscriptions & bills",
        Fields(
            brand = "Provider", model = "Plan", serial = "Account / customer ID", location = null,
            purchaseSection = "Billing", purchaseDate = "Started on", price = "Amount per cycle", seller = null,
            expirySection = "Renewal", expiry = "Renews / expires on", expiryNoun = "Plan",
            expiryFrom = "from start", dueKind = DueKind.RENEWAL,
        ),
    ),
}

/** Field labels for a group. A null label hides that field. */
data class Fields(
    val brand: String,
    val model: String?,
    val serial: String,
    val location: String?,
    /** Null hides the whole purchase section (date, price, seller). */
    val purchaseSection: String?,
    val purchaseDate: String,
    val price: String,
    val seller: String?,
    val expirySection: String,
    val expiry: String,
    /** "Warranty expired", "Policy ends in 3 days"… */
    val expiryNoun: String,
    /** Quick-pick chips read "1 yr from purchase", "1 yr from start"… */
    val expiryFrom: String,
    val dueKind: DueKind,
    val hasAmc: Boolean = false,
    val hasService: Boolean = false,
    val hasOdometer: Boolean = false,
    val coverAmount: String? = null,
    /** Label for the item's name field. */
    val name: String = "Name",
    val locationHint: String? = null,
    /** Many papers never expire (Aadhaar, PAN): no "No validity date" warning for them. */
    val optionalExpiry: Boolean = false,
)

val Category.fields: Fields get() = group.fields

/** The categories offered when adding or editing: retired ones are left out. */
val pickableCategories: List<Category> = Category.entries.filter { it.mergedInto == null }

/**
 * "Add item", grouped by what a thing is about rather than by kind of paper. A person's IDs and their
 * health, life and travel cover are added from Family documents instead (they still show in My things).
 */
data class AddItemSection(val title: String, val categories: List<Category>, val hint: String? = null)

val addItemSections: List<AddItemSection> = listOf(
    AddItemSection(
        "Home",
        listOf(
            Category.APPLIANCE, Category.FURNITURE, Category.HOME_INSURANCE,
            Category.DEVICE_PROTECTION, Category.CERTIFICATE, Category.OTHER,
        ),
    ),
    // Insurance, PUC and RC are added from the vehicle's own page, already linked to it.
    AddItemSection("Vehicles", listOf(Category.VEHICLE), hint = "Add its insurance, PUC and RC from the vehicle's page after saving it."),
    AddItemSection("Bills", listOf(Category.SUBSCRIPTION)),
)

val addItemCategories: List<Category> = addItemSections.flatMap { it.categories }

/** In "Add item", certificates are the home's: fire NOC, lift licence, gas connection. */
val Category.addItemLabel: String
    get() = if (this == Category.CERTIFICATE) "Home papers & permits" else label
