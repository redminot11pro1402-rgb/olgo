package ir.mostafavi.sewing.data

/** Saturating integer arithmetic for financial totals; never wraps on Long overflow. */
object SafeLongMath {
    fun add(left: Long, right: Long): Long = try {
        Math.addExact(left, right)
    } catch (_: ArithmeticException) {
        if (left >= 0L && right >= 0L) Long.MAX_VALUE else Long.MIN_VALUE
    }

    fun subtract(left: Long, right: Long): Long = try {
        Math.subtractExact(left, right)
    } catch (_: ArithmeticException) {
        if (left >= 0L && right < 0L) Long.MAX_VALUE else Long.MIN_VALUE
    }

    fun negate(value: Long): Long = if (value == Long.MIN_VALUE) Long.MAX_VALUE else -value

    fun sum(values: Iterable<Long>): Long = values.fold(0L, ::add)
}
