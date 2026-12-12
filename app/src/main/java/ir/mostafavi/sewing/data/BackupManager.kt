package ir.mostafavi.sewing.data

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Backup and restore helpers with validation and rollback protection. */
object BackupManager {
    private const val DATABASE_NAME = "mostafavi_sewing.db"
    private const val MIN_SUPPORTED_SCHEMA_VERSION = 2
    private const val CURRENT_SCHEMA_VERSION = CURRENT_ROOM_SCHEMA_VERSION
    private const val MAX_BACKUP_BYTES = 250L * 1024L * 1024L
    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private val requiredColumns = mapOf(
        "customers" to setOf("id", "fullName", "phone", "notes", "createdAt"),
        "orders" to setOf("id", "customerId", "title", "description", "dueDateJalali", "wageToman", "createdAt"),
        "garments" to setOf("id", "orderId", "garmentName", "fabric", "details", "stage"),
        "payments" to setOf("id", "orderId", "amountToman", "paymentDateJalali", "note", "createdAt")
    )
    private val expenseColumns = setOf("id", "title", "category", "amountToman", "expenseDateJalali", "note", "createdAt")
    private val expenseTypeColumn = "expenseType"
    private val deliveredAtColumn = "deliveredAtMillis"

    suspend fun export(context: Context, db: AppDatabase, destination: Uri) =
        withContext(Dispatchers.IO) {
            val checkpoint = db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)")
            val checkpointComplete = checkpoint.use { cursor ->
                require(cursor.moveToFirst()) { "پشتیبان‌گیری پایگاه داده انجام نشد." }
                cursor.getInt(0) == 0 && cursor.getInt(1) == cursor.getInt(2)
            }
            require(checkpointComplete) { "پایگاه داده در حال استفاده است؛ چند لحظه بعد دوباره پشتیبان بگیر." }

