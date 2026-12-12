package ir.mostafavi.sewing.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StageHistoryCalculatorTest {
    @Test fun countsRecordedTransitionsByPeriodAndDoesNotInferMissingHistory() {
        val events = listOf(
            GarmentStageHistory(1, 10, "ثبت‌شده", "برش‌خورده", 100),
            GarmentStageHistory(2, 10, "برش‌خورده", "در حال دوخت", 200),
            GarmentStageHistory(3, 11, "آماده اتو", "تحویل‌شده", 300),
            GarmentStageHistory(4, 12, "ثبت‌شده", "آماده پرو", 1_100)
        )
        val result = StageHistoryCalculator.byPeriod(events) { if (it < 1_000) "1405/09" else "1405/10" }
        assertEquals(2, result.size)
        assertEquals("1405/10", result[0].period)
        assertEquals(1, result[0].fittingReadyCount)
        assertEquals(1, result[0].totalEvents)
        assertEquals("1405/09", result[1].period)
        assertEquals(1, result[1].cutCount)
        assertEquals(1, result[1].sewingCount)
        assertEquals(1, result[1].deliveredCount)
        assertEquals(3, result[1].totalEvents)
    }
    @Test fun countsTheNineAtelierMilestonesAndRecognizesLegacyDelivery() {
        val events = listOf(
            GarmentStageHistory(1, 1, "—", GarmentWorkflowStages.MEASUREMENT, 100),
            GarmentStageHistory(2, 1, GarmentWorkflowStages.MEASUREMENT, GarmentWorkflowStages.FABRIC_RECEIVED, 200),
            GarmentStageHistory(3, 1, GarmentWorkflowStages.FABRIC_RECEIVED, GarmentWorkflowStages.PATTERN_MAKING, 300),
            GarmentStageHistory(4, 1, GarmentWorkflowStages.PATTERN_MAKING, GarmentWorkflowStages.FABRIC_CUTTING, 400),
            GarmentStageHistory(5, 1, GarmentWorkflowStages.FABRIC_CUTTING, GarmentWorkflowStages.FIRST_FITTING, 500),
            GarmentStageHistory(6, 1, GarmentWorkflowStages.FIRST_FITTING, GarmentWorkflowStages.SECOND_FITTING, 600),
            GarmentStageHistory(7, 1, GarmentWorkflowStages.SECOND_FITTING, GarmentWorkflowStages.THIRD_FITTING, 700),
            GarmentStageHistory(8, 1, GarmentWorkflowStages.THIRD_FITTING, GarmentWorkflowStages.READY_FOR_DELIVERY, 800),
            GarmentStageHistory(9, 1, GarmentWorkflowStages.READY_FOR_DELIVERY, GarmentWorkflowStages.DELIVERED, 900),
            GarmentStageHistory(10, 2, "آماده تحویل", "تحویل‌شده", 1_000)
        )
        val summary = StageHistoryCalculator.byPeriod(events) { "1405/09" }.single()
        assertEquals(1, summary.measurementCount)
        assertEquals(1, summary.fabricReceivedCount)
        assertEquals(1, summary.patternMakingCount)
        assertEquals(1, summary.cutCount)
        assertEquals(1, summary.firstFittingCount)
        assertEquals(1, summary.secondFittingCount)
        assertEquals(1, summary.thirdFittingCount)
        assertEquals(1, summary.deliveryReadyCount)
        assertEquals(2, summary.deliveredCount)
    }

}
