package ir.mostafavi.sewing.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeLongMathTest {
    @Test fun additionAndSubtractionSaturateInsteadOfWrapping() {
        assertEquals(Long.MAX_VALUE, SafeLongMath.add(Long.MAX_VALUE, 1))
        assertEquals(Long.MIN_VALUE, SafeLongMath.add(Long.MIN_VALUE, -1))
        assertEquals(Long.MAX_VALUE, SafeLongMath.subtract(Long.MAX_VALUE, -1))
        assertEquals(Long.MIN_VALUE, SafeLongMath.subtract(Long.MIN_VALUE, 1))
    }

    @Test fun negativeMinimumCanBeConvertedToCreditWithoutOverflow() {
        assertEquals(Long.MAX_VALUE, SafeLongMath.negate(Long.MIN_VALUE))
    }
}