            val source = context.getDatabasePath(DATABASE_NAME)
            require(source.exists() && source.length() > SQLITE_HEADER.size) {
                "فایل پایگاه داده پیدا نشد یا خالی است."
            }
            require(source.length() <= MAX_BACKUP_BYTES) { "حجم پایگاه داده از سقف فایل پشتیبان بیشتر است." }
            var totalUncompressedBytes = source.length()
            context.contentResolver.openOutputStream(destination, "w").use { raw ->
                requireNotNull(raw) { "امکان نوشتن فایل پشتیبان وجود ندارد." }
                ZipOutputStream(raw).use { zip ->
                    zip.putNextEntry(ZipEntry("database/main.db"))
                    FileInputStream(source).use { it.copyTo(zip) }
                    zip.closeEntry()

                    val photos = mutableListOf<Pair<String, String>>()
                    // Original garment photos are part of the backup, not only their URI strings.
                    db.openHelper.readableDatabase.query(
                        "SELECT id, photoUri FROM garments WHERE photoUri IS NOT NULL AND TRIM(photoUri) != '' ORDER BY id"
                    ).use { cursor ->
                        while (cursor.moveToNext()) photos += "garment_${cursor.getLong(0)}" to cursor.getString(1)
                    }
                    // Before/after correction evidence is archived with stable row identifiers.
                    db.openHelper.readableDatabase.query(
                        "SELECT id, beforePhotoUri, afterPhotoUri FROM garment_corrections ORDER BY id"
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(0)
                            if (!cursor.isNull(1) && cursor.getString(1).isNotBlank()) photos += "${id}_before" to cursor.getString(1)
                            if (!cursor.isNull(2) && cursor.getString(2).isNotBlank()) photos += "${id}_after" to cursor.getString(2)
                        }
                    }
                    photos.forEach { (entryName, uriText) ->
                        val photoUri = Uri.parse(uriText)
                        val input = context.contentResolver.openInputStream(photoUri)
                            ?: throw IllegalStateException("یکی از عکس‌های لباس یا اصلاحات قابل خواندن نیست؛ دسترسی عکس را بررسی و دوباره پشتیبان بگیر.")
                        zip.putNextEntry(ZipEntry("photos/$entryName.img"))
                        input.use { stream ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = stream.read(buffer)
                                if (count < 0) break
                                require(count.toLong() <= MAX_BACKUP_BYTES - totalUncompressedBytes) {
                                    "حجم عکس‌ها و پایگاه داده از سقف فایل پشتیبان بیشتر است."
                                }
                                totalUncompressedBytes += count
                                zip.write(buffer, 0, count)
                            }
                        }
                        zip.closeEntry()
                    }
                    zip.finish()
                }
            }
        }

    suspend fun restore(context: Context, db: AppDatabase, sourceUri: Uri): AppDatabase =
        withContext(Dispatchers.IO) {
            val incoming = File(context.cacheDir, "restore_incoming.db")
            val staged = File(context.getDatabasePath(DATABASE_NAME).parentFile, "$DATABASE_NAME.restore_new")
            val target = context.getDatabasePath(DATABASE_NAME)
            val rollback = File(target.parentFile, "$DATABASE_NAME.restore_previous")
            val restoredPhotos = mutableListOf<Pair<String, File>>()
            val photoFolder = File(context.filesDir, "restored_garment_photos_${System.currentTimeMillis()}")
            var restoreCommitted = false
            try {
                context.contentResolver.openInputStream(sourceUri).use { input ->
                    requireNotNull(input) { "فایل انتخاب‌شده قابل خواندن نیست." }
                    val buffered = java.io.BufferedInputStream(input)
                    buffered.mark(SQLITE_HEADER.size)
                    val header = ByteArray(SQLITE_HEADER.size)
                    val read = buffered.read(header)
                    buffered.reset()
                    if (read == SQLITE_HEADER.size && header.contentEquals(SQLITE_HEADER)) {
                        FileOutputStream(incoming).use { buffered.copyTo(it) }
                    } else {
                        ZipInputStream(buffered).use { zip ->
                            var total = 0L
                            var foundDatabase = false
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                require(!entry.isDirectory && !entry.name.startsWith("/") && !entry.name.contains("..")) {
                                    "ساختار فایل پشتیبان نامعتبر است."
                                }
                                when {
                                    entry.name == "database/main.db" -> {
                                        require(!foundDatabase) { "فایل پایگاه داده بیش از یک بار در بسته پشتیبان آمده است." }
                                        FileOutputStream(incoming).use { out ->
                                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                            while (true) {
                                                val n = zip.read(buffer); if (n < 0) break
                                                total += n; require(total <= MAX_BACKUP_BYTES) { "حجم فایل پشتیبان بیش از حد مجاز است." }
                                                out.write(buffer, 0, n)
                                            }
                                        }
                                        foundDatabase = true
                                    }
                                    entry.name.startsWith("photos/") && entry.name.endsWith(".img") -> {
                                        val key = entry.name.removePrefix("photos/").removeSuffix(".img")
                                        require(key.matches(Regex("(?:garment_[0-9]+|[0-9]+_(before|after))"))) { "نام یکی از عکس‌های پشتیبان نامعتبر است." }
                                        require(restoredPhotos.none { it.first == key }) { "یک عکس در بسته پشتیبان تکرار شده است." }
                                        photoFolder.mkdirs()
                                        val photoFile = File(photoFolder, "$key.img")
                                        FileOutputStream(photoFile).use { out ->
                                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                            while (true) {
                                                val n = zip.read(buffer); if (n < 0) break
                                                total += n; require(total <= MAX_BACKUP_BYTES) { "حجم فایل پشتیبان بیش از حد مجاز است." }
                                                out.write(buffer, 0, n)
                                            }
                                        }
                                        require(photoFile.length() > 0L) { "یکی از عکس‌های پشتیبان خالی است." }
                                        require(isReadableImage(photoFile)) { "یکی از عکس‌های پشتیبان خراب یا غیرقابل‌خواندن است." }
                                        restoredPhotos.add(key to photoFile)
                                    }
                                    else -> throw IllegalArgumentException("فایل اضافی یا ناشناخته در بسته پشتیبان وجود دارد.")
                                }
                                zip.closeEntry()
                            }
                            require(foundDatabase) { "فایل پایگاه داده در بسته پشتیبان پیدا نشد." }
                        }
                    }
                }
                validateBackup(incoming)
                validateArchivedPhotos(incoming, restoredPhotos)
                staged.parentFile?.mkdirs()
                incoming.copyTo(staged, overwrite = true)
                AppDatabase.closeAndReset()
                // Room has closed the database; remove only its transient SQLite sidecars.
                File(target.absolutePath + "-wal").delete()
                File(target.absolutePath + "-shm").delete()
                rollback.delete()
                if (target.exists()) {
                    require(target.renameTo(rollback)) { "تهیه نسخه احتیاطی از پایگاه داده فعلی ناموفق بود؛ بازیابی متوقف شد." }
                }
                try {
                    require(staged.renameTo(target)) { "جایگزینی پایگاه داده انجام نشد." }
                    // Repoint archived photo evidence to app-private files so it remains available offline.
                    if (restoredPhotos.isNotEmpty()) {
                        val rawDb = SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
                        try {
                            restoredPhotos.forEach { (key, photo) ->
                                if (key.startsWith("garment_")) {
                                    val garmentId = key.removePrefix("garment_").toLong()
                                    rawDb.execSQL("UPDATE garments SET photoUri = ? WHERE id = ?", arrayOf(Uri.fromFile(photo).toString(), garmentId))
                                } else {
                                    val parts = key.split('_')
                                    val column = if (parts[1] == "before") "beforePhotoUri" else "afterPhotoUri"
                                    rawDb.execSQL("UPDATE garment_corrections SET $column = ? WHERE id = ?", arrayOf(Uri.fromFile(photo).toString(), parts[0].toLong()))
                                }
                            }
                        } finally { rawDb.close() }
                    }
                    val restored = AppDatabase.get(context)
                    restored.openHelper.writableDatabase
                    rollback.delete()
                    restoreCommitted = true
                    restored
                } catch (failure: Exception) {
                    AppDatabase.closeAndReset()
                    target.delete()
                    if (rollback.exists()) rollback.renameTo(target)
                    runCatching { AppDatabase.get(context).also { it.openHelper.writableDatabase } }
                    throw IllegalStateException(
                        "بازیابی انجام نشد؛ پایگاه داده قبلی بازگردانده شد. علت: ${failure.localizedMessage ?: "خطای نامشخص"}",
                        failure
                    )
                }
            } finally {
                incoming.delete()
                staged.delete()
                if (!restoreCommitted) photoFolder.deleteRecursively()
            }
        }

    private fun isReadableImage(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val sampled = BitmapFactory.Options().apply { inSampleSize = 16 }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, sampled)
            if (bitmap != null) {
                bitmap.recycle()
                return true
            }
        }
        // Older supported Android releases may not decode HEIF/AVIF through BitmapFactory.
        val header = ByteArray(16)
        val count = FileInputStream(file).use { it.read(header) }
        if (count < 12) return false
        val ascii = String(header, 0, count, Charsets.ISO_8859_1)
        val brand = if (count >= 12) ascii.substring(8, 12) else ""
        return ascii.substring(4, 8) == "ftyp" && brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1", "avif")
    }

    /** Validates photo payloads and, for v19+ archives, enforces complete photo coverage. */
    private fun validateArchivedPhotos(databaseFile: File, photos: List<Pair<String, File>>) {
        val keys = photos.mapTo(mutableSetOf()) { it.first }
        val checkDb = SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            if (checkDb.version >= 19) {
                checkDb.rawQuery("SELECT id FROM garments WHERE photoUri IS NOT NULL AND TRIM(photoUri) != ''", null).use { cursor ->
                    while (cursor.moveToNext()) require("garment_${cursor.getLong(0)}" in keys) {
                        "عکس اصلی یکی از لباس‌ها در فایل پشتیبان وجود ندارد؛ بازیابی برای حفظ اطلاعات متوقف شد."
                    }
                }
                checkDb.rawQuery("SELECT id, beforePhotoUri, afterPhotoUri FROM garment_corrections", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        if (!cursor.isNull(1) && cursor.getString(1).isNotBlank()) require("${id}_before" in keys) {
                            "عکس قبل اصلاح در فایل پشتیبان ناقص است؛ بازیابی متوقف شد."
                        }
                        if (!cursor.isNull(2) && cursor.getString(2).isNotBlank()) require("${id}_after" in keys) {
                            "عکس بعد اصلاح در فایل پشتیبان ناقص است؛ بازیابی متوقف شد."
                        }
                    }
                }
            }
        } finally { checkDb.close() }
    }

    private fun validateBackup(file: File) {
        require(file.exists() && file.length() > SQLITE_HEADER.size) { "فایل پشتیبان خالی یا ناقص است." }
        require(file.length() <= MAX_BACKUP_BYTES) { "حجم پایگاه داده پشتیبان از سقف مجاز بیشتر است." }
        FileInputStream(file).use { input ->
            val header = ByteArray(SQLITE_HEADER.size)
            require(input.read(header) == header.size && header.contentEquals(SQLITE_HEADER)) {
                "این فایل، نسخه پشتیبان معتبر SQLite نیست."
            }
        }
        val checkDb = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            checkDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                    "ساختار فایل پشتیبان سالم نیست."
                }
            }
            require(checkDb.version in MIN_SUPPORTED_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION) {
                "نسخه ساختار این پشتیبان با برنامه سازگار نیست (نسخه فایل: ${checkDb.version})."
            }
            requiredColumns.forEach { (table, expected) ->
                val actual = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) actual += cursor.getString(nameIndex)
                }
                require(actual.containsAll(expected)) {
                    "ساختار جدول $table در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 8) {
                val paymentHistoryColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`payment_history`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) paymentHistoryColumns += cursor.getString(nameIndex)
                }
                require(paymentHistoryColumns.containsAll(setOf("id", "paymentId", "orderId", "action", "oldAmountToman", "newAmountToman", "oldPaymentDateJalali", "newPaymentDateJalali", "oldNote", "newNote", "changedAtMillis"))) {
                    "ساختار تاریخچه مالی پرداخت‌ها در فایل پشتیبان کامل نیست."
                }
                val repairColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`repair_orders`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) repairColumns += cursor.getString(nameIndex)
                }
                require(repairColumns.containsAll(setOf("id", "customerId", "garmentName", "repairDescription", "dueDateJalali", "priceToman", "status", "createdAt"))) {
                    "ساختار سفارش‌های تعمیرات در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 9) {
                val repairPaymentColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`repair_payments`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) repairPaymentColumns += cursor.getString(nameIndex)
                }
                require(repairPaymentColumns.containsAll(setOf("id", "repairOrderId", "amountToman", "paymentDateJalali", "note", "createdAt"))) {
                    "ساختار پرداخت‌های تعمیرات در فایل پشتیبان کامل نیست."
                }
                val repairHistoryColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`repair_payment_history`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) repairHistoryColumns += cursor.getString(nameIndex)
                }
                require(repairHistoryColumns.containsAll(setOf("id", "repairPaymentId", "repairOrderId", "action", "oldAmountToman", "newAmountToman", "oldPaymentDateJalali", "newPaymentDateJalali", "oldNote", "newNote", "changedAtMillis"))) {
                    "ساختار تاریخچه پرداخت تعمیرات در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 10) {
                val repairExpenseColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`repair_expenses`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) repairExpenseColumns += cursor.getString(nameIndex)
                }
                require(repairExpenseColumns.containsAll(setOf("id", "repairOrderId", "title", "amountToman", "expenseDateJalali", "note", "createdAt"))) {
                    "ساختار هزینه‌های تعمیرات در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 7) {
                val orderHistoryColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`order_change_history`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) orderHistoryColumns += cursor.getString(nameIndex)
                }
                require(orderHistoryColumns.containsAll(setOf("id", "orderId", "oldTitle", "newTitle", "oldDescription", "newDescription", "oldDueDateJalali", "newDueDateJalali", "oldWageToman", "newWageToman", "changedAtMillis"))) {
                    "ساختار تاریخچه تغییرات سفارش در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 6) {
                val historyColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`garment_stage_history`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) historyColumns += cursor.getString(nameIndex)
                }
                require(historyColumns.containsAll(setOf("id", "garmentId", "fromStage", "toStage", "changedAtMillis"))) {
                    "ساختار تاریخچه مراحل دوخت در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 5) {
                val garmentColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`garments`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) garmentColumns += cursor.getString(nameIndex)
                }
                require(deliveredAtColumn in garmentColumns) { "ستون تاریخ تحویل لباس در فایل پشتیبان پیدا نشد." }
                if (checkDb.version >= 11) {
                    require("wageToman" in garmentColumns) { "ستون اجرت مستقل لباس در فایل پشتیبان پیدا نشد." }
                }
            }
            if (checkDb.version >= 11) {
                val measurementColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`customer_measurements`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) measurementColumns += cursor.getString(nameIndex)
                }
                require(measurementColumns.containsAll(setOf("id", "customerId", "garmentType", "measurementName", "measurementValue", "unit", "note", "createdAt"))) {
                    "ساختار اندازه‌گیری‌های اختصاصی مشتری در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 12) {
                val snapshotColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`order_measurement_snapshots`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) snapshotColumns += cursor.getString(nameIndex)
                }
                val requiredSnapshotColumns = setOf("id", "orderId", "sourceMeasurementId", "garmentType", "measurementName", "measurementValue", "unit", "note", "capturedAt")
                require(snapshotColumns.containsAll(requiredSnapshotColumns)) {
                    "ساختار اندازه‌های ثبت‌شده در سفارش در فایل پشتیبان کامل نیست."
                }
                if (checkDb.version >= 13) require("garmentId" in snapshotColumns) {
                    "ستون ارتباط اندازه با لباس در فایل پشتیبان پیدا نشد."
                }
            }
            if (checkDb.version >= 18) {
                val photoColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`garments`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) photoColumns += cursor.getString(nameIndex)
                }
                require("photoUri" in photoColumns) { "ستون عکس اصلی لباس در فایل پشتیبان پیدا نشد." }
            }
            if (checkDb.version >= 19) {
                val fittingColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`garments`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) fittingColumns += cursor.getString(nameIndex)
                }
                require("thirdFittingDateJalali" in fittingColumns) { "ستون تاریخ پرو سوم در فایل پشتیبان پیدا نشد." }
            }
            if (checkDb.version >= 14) {
                val correctionColumns = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`garment_corrections`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) correctionColumns += cursor.getString(nameIndex)
                }
                require(correctionColumns.containsAll(setOf("id", "garmentId", "fittingStage", "title", "description", "correctionDateJalali", "createdAtMillis", "beforePhotoUri", "afterPhotoUri"))) {
                    "ساختار توضیحات و اصلاحات لباس در فایل پشتیبان کامل نیست."
                }
            }
            if (checkDb.version >= 3) {
                val actual = mutableSetOf<String>()
                checkDb.rawQuery("PRAGMA table_info(`expenses`)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) actual += cursor.getString(nameIndex)
                }
                require(actual.containsAll(expenseColumns)) { "ساختار جدول هزینه‌ها در فایل پشتیبان کامل نیست." }
                if (checkDb.version >= 4) {
                    require(expenseTypeColumn in actual) { "ستون نوع هزینه در فایل پشتیبان پیدا نشد." }
                }
            }
        } finally {
            checkDb.close()
        }
    }
}
