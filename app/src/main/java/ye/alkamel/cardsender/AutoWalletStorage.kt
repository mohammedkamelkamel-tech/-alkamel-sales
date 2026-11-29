package ye.alkamel.cardsender

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AutoWallet(
    val id: Long,
    val name: String,
    val senderAddress: String,
    val normalizedSender: String,
    val sampleMessage: String,
    val enabled: Boolean,
    val createdAt: Long
)

data class WalletSubscriber(
    val id: Long,
    val walletId: Long,
    val extractedName: String,
    val normalizedName: String,
    val phone: String,
    val sourceMessage: String,
    val createdAt: Long
)

enum class WalletOperationStatus(val dbValue: String, val labelAr: String) {
    PENDING("PENDING", "قيد الإرسال"),
    SUCCESS("SUCCESS", "ناجحة"),
    FAILED("FAILED", "فاشلة"),
    NO_CARD_FOUND("NO_CARD_FOUND", "لم يتم العثور على كرت");

    companion object {
        fun fromDb(raw: String?): WalletOperationStatus {
            return entries.firstOrNull { it.dbValue.equals(raw, ignoreCase = true) } ?: FAILED
        }
    }
}

data class WalletOperation(
    val id: Long,
    val operationUid: String,
    val transferUid: String,
    val walletId: Long,
    val walletName: String,
    val subscriberName: String,
    val subscriberPhone: String,
    val transferAmount: Double,
    val cardCategory: Int,
    val cardNumber: String,
    val remainingBalance: String,
    val senderAddress: String,
    val rawMessage: String,
    val sim: Int,
    val status: WalletOperationStatus,
    val failureReason: String,
    val timestamp: Long
) {
    fun formattedTime(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp))
    }
}

/** Shared lock coordinating Auto Wallet SQLite access and backup/restore checkpoints. */
object AutoWalletGate {
    val lock = Any()
}

/**
 * Local SQLite storage for «إدارة المحافظ والتحويلات التلقائية».
 * Stores wallets, subscribers, operations audit log, and persistent transfer deduplication
 * completely isolated from other app databases.
 */
