package ye.alkamel.cardsender

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelConfirmDialog
import ye.alkamel.cardsender.ui.components.AlKamelEmptyState
import ye.alkamel.cardsender.ui.components.AlKamelListItem
import ye.alkamel.cardsender.ui.components.AlKamelLoadingIndicator
import ye.alkamel.cardsender.ui.components.AlKamelOutlinedButton
import ye.alkamel.cardsender.ui.components.AlKamelSearchBar
import ye.alkamel.cardsender.ui.components.AlKamelSecondaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTopBar
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelRadius
import ye.alkamel.cardsender.ui.theme.AlKamelSalesTheme
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

class SmsArchiveActivity : ComponentActivity() {
    private lateinit var db: SmsArchiveDb

    override fun attachBaseContext(newBase: Context) {
        val locale = Locale("ar")
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        db = SmsArchiveDb(this)
        setContent {
            AlKamelSalesTheme {
                SmsArchiveComposeApp()
            }
        }
    }

    override fun onDestroy() {
        runCatching { db.close() }
        super.onDestroy()
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun SmsArchiveComposeApp() {
        val scope = rememberCoroutineScope()
        val ext = AlKamelTheme.colors

        var refreshKey by remember { mutableIntStateOf(0) }
        var activeThreadId by rememberSaveable { mutableStateOf<Long?>(null) }
        var activeAddress by rememberSaveable { mutableStateOf("") }
        var globalQuery by rememberSaveable { mutableStateOf("") }
        var threadQuery by rememberSaveable { mutableStateOf("") }
        var busyMessage by remember { mutableStateOf<String?>(null) }
        var showRestoreConfirm by remember { mutableStateOf(false) }

        val permLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) {
            refreshKey++
        }

        val restoreLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busyMessage = "جارٍ التحقق من قاعدة البيانات واستعادة أرشيف SMS…"
            scope.launch {
                val failure = withContext(Dispatchers.IO) {
                    try {
                        db.close()
                        restoreArchiveFile(uri)
                        db = SmsArchiveDb(this@SmsArchiveActivity)
                        null
                    } catch (e: Exception) {
                        db = SmsArchiveDb(this@SmsArchiveActivity)
                        e
                    }
                }
                busyMessage = null
                refreshKey++
                if (failure == null) {
                    activeThreadId = null
                    Toast.makeText(this@SmsArchiveActivity, "تمت استعادة أرشيف SMS فقط بنجاح", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@SmsArchiveActivity, failure.message ?: "فشلت الاستعادة", Toast.LENGTH_LONG).show()
                }
            }
        }

