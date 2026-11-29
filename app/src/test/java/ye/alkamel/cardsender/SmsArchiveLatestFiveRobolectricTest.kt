package ye.alkamel.cardsender

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

/**
 * Exhaustive Robolectric tests for the 5-message outgoing Card/Loan SMS Archive specification:
 * 1. Exact pattern parsing for both card & loan templates + rejection of non-matching messages.
 * 2. Outgoing-only filtering (never saves incoming SMS).
 * 3. Strict 5-message rolling cap (6th deletes 1st -> keeps 2,3,4,5,6 newest-first).
 * 4. Deduplication by card number (no duplicate entries).
 * 5. Read-only phone SMS sync (never deletes or modifies phone SMS provider).
 * 6. Compact backups & legacy DB upgrade pruning to max 5 matching records.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmsArchiveLatestFiveRobolectricTest {

    private lateinit var app: Application
    private lateinit var context: Context

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        context.deleteDatabase(StorageConstants.SMS_ARCHIVE_DB_NAME)
        context.getSharedPreferences(StorageConstants.PREF_SMS_ARCHIVE_SYNC, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `parser matches both exact card and loan formats and rejects unrelated SMS`() {
        val card1 = CardSmsArchiveParser.parse(
            "شبكة الكامل - كرت 100 ريال\nرقم الكرت👈4185439672"
        )
        assertNotNull(card1)
        assertEquals(CardSmsArchiveParser.KIND_CARD, card1!!.kind)
        assertEquals(100, card1.amount)
        assertEquals("4185439672", card1.cardNumber)

        val loan1 = CardSmsArchiveParser.parse(
            "شبكة الكامل - سلفة 100 ريال - رقم الكرت👇\n4195588949"
        )
        assertNotNull(loan1)
        assertEquals(CardSmsArchiveParser.KIND_LOAN, loan1!!.kind)
        assertEquals(100, loan1.amount)
        assertEquals("4195588949", loan1.cardNumber)

        // Varying amounts, card numbers, inline dash, and Arabic-Indic digits
        val card2 = CardSmsArchiveParser.parse(
            "شبكة الكامل - كرت ٥٠٠ ريال - رقم الكرت👇\n٩٩٨٨٧٧٦٦٥٥"
        )
        assertNotNull(card2)
        assertEquals(CardSmsArchiveParser.KIND_CARD, card2!!.kind)
        assertEquals(500, card2.amount)
        assertEquals("9988776655", card2.cardNumber)

        // Unrelated messages MUST be rejected
        assertNull(CardSmsArchiveParser.parse("تم استلام حوالة بمبلغ 100 ريال من 771234567"))
        assertNull(CardSmsArchiveParser.parse("رمز التحقق الخاص بك هو 418543"))
        assertNull(CardSmsArchiveParser.parse("شبكة أخرى - كرت 100 ريال\nرقم الكرت👈4185439672"))
        assertNull(CardSmsArchiveParser.parse("شبكة الكامل - كرت 0 ريال\nرقم الكرت👈4185439672"))
        assertNull(CardSmsArchiveParser.parse("شبكة الكامل - كرت 100 ريال\nبدون رقم"))
        assertNull(CardSmsArchiveParser.parse(""))
    }

    @Test
    fun `archive keeps strictly latest 5 matching outgoing messages and auto-deletes oldest on 6th`() {
        SmsArchiveDb(context).use { db ->
            // Insert 1..5
            for (i in 1..5) {
                val body = if (i % 2 == 0) {
                    "شبكة الكامل - سلفة ${i * 100} ريال - رقم الكرت👇\n410000000$i"
                } else {
                    "شبكة الكامل - كرت ${i * 100} ريال\nرقم الكرت👈410000000$i"
                }
                db.upsertBatch(
                    listOf(
                        ArchivedSms(
                            id = i.toLong(),
                            threadId = i.toLong(),
                            address = "77000000$i",
                            body = body,
                            date = 1_700_000_000_000L + i * 60_000L,
                            type = Telephony.Sms.MESSAGE_TYPE_SENT
                        )
                    )
                )
            }
            assertEquals(5, db.count())
            assertEquals(listOf(5L, 4L, 3L, 2L, 1L), db.latestMessages().map { it.id })

            // Non-matching outgoing & incoming matching messages MUST be ignored
            db.upsertBatch(
                listOf(
                    ArchivedSms(99L, 99L, "779999999", "رسالة عادية غير مطابقة", 1_700_009_000_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
                    ArchivedSms(100L, 100L, "778888888", "شبكة الكامل - كرت 100 ريال\nرقم الكرت👈9999999999", 1_700_009_500_000L, Telephony.Sms.MESSAGE_TYPE_INBOX)
                )
            )
            assertEquals(5, db.count())
            assertEquals(listOf(5L, 4L, 3L, 2L, 1L), db.latestMessages().map { it.id })

            // Insert 6th matching outgoing message -> 1st MUST be deleted, leaving 6,5,4,3,2 (newest -> oldest)
            db.upsertBatch(
                listOf(
                    ArchivedSms(
                        id = 6L,
                        threadId = 6L,
                        address = "770000006",
                        body = "شبكة الكامل - كرت 250 ريال\nرقم الكرت👈4100000006",
                        date = 1_700_000_000_000L + 6 * 60_000L,
                        type = Telephony.Sms.MESSAGE_TYPE_SENT
                    )
                )
            )
            val afterSixth = db.latestMessages()
            assertEquals(5, db.count())
            assertEquals(listOf(6L, 5L, 4L, 3L, 2L), afterSixth.map { it.id })
            assertEquals("4100000006", afterSixth.first().cardNumber)
            assertEquals(250, afterSixth.first().amount)
            assertEquals("770000006", afterSixth.first().address)
            assertFalse(afterSixth.first().isLoan)
            assertTrue(afterSixth[2].isLoan) // id 4 was loan

            // Duplicate card number MUST NOT duplicate rows or evict another message
            db.upsertBatch(
                listOf(
                    ArchivedSms(
                        id = 60L,
                        threadId = 6L,
                        address = "770000006",
                        body = "شبكة الكامل - كرت 250 ريال\nرقم الكرت👈4100000006",
                        date = 1_700_000_000_000L + 6 * 60_000L + 1000L,
                        type = Telephony.Sms.MESSAGE_TYPE_SENT
                    )
                )
            )
            assertEquals(5, db.count())
            assertEquals(listOf("4100000006", "4100000005", "4100000004", "4100000003", "4100000002"), db.latestMessages().map { it.cardNumber })
        }
    }

    @Test
    fun `sync reads outgoing SMS read-only never deletes from phone SMS provider and caps at 5`() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)

        val fakeRows = mutableListOf<FakeSmsRow>(
            // Incoming SMS (must be ignored)
            FakeSmsRow(1, 1, "Jawali", "تم استلام 100 ريال", 1_700_000_001_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
            // Outgoing non-matching SMS (must be ignored)
            FakeSmsRow(2, 2, "771000000", "أهلاً بك", 1_700_000_002_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            // 6 matching outgoing card/loan SMS
            FakeSmsRow(3, 3, "771111111", "شبكة الكامل - كرت 100 ريال\nرقم الكرت👈1111111111", 1_700_000_010_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            FakeSmsRow(4, 4, "772222222", "شبكة الكامل - سلفة 100 ريال - رقم الكرت👇\n2222222222", 1_700_000_020_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            FakeSmsRow(5, 5, "773333333", "شبكة الكامل - كرت 200 ريال\nرقم الكرت👈3333333333", 1_700_000_030_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            FakeSmsRow(6, 6, "774444444", "شبكة الكامل - كرت 250 ريال\nرقم الكرت👈4444444444", 1_700_000_040_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            FakeSmsRow(7, 7, "775555555", "شبكة الكامل - سلفة 100 ريال - رقم الكرت👇\n5555555555", 1_700_000_050_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            FakeSmsRow(8, 8, "776666666", "شبكة الكامل - كرت 500 ريال\nرقم الكرت👈6666666666", 1_700_000_060_000L, Telephony.Sms.MESSAGE_TYPE_SENT)
        )

        val provider = FakeSmsContentProvider(fakeRows)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("sms", provider)

        val imported1 = SmsArchiveSync.run(context)
        assertEquals(5, imported1)
        assertEquals(0, provider.deleteCalls)
        assertEquals(0, provider.updateCalls)
        assertEquals(8, fakeRows.size) // Phone SMS untouched!

        SmsArchiveDb(context).use { db ->
            val saved = db.latestMessages()
            assertEquals(5, saved.size)
            assertEquals(
                listOf("6666666666", "5555555555", "4444444444", "3333333333", "2222222222"),
                saved.map { it.cardNumber }
            )
            assertEquals(500, saved[0].amount)
            assertEquals("كرت", saved[0].typeLabelAr)
            assertEquals("سلفة", saved[1].typeLabelAr)
        }

        // Now a 7th matching outgoing SMS arrives on the phone -> archive auto-deletes oldest ("2222222222")
        fakeRows.add(
            FakeSmsRow(
                9, 9, "777777777",
                "شبكة الكامل - كرت 100 ريال\nرقم الكرت👈7777777777",
                1_700_000_070_000L,
                Telephony.Sms.MESSAGE_TYPE_SENT
            )
        )
        val imported2 = SmsArchiveSync.run(context)
        assertEquals(1, imported2)
        assertEquals(0, provider.deleteCalls)
        assertEquals(0, provider.updateCalls)
        assertEquals(9, fakeRows.size) // Phone SMS STILL completely untouched!

        SmsArchiveDb(context).use { db ->
            val saved = db.latestMessages()
            assertEquals(5, saved.size)
            assertEquals(
                listOf("7777777777", "6666666666", "5555555555", "4444444444", "3333333333"),
                saved.map { it.cardNumber }
            )
        }
    }

    @Test
    fun `legacy v1 database upgrade and backup strictly prune to latest 5 matching outgoing SMS`() {
        val dbFile = context.getDatabasePath(StorageConstants.SMS_ARCHIVE_DB_NAME)
        dbFile.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            raw.execSQL(
                "CREATE TABLE sms_archive(id INTEGER PRIMARY KEY, thread_id INTEGER NOT NULL, address TEXT NOT NULL, body TEXT NOT NULL, date INTEGER NOT NULL, type INTEGER NOT NULL)"
            )
            // Insert 50 noise rows + 10 matching outgoing card rows
            for (i in 1..50) {
                raw.execSQL(
                    "INSERT INTO sms_archive VALUES ($i, $i, 'Jawali', 'رسالة حوالة قديمة رقم $i', ${1_700_000_000_000L + i}, 1)"
                )
            }
            for (i in 1..10) {
                val id = 100 + i
                val body = "شبكة الكامل - كرت ${i * 50} ريال\nرقم الكرت👈50000000${i.toString().padStart(2, '0')}"
                raw.execSQL(
                    "INSERT INTO sms_archive VALUES ($id, $id, '7710000$i', '$body', ${1_700_001_000_000L + i * 1000L}, 2)"
                )
            }
            raw.version = 1
        } finally {
            raw.close()
        }

        // Opening SmsArchiveDb triggers v1 -> v2 upgrade and prunes everything down to latest 5
        SmsArchiveDb(context).use { db ->
            assertEquals(5, db.count())
            assertEquals(
                listOf("5000000010", "5000000009", "5000000008", "5000000007", "5000000006"),
                db.latestMessages().map { it.cardNumber }
            )
        }

        // Creating standalone archive backup ZIP verifies strictly <= 5 rows inside ZIP
        val zipFile = SmsArchiveBackup.create(context)
        assertTrue(zipFile.exists() && zipFile.length() > 0L)
        val extracted = File(context.cacheDir, "verified_compact.db").apply { delete() }
        ZipFile(zipFile).use { z ->
            val entry = z.getEntry(StorageConstants.SMS_ARCHIVE_DB_NAME)
            assertNotNull(entry)
            z.getInputStream(entry).use { input -> extracted.outputStream().use { input.copyTo(it) } }
        }
        val check = SQLiteDatabase.openDatabase(extracted.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            check.rawQuery("SELECT COUNT(*) FROM sms_archive", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(5, c.getInt(0))
            }
        } finally {
            check.close()
            extracted.delete()
        }
    }

    private data class FakeSmsRow(
        val id: Long,
        val threadId: Long,
        val address: String,
        val body: String,
        val date: Long,
        val type: Int
    )

    private class FakeSmsContentProvider(
        private val rows: List<FakeSmsRow>
    ) : ContentProvider() {
        var deleteCalls = 0
        var updateCalls = 0

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val cols = projection ?: arrayOf("_id", "thread_id", "address", "body", "date", "type")
            val cursor = MatrixCursor(cols)
            val filtered = rows.filter { row ->
                val typeOk = if (selection?.contains("type = ?") == true && !selectionArgs.isNullOrEmpty()) {
                    row.type == selectionArgs[0].toInt()
                } else true
                val idOk = if (selection?.contains("_id > ?") == true && selectionArgs != null && selectionArgs.size >= 2) {
                    row.id > selectionArgs[1].toLong()
                } else true
                typeOk && idOk
            }
            val sorted = when {
                sortOrder?.contains("date DESC") == true ->
                    filtered.sortedWith(compareByDescending<FakeSmsRow> { it.date }.thenByDescending { it.id })
                sortOrder?.contains("_id DESC") == true ->
                    filtered.sortedByDescending { it.id }
                else -> filtered.sortedBy { it.id }
            }
            sorted.forEach { row ->
                val values = cols.map { col ->
                    when (col) {
                        "_id" -> row.id
                        "thread_id" -> row.threadId
                        "address" -> row.address
                        "body" -> row.body
                        "date" -> row.date
                        "type" -> row.type
                        else -> null
                    }
                }.toTypedArray()
                cursor.addRow(values)
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deleteCalls++
            return 0
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            updateCalls++
            return 0
        }
    }
}
