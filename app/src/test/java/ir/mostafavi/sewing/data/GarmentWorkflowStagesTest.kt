package ir.mostafavi.sewing.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GarmentWorkflowStagesTest {
    @Test fun exposesNineIndependentMilestonesInOrder() {
        assertEquals(
            listOf(
                "اندازه گیری", "دریافت پارچه", "الگو سازی", "برش پارچه",
                "پرو اول", "پرو دوم", "پرو سوم", "آماده تحویل", "تحویل شد"
            ),
            GarmentWorkflowStages.ordered
        )
    }

    @Test fun onlyReadyForDeliveryIsTheReadyMilestone() {
        assertEquals(7, GarmentWorkflowStages.indexOf(GarmentWorkflowStages.READY_FOR_DELIVERY))
        assertEquals(5, GarmentWorkflowStages.indexOf(GarmentWorkflowStages.SECOND_FITTING))
    }

    @Test fun finalStageRecognizesNewAndLegacyLabels() {
        assertTrue(GarmentWorkflowStages.isDelivered(GarmentWorkflowStages.DELIVERED))
        assertTrue(GarmentWorkflowStages.isDelivered("تحویل‌شده"))
        assertTrue(GarmentWorkflowStages.isDelivered("تحویل لباس"))
    }
}
