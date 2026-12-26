package dev.arnv.bluke.bluetooth

import org.junit.Assert.*
import org.junit.Test

class TransportSelectionTest {
    @Test fun bluetoothInputClassesExcludePhonesComputersAndAudio() {
        for (code in listOf(0x540, 0x580, 0x5c0, 0x504, 0x508, 0x2508))
            assertTrue(isHidAccessoryClass(code))
        for (code in listOf(0x104, 0x204, 0x404, 0x500, 0x510, 0x704))
            assertFalse(isHidAccessoryClass(code))
    }

    @Test fun activeDestinationAndAccessoryPermutations() {
        for (mask in 0..63) {
            fun bit(i: Int) = mask and (1 shl i) != 0
            for (age in listOf(-1L, 0L, 749L, 750L, 15_000L, 15_001L)) {
                for (name in listOf(null, "Laptop", "Mouse")) {
                    val action = accessoryAction(bit(0), bit(1), "Laptop".takeIf { bit(2) },
                        name?.let { AccessoryArrival(it, 0) }, age, bit(3), bit(4), relayEnabled = bit(5))
                    when {
                        !bit(5) || bit(0) || bit(1) || !bit(2) -> assertEquals(AccessoryAction.KEEP, action)
                        name == "Mouse" && age in 0..15_000 && bit(3) && bit(4) -> assertEquals(AccessoryAction.HANDOFF, action)
                        else -> assertEquals(AccessoryAction.OFFER, action)
                    }
                }
            }
        }
    }

    @Test fun routesNeverGuessAnUnverifiedAlternativeOrEvictAnAccessory() {
        for (bits in 0..63) {
            fun bit(i: Int) = bits and (1 shl i) != 0
            val routes = KnownRoutes(bit(0), bit(1), bit(2))
            val accessory = bit(3)
            val available = bit(4)
            val fromLe = bit(5)
            val selected = routes.chooseLe(null, accessory, available)
            if (selected) assertTrue(available && routes.le)
            if (!selected && available && routes.le) assertTrue(routes.classic && !accessory && !routes.lastLe)
            assertEquals(fromLe, routes.chooseLe(fromLe, accessory, available))
            if (fromLe && accessory) assertFalse(routes.canFallBack(true, true))
            else assertEquals(if (fromLe) routes.classic else routes.le, routes.canFallBack(fromLe, accessory))
        }
    }

    @Test fun forgottenOrAmbiguousReceiversNeverFallThroughToAnUnrelatedHost() {
        val paired = setOf("A", "B")
        assertNull(savedReceiver("C", paired) { true })
        assertNull(savedReceiver(null, paired) { true })
        assertNull(savedReceiver(null, emptySet()) { true })
        assertEquals("A", savedReceiver("A", paired) { true })
        assertEquals("B", savedReceiver(null, paired) { it == "B" })
    }

    @Test fun eventStormCannotBounceBetweenTransports() {
        val budget = RecoveryBudget()
        repeat(3) {
            assertTrue(budget.restart())
            assertTrue(budget.switch())
            repeat(100) {
                assertFalse(budget.restart())
                assertFalse(budget.switch())
            }
            budget.ready()
        }
    }
}
