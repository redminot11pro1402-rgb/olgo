package ir.mostafavi.sewing.data

/** Pure summaries for recorded workshop expenses and dated cash movements. */
object ExpenseCalculator {
    const val FIXED = "ثابت"
    const val VARIABLE = "متغیر"

    data class MonthlyCashSummary(
        val month: String,
        val received: Long,
        val fixedExpenses: Long,
        val variableExpenses: Long
    ) {
        val totalExpenses: Long get() = SafeLongMath.add(fixedExpenses, variableExpenses)
        val netCash: Long get() = SafeLongMath.subtract(received, totalExpenses)
    }

    fun total(expenses: List<Expense>): Long = SafeLongMath.sum(expenses.map { it.amountToman })

    fun totalByType(expenses: List<Expense>, type: String): Long =
        SafeLongMath.sum(expenses.filter { normalizeType(it.expenseType) == type }.map { it.amountToman })

    fun normalizeType(type: String): String = if (type == FIXED) FIXED else VARIABLE

    fun byMonth(expenses: List<Expense>): Map<String, Long> = expenses
        .mapNotNull { expense -> JalaliDate.normalize(expense.expenseDateJalali)?.let { it.substring(0, 7) to expense.amountToman } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, amounts) -> SafeLongMath.sum(amounts) }

    fun byCategory(expenses: List<Expense>): Map<String, Long> = expenses
        .groupBy { it.category.ifBlank { "سایر" } }
        .mapValues { (_, rows) -> SafeLongMath.sum(rows.map { it.amountToman }) }

    fun monthlyCashSummary(payments: List<Payment>, expenses: List<Expense>): List<MonthlyCashSummary> {
        val receivedByMonth = payments.mapNotNull { p ->
            JalaliDate.normalize(p.paymentDateJalali)?.let { it.substring(0, 7) to p.amountToman }
        }.groupBy({ it.first }, { it.second }).mapValues { SafeLongMath.sum(it.value) }
        val fixedByMonth = expenses.filter { normalizeType(it.expenseType) == FIXED }.mapNotNull { e ->
            JalaliDate.normalize(e.expenseDateJalali)?.let { it.substring(0, 7) to e.amountToman }
        }.groupBy({ it.first }, { it.second }).mapValues { SafeLongMath.sum(it.value) }
        val variableByMonth = expenses.filter { normalizeType(it.expenseType) == VARIABLE }.mapNotNull { e ->
            JalaliDate.normalize(e.expenseDateJalali)?.let { it.substring(0, 7) to e.amountToman }
        }.groupBy({ it.first }, { it.second }).mapValues { SafeLongMath.sum(it.value) }
        return (receivedByMonth.keys + fixedByMonth.keys + variableByMonth.keys).sortedDescending().map { month ->
            MonthlyCashSummary(month, receivedByMonth[month] ?: 0L, fixedByMonth[month] ?: 0L, variableByMonth[month] ?: 0L)
        }
    }

    fun netCashAfterExpenses(payments: List<Payment>, expenses: List<Expense>): Long =
        SafeLongMath.subtract(SafeLongMath.sum(payments.map { it.amountToman }), total(expenses))
}