class AutoWalletDb(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    StorageConstants.AUTO_WALLET_DB_NAME,
    null,
    DB_VERSION
) {
    companion object {
        private const val DB_VERSION = 1

        private const val TABLE_WALLETS = "wallets"
        private const val TABLE_SUBSCRIBERS = "wallet_subscribers"
        private const val TABLE_OPERATIONS = "wallet_operations"
        private const val TABLE_PROCESSED = "wallet_processed_transfers"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_WALLETS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                sender_address TEXT NOT NULL,
                normalized_sender TEXT NOT NULL UNIQUE,
                sample_message TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SUBSCRIBERS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                wallet_id INTEGER NOT NULL,
                extracted_name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                phone TEXT NOT NULL,
                source_message TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                UNIQUE(wallet_id, normalized_name),
                FOREIGN KEY(wallet_id) REFERENCES $TABLE_WALLETS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_OPERATIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                operation_uid TEXT NOT NULL UNIQUE,
                transfer_uid TEXT NOT NULL,
                wallet_id INTEGER NOT NULL,
                wallet_name TEXT NOT NULL,
                subscriber_name TEXT NOT NULL,
                subscriber_phone TEXT NOT NULL,
                transfer_amount REAL NOT NULL,
                card_category INTEGER NOT NULL,
                card_number TEXT NOT NULL DEFAULT '',
                remaining_balance TEXT NOT NULL DEFAULT '',
                sender_address TEXT NOT NULL DEFAULT '',
                raw_message TEXT NOT NULL DEFAULT '',
                sim INTEGER NOT NULL DEFAULT 1,
                status TEXT NOT NULL,
                failure_reason TEXT NOT NULL DEFAULT '',
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PROCESSED (
                transfer_uid TEXT PRIMARY KEY,
                wallet_id INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallet_subs_wallet ON $TABLE_SUBSCRIBERS(wallet_id, normalized_name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallet_ops_time ON $TABLE_OPERATIONS(timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallet_ops_wallet ON $TABLE_OPERATIONS(wallet_id, timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallet_ops_status ON $TABLE_OPERATIONS(status)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // ---- Wallets CRUD ----

    fun getAllWallets(): List<AutoWallet> = synchronized(AutoWalletGate.lock) {
        val list = mutableListOf<AutoWallet>()
        readableDatabase.rawQuery(
            "SELECT id, name, sender_address, normalized_sender, sample_message, enabled, created_at " +
                "FROM $TABLE_WALLETS ORDER BY id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    AutoWallet(
                        id = c.getLong(0),
                        name = c.getString(1),
                        senderAddress = c.getString(2),
                        normalizedSender = c.getString(3),
                        sampleMessage = c.getString(4),
                        enabled = c.getInt(5) != 0,
                        createdAt = c.getLong(6)
                    )
                )
            }
        }
        list
    }

    fun getWallet(walletId: Long): AutoWallet? = synchronized(AutoWalletGate.lock) {
        readableDatabase.rawQuery(
            "SELECT id, name, sender_address, normalized_sender, sample_message, enabled, created_at " +
                "FROM $TABLE_WALLETS WHERE id = ?",
            arrayOf(walletId.toString())
        ).use { c ->
            if (!c.moveToFirst()) null
            else AutoWallet(
                id = c.getLong(0),
                name = c.getString(1),
                senderAddress = c.getString(2),
                normalizedSender = c.getString(3),
                sampleMessage = c.getString(4),
                enabled = c.getInt(5) != 0,
                createdAt = c.getLong(6)
            )
        }
    }

    fun findWalletBySender(originating: String, displayOriginating: String = ""): AutoWallet? =
        synchronized(AutoWalletGate.lock) {
            val candidates = listOf(originating, displayOriginating)
                .map { WalletMessageParser.normalizeSenderAddress(it) }
                .filter { it.isNotBlank() }
                .distinct()
            if (candidates.isEmpty()) return@synchronized null
            val wallets = getAllWallets()
            wallets.firstOrNull { wallet ->
                candidates.any { candidate -> wallet.normalizedSender == candidate }
            }
        }

    fun insertWallet(name: String, senderAddress: String, sampleMessage: String, enabled: Boolean = true): Long =
        synchronized(AutoWalletGate.lock) {
            val normalizedSender = WalletMessageParser.normalizeSenderAddress(senderAddress)
            require(name.isNotBlank()) { "اسم المحفظة مطلوب" }
            require(normalizedSender.isNotBlank()) { "رقم أو معرّف المرسل مطلوب" }
            val values = ContentValues().apply {
                put("name", name.trim())
                put("sender_address", senderAddress.trim())
                put("normalized_sender", normalizedSender)
                put("sample_message", sampleMessage.trim())
                put("enabled", if (enabled) 1 else 0)
                put("created_at", System.currentTimeMillis())
            }
            writableDatabase.insertOrThrow(TABLE_WALLETS, null, values)
        }

    fun updateWallet(walletId: Long, name: String, senderAddress: String, sampleMessage: String, enabled: Boolean): Boolean =
        synchronized(AutoWalletGate.lock) {
            val normalizedSender = WalletMessageParser.normalizeSenderAddress(senderAddress)
            require(name.isNotBlank()) { "اسم المحفظة مطلوب" }
            require(normalizedSender.isNotBlank()) { "رقم أو معرّف المرسل مطلوب" }
            val values = ContentValues().apply {
                put("name", name.trim())
                put("sender_address", senderAddress.trim())
                put("normalized_sender", normalizedSender)
                put("sample_message", sampleMessage.trim())
                put("enabled", if (enabled) 1 else 0)
            }
            writableDatabase.update(TABLE_WALLETS, values, "id = ?", arrayOf(walletId.toString())) > 0
        }

    fun setWalletEnabled(walletId: Long, enabled: Boolean): Boolean = synchronized(AutoWalletGate.lock) {
        val values = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update(TABLE_WALLETS, values, "id = ?", arrayOf(walletId.toString())) > 0
    }

    fun deleteWallet(walletId: Long): Boolean = synchronized(AutoWalletGate.lock) {
        writableDatabase.delete(TABLE_WALLETS, "id = ?", arrayOf(walletId.toString())) > 0
    }

    fun hasSenderConflict(senderAddress: String, excludeWalletId: Long? = null): Boolean =
        synchronized(AutoWalletGate.lock) {
            val normalized = WalletMessageParser.normalizeSenderAddress(senderAddress)
            if (normalized.isBlank()) return@synchronized false
            val sql = if (excludeWalletId != null) {
                "SELECT 1 FROM $TABLE_WALLETS WHERE normalized_sender = ? AND id != ? LIMIT 1"
            } else {
                "SELECT 1 FROM $TABLE_WALLETS WHERE normalized_sender = ? LIMIT 1"
            }
            val args = if (excludeWalletId != null) {
                arrayOf(normalized, excludeWalletId.toString())
            } else {
                arrayOf(normalized)
            }
            readableDatabase.rawQuery(sql, args).use { it.moveToFirst() }
        }

    // ---- Subscribers CRUD ----

    fun getSubscribers(walletId: Long): List<WalletSubscriber> = synchronized(AutoWalletGate.lock) {
        val list = mutableListOf<WalletSubscriber>()
        readableDatabase.rawQuery(
            "SELECT id, wallet_id, extracted_name, normalized_name, phone, source_message, created_at " +
                "FROM $TABLE_SUBSCRIBERS WHERE wallet_id = ? ORDER BY id DESC",
            arrayOf(walletId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    WalletSubscriber(
                        id = c.getLong(0),
                        walletId = c.getLong(1),
                        extractedName = c.getString(2),
                        normalizedName = c.getString(3),
                        phone = c.getString(4),
                        sourceMessage = c.getString(5),
                        createdAt = c.getLong(6)
                    )
                )
            }
        }
        list
    }

    fun getTotalSubscribersCount(): Int = synchronized(AutoWalletGate.lock) {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_SUBSCRIBERS", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getSubscriberCountsByWallet(): Map<Long, Int> = synchronized(AutoWalletGate.lock) {
        val map = mutableMapOf<Long, Int>()
        readableDatabase.rawQuery(
            "SELECT wallet_id, COUNT(*) FROM $TABLE_SUBSCRIBERS GROUP BY wallet_id",
            null
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getLong(0)] = c.getInt(1)
            }
        }
        map
    }

    fun findSubscriberByName(walletId: Long, normalizedName: String): WalletSubscriber? =
        synchronized(AutoWalletGate.lock) {
            if (normalizedName.isBlank()) return@synchronized null
            readableDatabase.rawQuery(
                "SELECT id, wallet_id, extracted_name, normalized_name, phone, source_message, created_at " +
                    "FROM $TABLE_SUBSCRIBERS WHERE wallet_id = ? AND normalized_name = ? LIMIT 1",
                arrayOf(walletId.toString(), normalizedName)
            ).use { c ->
                if (!c.moveToFirst()) null
                else WalletSubscriber(
                    id = c.getLong(0),
                    walletId = c.getLong(1),
                    extractedName = c.getString(2),
                    normalizedName = c.getString(3),
                    phone = c.getString(4),
                    sourceMessage = c.getString(5),
                    createdAt = c.getLong(6)
                )
            }
        }

    fun hasSubscriberNameConflict(walletId: Long, normalizedName: String, excludeSubscriberId: Long? = null): Boolean =
        synchronized(AutoWalletGate.lock) {
            if (normalizedName.isBlank()) return@synchronized false
            val sql = if (excludeSubscriberId != null) {
                "SELECT 1 FROM $TABLE_SUBSCRIBERS WHERE wallet_id = ? AND normalized_name = ? AND id != ? LIMIT 1"
            } else {
                "SELECT 1 FROM $TABLE_SUBSCRIBERS WHERE wallet_id = ? AND normalized_name = ? LIMIT 1"
            }
            val args = if (excludeSubscriberId != null) {
                arrayOf(walletId.toString(), normalizedName, excludeSubscriberId.toString())
            } else {
                arrayOf(walletId.toString(), normalizedName)
            }
            readableDatabase.rawQuery(sql, args).use { it.moveToFirst() }
        }

    fun insertSubscriber(
        walletId: Long,
        extractedName: String,
        phone: String,
        sourceMessage: String
    ): Long = synchronized(AutoWalletGate.lock) {
        val cleanName = WalletMessageParser.cleanDisplayName(extractedName)
        val normName = WalletMessageParser.normalizeArabicName(cleanName)
        val cleanPhone = WalletMessageParser.normalizePhone(phone)
        require(normName.isNotBlank()) { "تعذر استخراج اسم المشترك" }
        require(cleanPhone.length >= 7) { "رقم جوال المشترك غير صالح" }
        val values = ContentValues().apply {
            put("wallet_id", walletId)
            put("extracted_name", cleanName)
            put("normalized_name", normName)
            put("phone", cleanPhone)
            put("source_message", sourceMessage.trim())
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow(TABLE_SUBSCRIBERS, null, values)
    }

    fun updateSubscriber(
        subscriberId: Long,
        extractedName: String,
        phone: String,
        sourceMessage: String
    ): Boolean = synchronized(AutoWalletGate.lock) {
        val cleanName = WalletMessageParser.cleanDisplayName(extractedName)
        val normName = WalletMessageParser.normalizeArabicName(cleanName)
        val cleanPhone = WalletMessageParser.normalizePhone(phone)
        require(normName.isNotBlank()) { "تعذر استخراج اسم المشترك" }
        require(cleanPhone.length >= 7) { "رقم جوال المشترك غير صالح" }
        val values = ContentValues().apply {
            put("extracted_name", cleanName)
            put("normalized_name", normName)
            put("phone", cleanPhone)
            put("source_message", sourceMessage.trim())
        }
        writableDatabase.update(TABLE_SUBSCRIBERS, values, "id = ?", arrayOf(subscriberId.toString())) > 0
    }

    fun deleteSubscriber(subscriberId: Long): Boolean = synchronized(AutoWalletGate.lock) {
        writableDatabase.delete(TABLE_SUBSCRIBERS, "id = ?", arrayOf(subscriberId.toString())) > 0
    }

    // ---- Deduplication ----

    /**
     * Atomically claims a transfer UID. Returns true ONLY the very first time this transfer
     * is seen (persisted across restarts); returns false if already processed.
     */
    fun tryClaimTransferUid(transferUid: String, walletId: Long): Boolean = synchronized(AutoWalletGate.lock) {
        val values = ContentValues().apply {
            put("transfer_uid", transferUid)
            put("wallet_id", walletId)
            put("created_at", System.currentTimeMillis())
        }
        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_PROCESSED,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        rowId != -1L
    }

    fun isTransferProcessed(transferUid: String): Boolean = synchronized(AutoWalletGate.lock) {
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE_PROCESSED WHERE transfer_uid = ? LIMIT 1",
            arrayOf(transferUid)
        ).use { it.moveToFirst() }
    }

    // ---- Operations Audit Log ----

    fun insertOperation(op: WalletOperation): Long = synchronized(AutoWalletGate.lock) {
        val values = ContentValues().apply {
            put("operation_uid", op.operationUid)
            put("transfer_uid", op.transferUid)
            put("wallet_id", op.walletId)
            put("wallet_name", op.walletName)
            put("subscriber_name", op.subscriberName)
            put("subscriber_phone", op.subscriberPhone)
            put("transfer_amount", op.transferAmount)
            put("card_category", op.cardCategory)
            put("card_number", op.cardNumber)
            put("remaining_balance", op.remainingBalance)
            put("sender_address", op.senderAddress)
            put("raw_message", op.rawMessage)
            put("sim", op.sim)
            put("status", op.status.dbValue)
            put("failure_reason", op.failureReason)
            put("timestamp", op.timestamp)
        }
        writableDatabase.insertOrThrow(TABLE_OPERATIONS, null, values)
    }

    fun updateOperationResult(
        operationUid: String,
        status: WalletOperationStatus,
        failureReason: String = ""
    ): Boolean = synchronized(AutoWalletGate.lock) {
        val values = ContentValues().apply {
            put("status", status.dbValue)
            put("failure_reason", failureReason)
        }
        writableDatabase.update(TABLE_OPERATIONS, values, "operation_uid = ?", arrayOf(operationUid)) > 0
    }

    fun getOperationByUid(operationUid: String): WalletOperation? = synchronized(AutoWalletGate.lock) {
        readableDatabase.rawQuery(
            "SELECT id, operation_uid, transfer_uid, wallet_id, wallet_name, subscriber_name, " +
                "subscriber_phone, transfer_amount, card_category, card_number, remaining_balance, " +
                "sender_address, raw_message, sim, status, failure_reason, timestamp " +
                "FROM $TABLE_OPERATIONS WHERE operation_uid = ? LIMIT 1",
            arrayOf(operationUid)
        ).use { c ->
            if (!c.moveToFirst()) null else readOperationCursor(c)
        }
    }

    fun getOperations(
        walletId: Long? = null,
        status: WalletOperationStatus? = null,
        limit: Int = 500
    ): List<WalletOperation> = synchronized(AutoWalletGate.lock) {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (walletId != null) {
            where.add("wallet_id = ?")
            args.add(walletId.toString())
        }
        if (status != null) {
            where.add("status = ?")
            args.add(status.dbValue)
        }
        val whereClause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val list = mutableListOf<WalletOperation>()
        readableDatabase.rawQuery(
            "SELECT id, operation_uid, transfer_uid, wallet_id, wallet_name, subscriber_name, " +
                "subscriber_phone, transfer_amount, card_category, card_number, remaining_balance, " +
                "sender_address, raw_message, sim, status, failure_reason, timestamp " +
                "FROM $TABLE_OPERATIONS $whereClause ORDER BY timestamp DESC, id DESC LIMIT $limit",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                list.add(readOperationCursor(c))
            }
        }
        list
    }

    /**
     * Returns cards currently reserved by PENDING in-flight SMS sends so two concurrent
     * transfers never pick the same card while awaiting Android's SMS sent callback.
     */
    fun getInFlightReservedCards(sim: Int, category: Int): Set<String> = synchronized(AutoWalletGate.lock) {
        val set = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT card_number FROM $TABLE_OPERATIONS " +
                "WHERE status = ? AND sim = ? AND card_category = ? AND card_number != ''",
            arrayOf(WalletOperationStatus.PENDING.dbValue, sim.toString(), category.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val card = c.getString(0)?.trim().orEmpty()
                if (card.isNotEmpty()) set.add(card)
            }
        }
        set
    }

    fun checkpointForBackup() = synchronized(AutoWalletGate.lock) {
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use {
            while (it.moveToNext()) { /* drain */ }
        }
    }

    private fun readOperationCursor(c: android.database.Cursor): WalletOperation = WalletOperation(
        id = c.getLong(0),
        operationUid = c.getString(1),
        transferUid = c.getString(2),
        walletId = c.getLong(3),
        walletName = c.getString(4),
        subscriberName = c.getString(5),
        subscriberPhone = c.getString(6),
        transferAmount = c.getDouble(7),
        cardCategory = c.getInt(8),
        cardNumber = c.getString(9),
        remainingBalance = c.getString(10),
        senderAddress = c.getString(11),
        rawMessage = c.getString(12),
        sim = c.getInt(13),
        status = WalletOperationStatus.fromDb(c.getString(14)),
        failureReason = c.getString(15),
        timestamp = c.getLong(16)
    )
}
