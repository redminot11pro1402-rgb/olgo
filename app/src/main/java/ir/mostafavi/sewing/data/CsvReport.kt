package ir.mostafavi.sewing.data

/** Creates a spreadsheet-friendly UTF-8 CSV without changing the database. */
object CsvReport {
    fun build(
        customers: List<Customer>,
        orders: List<SewingOrder>,
        garments: List<Garment>,
        payments: List<Payment>,
        expenses: List<Expense> = emptyList(),
        stageHistory: List<GarmentStageHistory> = emptyList(),
        repairs: List<RepairOrder> = emptyList(),
        repairPayments: List<RepairPayment> = emptyList(),
        repairExpenses: List<RepairExpense> = emptyList(),
        customerMeasurements: List<CustomerMeasurement> = emptyList(),
        orderHistory: List<OrderChangeHistory> = emptyList(),
        paymentHistory: List<PaymentHistory> = emptyList(),
        repairPaymentHistory: List<RepairPaymentHistory> = emptyList(),
        measurementSnapshots: List<OrderMeasurementSnapshot> = emptyList(),
        corrections: List<GarmentCorrection> = emptyList()
    ): String = buildString {
        // UTF-8 BOM improves Persian text detection in desktop spreadsheet apps.
        append('\uFEFF')
        appendLine(listOf("نوع رکورد", "شناسه", "شناسه مرتبط", "نام/عنوان", "تاریخ", "مبلغ (تومان)", "وضعیت", "توضیحات").joinToString(",") { cell(it) })
        customers.forEach { c ->
            appendLine(row("مشتری", c.id, "", c.fullName, "", "", c.phone, c.notes))
        }
        orders.forEach { o ->
            appendLine(row("سفارش", o.id, o.customerId, o.title, o.dueDateJalali, o.wageToman, "", o.description))
        }
        garments.forEach { g ->
            val fittingDates = listOf("پرو اول" to g.firstFittingDateJalali, "پرو دوم" to g.secondFittingDateJalali, "پرو سوم" to g.thirdFittingDateJalali)
                .filter { it.second.isNotBlank() }.joinToString(" | ") { "${it.first}: ${it.second}" }
            appendLine(row("لباس", g.id, g.orderId, g.garmentName, fittingDates, g.wageToman, g.stage,
                listOf(g.fabric, g.details, g.photoUri?.let { "عکس: $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" | ")))
        }
        customerMeasurements.forEach { m ->
            val customer = customers.firstOrNull { it.id == m.customerId }?.fullName.orEmpty()
            appendLine(row("اندازه اختصاصی مشتری", m.id, m.customerId, m.measurementName, "", m.measurementValue, m.garmentType, listOf(customer, m.unit, m.note).filter { it.isNotBlank() }.joinToString(" | ")))
        }
        payments.forEach { p ->
            appendLine(row("پرداخت", p.id, p.orderId, "پرداخت سفارش", p.paymentDateJalali, p.amountToman, "", p.note))
        }
        expenses.forEach { e ->
            appendLine(row("هزینه", e.id, "", e.title, e.expenseDateJalali, e.amountToman, "${e.category} / ${ExpenseCalculator.normalizeType(e.expenseType)}", e.note))
        }
        stageHistory.forEach { event ->
            appendLine(row("تاریخچه مرحله لباس", event.id, event.garmentId, event.toStage,
                JalaliDate.dateOf(event.changedAtMillis), "", "${event.fromStage} ← ${event.toStage}", "زمان ثبت: ${event.changedAtMillis}"))
        }
        repairs.forEach { repair ->
            appendLine(row("تعمیر", repair.id, repair.customerId, repair.garmentName, repair.dueDateJalali,
                repair.priceToman, repair.status, repair.repairDescription))
        }
        repairPayments.forEach { payment ->
            appendLine(row("پرداخت تعمیر", payment.id, payment.repairOrderId, "پرداخت تعمیر", payment.paymentDateJalali,
                payment.amountToman, "", payment.note))
        }
        repairExpenses.forEach { expense ->
            appendLine(row("هزینه تعمیر", expense.id, expense.repairOrderId, expense.title, expense.expenseDateJalali,
                expense.amountToman, "هزینه مستقیم", expense.note))
        }
        orderHistory.forEach { event ->
            appendLine(row("تاریخچه سفارش", event.id, event.orderId, "ویرایش سفارش", JalaliDate.dateOf(event.changedAtMillis),
                "${event.oldWageToman} → ${event.newWageToman}", "${event.oldTitle} → ${event.newTitle}",
                "شرح: ${event.oldDescription} → ${event.newDescription} | موعد: ${event.oldDueDateJalali} → ${event.newDueDateJalali}"))
        }
        paymentHistory.forEach { event ->
            appendLine(row("تاریخچه پرداخت", event.id, event.orderId, "${event.action} پرداخت #${event.paymentId}",
                event.newPaymentDateJalali ?: event.oldPaymentDateJalali ?: JalaliDate.dateOf(event.changedAtMillis),
                "${event.oldAmountToman ?: ""} → ${event.newAmountToman ?: ""}", event.action,
                "یادداشت: ${event.oldNote.orEmpty()} → ${event.newNote.orEmpty()}"))
        }
        repairPaymentHistory.forEach { event ->
            appendLine(row("تاریخچه پرداخت تعمیر", event.id, event.repairOrderId, "${event.action} پرداخت تعمیر #${event.repairPaymentId}",
                event.newPaymentDateJalali ?: event.oldPaymentDateJalali ?: JalaliDate.dateOf(event.changedAtMillis),
                "${event.oldAmountToman ?: ""} → ${event.newAmountToman ?: ""}", event.action,
                "یادداشت: ${event.oldNote.orEmpty()} → ${event.newNote.orEmpty()}"))
        }
        measurementSnapshots.forEach { snapshot ->
            appendLine(row("Snapshot اندازه سفارش", snapshot.id, "${snapshot.orderId}/${snapshot.garmentId ?: ""}", snapshot.measurementName,
                JalaliDate.dateOf(snapshot.capturedAt), snapshot.measurementValue, snapshot.garmentType,
                "واحد: ${snapshot.unit} | یادداشت: ${snapshot.note} | شناسه اندازه اصلی: ${snapshot.sourceMeasurementId ?: ""}"))
        }
        corrections.forEach { correction ->
            appendLine(row("اصلاح لباس", correction.id, correction.garmentId, correction.title, correction.correctionDateJalali,
                "", correction.fittingStage,
                "${correction.description} | عکس قبل: ${correction.beforePhotoUri.orEmpty()} | عکس بعد: ${correction.afterPhotoUri.orEmpty()}"))
        }
    }

    private fun row(vararg values: Any?): String = values.joinToString(",") { cell(it?.toString().orEmpty()) }

    private fun cell(raw: String): String {
        val first = raw.trimStart().firstOrNull()
        val safe = if (first != null && first in setOf('=', '+', '-', '@')) "'" + raw else raw
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
