package ir.mostafavi.sewing.data

/** Daily/monthly workshop activity calculated only from recorded stage-change events. */
data class StageActivitySummary(
    val period: String,
    val measurementCount: Int,
    val fabricReceivedCount: Int,
    val patternMakingCount: Int,
    val firstFittingCount: Int,
    val secondFittingCount: Int,
    val thirdFittingCount: Int,
    val cutCount: Int,
    val sewingCount: Int,
    val fittingReadyCount: Int,
    val ironingReadyCount: Int,
    val deliveryReadyCount: Int,
    val deliveredCount: Int,
    val totalEvents: Int
) {
    /** Compatibility alias for older report consumers. */
    val measurementAndFabricCount: Int get() = measurementCount
}

object StageHistoryCalculator {
    fun byPeriod(
        events: List<GarmentStageHistory>,
        periodOf: (Long) -> String
    ): List<StageActivitySummary> {
        return events.groupBy { periodOf(it.changedAtMillis) }
            .map { (period, rows) ->
                StageActivitySummary(
                    period = period,
                    measurementCount = rows.count { it.toStage == GarmentWorkflowStages.MEASUREMENT },
                    fabricReceivedCount = rows.count { it.toStage == GarmentWorkflowStages.FABRIC_RECEIVED },
                    patternMakingCount = rows.count { it.toStage == GarmentWorkflowStages.PATTERN_MAKING },
                    firstFittingCount = rows.count { it.toStage == GarmentWorkflowStages.FIRST_FITTING },
                    secondFittingCount = rows.count { it.toStage == GarmentWorkflowStages.SECOND_FITTING },
                    thirdFittingCount = rows.count { it.toStage == GarmentWorkflowStages.THIRD_FITTING },
                    cutCount = rows.count { it.toStage == GarmentWorkflowStages.FABRIC_CUTTING || it.toStage == "برش‌خورده" },
                    sewingCount = rows.count { it.toStage == "در حال دوخت" },
                    fittingReadyCount = rows.count { it.toStage == "آماده پرو" },
                    ironingReadyCount = rows.count { it.toStage == "آماده اتو" },
                    deliveryReadyCount = rows.count { it.toStage == GarmentWorkflowStages.READY_FOR_DELIVERY },
                    deliveredCount = rows.count { GarmentWorkflowStages.isDelivered(it.toStage) },
                    totalEvents = rows.size
                )
            }
            .sortedByDescending { it.period }
    }
}