        LaunchedEffect(Unit) {
            val missing = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(this@SmsArchiveActivity, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.READ_SMS)
            }
            if (ContextCompat.checkSelfPermission(this@SmsArchiveActivity, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.READ_CONTACTS)
            }
            if (missing.isNotEmpty()) {
                permLauncher.launch(missing.toTypedArray())
            }
        }

        BackHandler(enabled = activeThreadId != null) {
            activeThreadId = null
            threadQuery = ""
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (activeThreadId == null) {
                val statusPrefs = remember(refreshKey) {
                    getSharedPreferences(StorageConstants.PREF_SMS_ARCHIVE_STATUS, MODE_PRIVATE)
                }
                val syncStatus = statusPrefs.getString("sync_status", "never")
                val lastSync = statusPrefs.getLong("last_sync_time", 0L)
                val lastBackup = statusPrefs.getLong("last_backup_time", 0L)
                val syncLine = when (syncStatus) {
                    "ok" -> "آخر مزامنة ناجحة: ${ArabicTextFormat.ltr(formatDate(lastSync))}"
                    "permission_denied" -> "اسمح للتطبيق بقراءة SMS لتفعيل الأرشيف"
                    "error" -> "تعذرت المزامنة الأخيرة؛ ستُعاد المحاولة في الموعد القادم"
                    else -> "المزامنة التلقائية كل 6 ساعات"
                }
                val backupLine = if (lastBackup > 0L) {
                    "آخر نسخة للأرشيف: ${ArabicTextFormat.ltr(formatDate(lastBackup))}"
                } else {
                    "النسخ الاحتياطي التلقائي للأرشيف يومياً"
                }

                var conversations by remember { mutableStateOf<List<ArchivedSms>>(emptyList()) }
                var contactNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
                var loadingConversations by remember { mutableStateOf(true) }

                LaunchedEffect(refreshKey, globalQuery) {
                    loadingConversations = true
                    val (loaded, names) = withContext(Dispatchers.IO) {
                        val list = runCatching {
                            if (globalQuery.isBlank()) db.conversations() else db.search(globalQuery)
                        }.getOrDefault(emptyList())
                        val resolved = mutableMapOf<String, String>()
                        list.asSequence().map { it.address }.distinct().forEach { addr ->
                            contactName(addr)?.let { resolved[addr] = it }
                        }
                        list to resolved
                    }
                    conversations = loaded
                    contactNames = names
                    loadingConversations = false
                }
                val hasReadSms = ContextCompat.checkSelfPermission(
                    this@SmsArchiveActivity, Manifest.permission.READ_SMS
                ) == PackageManager.PERMISSION_GRANTED

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlKamelTopBar(
                        title = "أرشيف جميع رسائل SMS",
                        subtitle = "قاعدة بيانات مستقلة للقراءة فقط",
                        onBack = { finish() }
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                        contentPadding = PaddingValues(
                            horizontal = AlKamelSpacing.screenHorizontal,
                            vertical = AlKamelSpacing.sm
                        ),
                        verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.sm)
                    ) {
                        busyMessage?.let { msg ->
                            item { AlKamelLoadingIndicator(message = msg) }
                        }

                        item {
                            AlKamelCard {
                                Text(syncLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(backupLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                                ) {
                                    AlKamelSecondaryButton(
                                        text = "نسخة احتياطية",
                                        icon = AlKamelIcons.Backup,
                                        enabled = busyMessage == null,
                                        modifier = Modifier.weight(1f),
                                        tag = "archive_backup_btn",
                                        onClick = {
                                            busyMessage = "جارٍ إنشاء نسخة أرشيف SMS…"
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    runCatching { SmsArchiveBackup.create(this@SmsArchiveActivity) }
                                                }
                                                busyMessage = null
                                                res.onSuccess { file ->
                                                    getSharedPreferences(StorageConstants.PREF_SMS_ARCHIVE_STATUS, MODE_PRIVATE).edit()
                                                        .putString("backup_status", "ok")
                                                        .putLong("last_backup_time", System.currentTimeMillis())
                                                        .apply()
                                                    refreshKey++
                                                    Toast.makeText(this@SmsArchiveActivity, "تم التحقق من النسخة: ${file.name}", Toast.LENGTH_LONG).show()
                                                }.onFailure { e ->
                                                    Toast.makeText(this@SmsArchiveActivity, e.message ?: "فشل النسخ", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    )
                                    AlKamelOutlinedButton(
                                        text = "استعادة الأرشيف",
                                        icon = AlKamelIcons.Restore,
                                        enabled = busyMessage == null,
                                        modifier = Modifier.weight(1f),
                                        tag = "archive_restore_btn",
                                        onClick = { showRestoreConfirm = true }
                                    )
                                }
                            }
                        }

                        item {
                            AlKamelSearchBar(
                                query = globalQuery,
                                onQueryChange = { globalQuery = it },
                                placeholder = "ابحث في جميع الرسائل أو الأرقام أو أرقام الكروت…",
                                tag = "archive_global_search"
                            )
                        }

                        if (loadingConversations && conversations.isEmpty()) {
                            item { AlKamelLoadingIndicator(message = "جارٍ تحميل أرشيف الرسائل…") }
                        } else if (conversations.isEmpty()) {
                            item {
                                AlKamelEmptyState(
                                    icon = AlKamelIcons.SmsArchive,
                                    title = if (hasReadSms) "لا توجد رسائل محفوظة بعد" else "يلزم إذن قراءة رسائل SMS",
                                    description = if (hasReadSms) "تتم المزامنة التلقائية كل 6 ساعات لعرض الرسائل هنا بأمان."
                                    else "اسمح للتطبيق بقراءة الرسائل لعرض أرشيف المحادثات."
                                )
                            }
                        } else {
                            items(conversations, key = { "${it.threadId}_${it.id}" }) { msg ->
                                val displayName = contactNames[msg.address] ?: ArabicTextFormat.ltr(msg.address)
                                AlKamelListItem(
                                    title = displayName,
                                    subtitle = msg.body,
                                    meta = ArabicTextFormat.ltr(formatDate(msg.date)),
                                    leadingIcon = AlKamelIcons.SmsArchive,
                                    accentColor = ext.info,
                                    trailingBadgeLabel = if (msg.type == 1) "واردة" else "صادرة",
                                    trailingBadgeTone = if (msg.type == 1) BadgeTone.INFO else BadgeTone.SUCCESS,
                                    showChevron = true,
                                    onClick = {
                                        activeThreadId = msg.threadId
                                        activeAddress = msg.address
                                        threadQuery = ""
                                    }
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
                    }
                }
            } else {
                val threadId = activeThreadId!!
                var headerTitle by remember(activeAddress) { mutableStateOf(ArabicTextFormat.ltr(activeAddress)) }
                var threadMessages by remember(threadId) { mutableStateOf<List<ArchivedSms>>(emptyList()) }

                LaunchedEffect(activeAddress) {
                    val resolved = withContext(Dispatchers.IO) { contactName(activeAddress) }
                    if (!resolved.isNullOrBlank()) headerTitle = resolved
                }
                LaunchedEffect(threadId, threadQuery, refreshKey) {
                    threadMessages = withContext(Dispatchers.IO) {
                        runCatching { db.messages(threadId, threadQuery) }.getOrDefault(emptyList())
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlKamelTopBar(
                        title = headerTitle,
                        subtitle = "اضغط مطولاً على أي رسالة لنسخ نصها",
                        onBack = {
                            activeThreadId = null
                            threadQuery = ""
                        }
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                        contentPadding = PaddingValues(
                            horizontal = AlKamelSpacing.screenHorizontal,
                            vertical = AlKamelSpacing.sm
                        ),
                        verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.xs)
                    ) {
                        item {
                            AlKamelSearchBar(
                                query = threadQuery,
                                onQueryChange = { threadQuery = it },
                                placeholder = "بحث داخل هذه المحادثة…",
                                tag = "archive_thread_search"
                            )
                        }

                        if (threadMessages.isEmpty()) {
                            item {
                                AlKamelEmptyState(
                                    icon = AlKamelIcons.SmsTemplate,
                                    title = "لا توجد رسائل مطابقة",
                                    description = "جرّب كلمة بحث أخرى داخل هذه المحادثة."
                                )
                            }
                        } else {
                            items(threadMessages, key = { it.id }) { msg ->
                                val incoming = msg.type == 1
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(AlKamelRadius.md),
                                        color = if (incoming) MaterialTheme.colorScheme.surface
                                        else MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .widthIn(max = 320.dp)
                                            .testTag("archive_msg_${msg.id}")
                                            .combinedClickable(
                                                onClick = {},
                                                onLongClick = {
                                                    val clip = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                                                    clip.setPrimaryClip(ClipData.newPlainText("SMS", msg.body))
                                                    Toast.makeText(this@SmsArchiveActivity, "تم نسخ نص الرسالة", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                    ) {
                                        Column(modifier = Modifier.padding(AlKamelSpacing.sm)) {
                                            Text(
                                                text = msg.body,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (incoming) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = ArabicTextFormat.ltr(formatDate(msg.date)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(AlKamelSpacing.lg)) }
                    }
                }
            }
        }

        if (showRestoreConfirm) {
            AlKamelConfirmDialog(
                title = "استعادة أرشيف SMS فقط",
                message = "سيتم التحقق من سلامة قاعدة البيانات ثم استبدال أرشيف SMS فقط دون المساس بالمخزون أو المبيعات.",
                confirmLabel = "اختيار ملف ZIP",
                isDestructive = true,
                onConfirm = {
                    showRestoreConfirm = false
                    restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                },
                onDismiss = { showRestoreConfirm = false }
            )
        }
    }

    private fun restoreArchiveFile(uri: Uri) = synchronized(SmsArchiveGate.lock) {
        val temp = File(cacheDir, "sms-restore-${System.currentTimeMillis()}.db")
        var found = false
        val allowedDbNames = setOf(
            StorageConstants.SMS_ARCHIVE_DB_NAME,
            "alkamel_sms_archive_v121.db"
        )
        contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val cleanName = entry.name.replace('\\', '/').substringAfterLast('/')
                    require(cleanName in allowedDbNames && !found) {
                        "ملف النسخة الاحتياطية يحتوي على عناصر غير متوقعة"
                    }
                    FileOutputStream(temp).use { out ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            if (n == 0) continue
                            total += n
                            require(total <= 250L * 1024L * 1024L) { "ملف الأرشيف أكبر من الحد المسموح" }
                            out.write(buffer, 0, n)
                        }
                    }
                    found = true
                    zip.closeEntry()
                }
            }
        } ?: error("تعذر قراءة ملف النسخة الاحتياطية")
        require(found && temp.length() > 0) { "الملف لا يحتوي على أرشيف SMS صالح" }
        val check = SQLiteDatabase.openDatabase(
            temp.absolutePath, null, SQLiteDatabase.OPEN_READONLY
        )
        try {
            check.rawQuery("PRAGMA quick_check", null).use { c ->
                require(c.moveToFirst() && c.getString(0) == "ok") { "قاعدة بيانات النسخة تالفة" }
            }
            check.rawQuery("PRAGMA table_info(sms_archive)", null).use { c ->
                val columns = mutableSetOf<String>()
                val nameColumn = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) columns.add(c.getString(nameColumn))
                require(columns.containsAll(setOf("id", "thread_id", "address", "body", "date", "type"))) {
                    "بنية قاعدة بيانات الأرشيف غير متوافقة"
                }
            }
        } finally {
            check.close()
        }
        val target = getDatabasePath(StorageConstants.SMS_ARCHIVE_DB_NAME)
        val old = File(target.parentFile, target.name + ".previous")
        val wal = File(target.path + "-wal")
        val shm = File(target.path + "-shm")
        if (old.exists() && !old.delete()) error("تعذر حذف ملف الاستعادة السابق")
        if (target.exists() && !target.renameTo(old)) error("تعذر تجهيز قاعدة البيانات الحالية للاستعادة")
        wal.delete(); shm.delete()
        if (!temp.renameTo(target)) {
            if (old.exists() && !old.renameTo(target)) {
                error("تعذر تثبيت قاعدة البيانات المستعادة، والنسخة السابقة محفوظة باسم ${old.name}")
            }
            error("تعذر تثبيت قاعدة البيانات المستعادة")
        }
        old.delete()
    }

    private fun contactName(number: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI.buildUpon().appendPath(number).build(),
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatDate(time: Long): String =
        SimpleDateFormat("yyyy/MM/dd  hh:mm a", Locale.US).format(Date(time))
}
