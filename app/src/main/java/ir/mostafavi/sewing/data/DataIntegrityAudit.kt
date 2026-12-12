package ir.mostafavi.sewing.data

/** Read-only audit of cross-record consistency and common data-entry mistakes. */
enum class AuditSeverity { ERROR, WARNING }

data class DataIntegrityIssue(
    val code: String,
    val severity: AuditSeverity,
    val message: String,
    val recordType: String,
    val recordId: Long
)

object DataIntegrityAudit {
    fun inspect(
        customers: List<Customer>,
        orders: List<SewingOrder>,
        garments: List<Garment>,
        payments: List<Payment>,
        expenses: List<Expense> = emptyList(),
        stageHistory: List<GarmentStageHistory> = emptyList(),
        orderHistory: List<OrderChangeHistory> = emptyList(),
        paymentHistory: List<PaymentHistory> = emptyList(),
        repairs: List<RepairOrder> = emptyList(),
        repairPayments: List<RepairPayment> = emptyList(),
        repairPaymentHistory: List<RepairPaymentHistory> = emptyList(),
        repairExpenses: List<RepairExpense> = emptyList(),
        customerMeasurements: List<CustomerMeasurement> = emptyList(),
        snapshots: List<OrderMeasurementSnapshot> = emptyList(),
        corrections: List<GarmentCorrection> = emptyList()
    ): List<DataIntegrityIssue> {
        val issues = mutableListOf<DataIntegrityIssue>()
        val customerIds = customers.mapTo(mutableSetOf()) { it.id }
        val orderById = orders.associateBy { it.id }
        val garmentById = garments.associateBy { it.id }
        val paymentById = payments.associateBy { it.id }
        val repairById = repairs.associateBy { it.id }

        fun add(code: String, message: String, type: String, id: Long, severity: AuditSeverity = AuditSeverity.ERROR) {
            issues += DataIntegrityIssue(code, severity, message, type, id)
        }

        customers.filter { it.fullName.isBlank() }.forEach { add("customer_name_blank", "نام مشتری خالی است.", "مشتری", it.id) }
        customers.filter { it.phone.isNotBlank() }.groupBy { normalizePhone(it.phone) }
            .filterKeys { it.isNotBlank() }.filterValues { it.size > 1 }.values.flatten().forEach {
                add("duplicate_customer_phone", "شماره تماس این مشتری برای بیش از یک پرونده ثبت شده است؛ تطبیق دستی لازم است.", "مشتری", it.id, AuditSeverity.WARNING)
            }

        orders.forEach { order ->
            if (order.customerId !in customerIds) add("order_customer_missing", "مشتری مرتبط با این سفارش پیدا نشد.", "سفارش", order.id)
            if (order.title.isBlank()) add("order_title_blank", "عنوان سفارش خالی است.", "سفارش", order.id)
            if (order.wageToman < 0) add("negative_order_wage", "اجرت سفارش منفی ثبت شده است.", "سفارش", order.id)
            if (order.dueDateJalali.isNotBlank() && JalaliDate.normalize(order.dueDateJalali) == null)
                add("invalid_order_due_date", "موعد تحویل، تاریخ شمسی معتبر نیست.", "سفارش", order.id, AuditSeverity.WARNING)
        }

        garments.forEach { garment ->
            if (garment.orderId !in orderById) add("garment_order_missing", "سفارش مرتبط با این لباس پیدا نشد.", "لباس", garment.id)
            if (garment.garmentName.isBlank()) add("garment_name_blank", "نام لباس خالی است.", "لباس", garment.id)
            if (garment.wageToman < 0) add("negative_garment_wage", "اجرت لباس منفی ثبت شده است.", "لباس", garment.id)
            listOf(garment.firstFittingDateJalali, garment.secondFittingDateJalali, garment.thirdFittingDateJalali)
                .filter { it.isNotBlank() && JalaliDate.normalize(it) == null }.forEach {
                    add("invalid_garment_fitting_date", "یکی از تاریخ‌های پرو این لباس معتبر نیست.", "لباس", garment.id, AuditSeverity.WARNING)
                }
            if (!garment.photoUri.isNullOrBlank() && !garment.photoUri.startsWith("content:") && !garment.photoUri.startsWith("file:"))
                add("unusual_garment_photo_uri", "مسیر عکس اصلی لباس از نوع URI معمول اندروید نیست؛ دسترسی عکس بررسی شود.", "لباس", garment.id, AuditSeverity.WARNING)
        }

        payments.forEach { payment ->
            if (payment.orderId !in orderById) add("payment_order_missing", "سفارش مرتبط با این پرداخت پیدا نشد.", "پرداخت", payment.id)
            if (payment.amountToman <= 0) add("invalid_payment_amount", "مبلغ پرداخت باید بیشتر از صفر باشد.", "پرداخت", payment.id)
            if (JalaliDate.normalize(payment.paymentDateJalali) == null) add("invalid_payment_date", "تاریخ پرداخت، تاریخ شمسی معتبر نیست.", "پرداخت", payment.id, AuditSeverity.WARNING)
        }
        expenses.forEach { expense ->
            if (expense.title.isBlank()) add("expense_title_blank", "عنوان هزینه خالی است.", "هزینه", expense.id)
            if (expense.amountToman <= 0) add("invalid_expense_amount", "مبلغ هزینه باید بیشتر از صفر باشد.", "هزینه", expense.id)
            if (expense.expenseType !in setOf(ExpenseCalculator.FIXED, ExpenseCalculator.VARIABLE)) add("invalid_expense_type", "نوع هزینه نامعتبر است؛ در گزارش به‌عنوان متغیر محاسبه می‌شود.", "هزینه", expense.id, AuditSeverity.WARNING)
            if (JalaliDate.normalize(expense.expenseDateJalali) == null) add("invalid_expense_date", "تاریخ هزینه، تاریخ شمسی معتبر نیست.", "هزینه", expense.id, AuditSeverity.WARNING)
        }
        stageHistory.forEach { if (it.garmentId !in garmentById) add("stage_history_garment_missing", "تاریخچه مرحله به لباس موجودی متصل نیست.", "تاریخچه مرحله", it.id) }
        orderHistory.forEach { if (it.orderId !in orderById) add("order_history_order_missing", "تاریخچه تغییرات به سفارش موجودی متصل نیست.", "تاریخچه سفارش", it.id) }
        paymentHistory.forEach {
            if (it.orderId !in orderById) add("payment_history_order_missing", "تاریخچه پرداخت به سفارش موجودی متصل نیست.", "تاریخچه پرداخت", it.id)
            if (it.action != "حذف" && it.paymentId !in paymentById) add("payment_history_payment_missing", "تاریخچه پرداخت به رکورد پرداخت موجودی متصل نیست.", "تاریخچه پرداخت", it.id, AuditSeverity.WARNING)
        }

        repairs.forEach { repair ->
            if (repair.customerId !in customerIds) add("repair_customer_missing", "مشتری مرتبط با تعمیر پیدا نشد.", "تعمیر", repair.id)
            if (repair.garmentName.isBlank()) add("repair_garment_blank", "نام لباس تعمیر خالی است.", "تعمیر", repair.id)
            if (repair.priceToman < 0) add("repair_price_negative", "اجرت تعمیر منفی ثبت شده است.", "تعمیر", repair.id)
            if (repair.dueDateJalali.isNotBlank() && JalaliDate.normalize(repair.dueDateJalali) == null) add("repair_due_date_invalid", "موعد تعمیر معتبر نیست.", "تعمیر", repair.id, AuditSeverity.WARNING)
        }
        repairPayments.forEach { payment ->
            if (payment.repairOrderId !in repairById) add("repair_payment_parent_missing", "تعمیر والد این پرداخت پیدا نشد.", "پرداخت تعمیر", payment.id)
            if (payment.amountToman <= 0) add("repair_payment_amount_invalid", "مبلغ پرداخت تعمیر باید بیشتر از صفر باشد.", "پرداخت تعمیر", payment.id)
            if (JalaliDate.normalize(payment.paymentDateJalali) == null) add("repair_payment_date_invalid", "تاریخ پرداخت تعمیر معتبر نیست.", "پرداخت تعمیر", payment.id, AuditSeverity.WARNING)
        }
        repairExpenses.forEach { expense ->
            if (expense.repairOrderId !in repairById) add("repair_expense_parent_missing", "تعمیر والد این هزینه پیدا نشد.", "هزینه تعمیر", expense.id)
            if (expense.title.isBlank() || expense.amountToman <= 0) add("repair_expense_invalid", "عنوان و مبلغ هزینه تعمیر باید معتبر باشند.", "هزینه تعمیر", expense.id)
            if (JalaliDate.normalize(expense.expenseDateJalali) == null) add("repair_expense_date_invalid", "تاریخ هزینه تعمیر معتبر نیست.", "هزینه تعمیر", expense.id, AuditSeverity.WARNING)
        }
        repairPaymentHistory.forEach { event ->
            if (event.repairOrderId !in repairById) add("repair_payment_history_parent_missing", "تاریخچه پرداخت به تعمیر موجودی متصل نیست.", "تاریخچه پرداخت تعمیر", event.id)
            if (event.action != "حذف" && repairPayments.none { it.id == event.repairPaymentId }) add("repair_payment_history_payment_missing", "رکورد پرداخت مرتبط با تاریخچه پیدا نشد.", "تاریخچه پرداخت تعمیر", event.id, AuditSeverity.WARNING)
        }
        customerMeasurements.forEach { measurement ->
            if (measurement.customerId !in customerIds) add("measurement_customer_missing", "اندازه‌گیری به مشتری موجودی متصل نیست.", "اندازه‌گیری", measurement.id)
            if (measurement.measurementName.isBlank() || measurement.measurementValue.isBlank()) add("measurement_value_blank", "عنوان یا مقدار اندازه‌گیری خالی است.", "اندازه‌گیری", measurement.id, AuditSeverity.WARNING)
        }
        snapshots.forEach { snapshot ->
            if (snapshot.orderId !in orderById) add("snapshot_order_missing", "Snapshot اندازه به سفارش موجودی متصل نیست.", "Snapshot اندازه", snapshot.id)
            if (snapshot.garmentId != null && snapshot.garmentId !in garmentById) add("snapshot_garment_missing", "Snapshot اندازه به لباس موجودی متصل نیست.", "Snapshot اندازه", snapshot.id)
            val snapshotGarment = snapshot.garmentId?.let { garmentById[it] }
            if (snapshotGarment != null && snapshotGarment.orderId != snapshot.orderId)
                add("snapshot_order_garment_mismatch", "سفارش Snapshot با سفارش لباس مرجع یکسان نیست.", "Snapshot اندازه", snapshot.id)
        }
        corrections.forEach { correction ->
            if (correction.garmentId !in garmentById) add("correction_garment_missing", "سابقه اصلاح به لباس موجودی متصل نیست.", "اصلاح لباس", correction.id)
            if (correction.title.isBlank() || correction.description.isBlank()) add("correction_text_blank", "عنوان یا شرح اصلاح خالی است.", "اصلاح لباس", correction.id, AuditSeverity.WARNING)
            if (JalaliDate.normalize(correction.correctionDateJalali) == null) add("correction_date_invalid", "تاریخ اصلاح معتبر نیست.", "اصلاح لباس", correction.id, AuditSeverity.WARNING)
            listOf(correction.beforePhotoUri, correction.afterPhotoUri).filterNotNull().filter { it.isNotBlank() && !it.startsWith("content:") && !it.startsWith("file:") }.forEach {
                add("correction_photo_uri_unusual", "مسیر یکی از عکس‌های اصلاح از نوع URI معمول اندروید نیست.", "اصلاح لباس", correction.id, AuditSeverity.WARNING)
            }
        }

        return issues.sortedWith(compareBy<DataIntegrityIssue> { it.severity.ordinal }.thenBy { it.recordType }.thenBy { it.recordId })
    }

    private fun normalizePhone(value: String): String = value.map { ch ->
        when (ch) {
            in '۰'..'۹' -> ('0'.code + ch.code - '۰'.code).toChar()
            in '٠'..'٩' -> ('0'.code + ch.code - '٠'.code).toChar()
            else -> ch
        }
    }.joinToString("").filter { it.isDigit() }
}
