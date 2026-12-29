package com.example

import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.data.FleetRepository
import com.example.data.PasscodeHasher
import com.example.data.VehicleEntity
import com.example.data.VehicleWithWaivers
import com.example.data.WaiverCategory
import com.example.data.WaiverItemEntity
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class MultiFleetTrackerTest {

    @Test
    fun passcodeHasher_usesUniqueSaltAndVerifiesCorrectly() {
        val first = PasscodeHasher.hash("FleetPass2026")
        val second = PasscodeHasher.hash("FleetPass2026")

        assertNotEquals("Salts should be unique per hash", first.saltHex, second.saltHex)
        assertNotEquals("Hashes should differ with different salts", first.hashHex, second.hashHex)
        assertTrue(PasscodeHasher.verify("FleetPass2026", first.hashHex, first.saltHex))
        assertFalse(PasscodeHasher.verify("WrongPass", first.hashHex, first.saltHex))
    }

    @Test
    fun adminEmailNormalizationAndValidation() {
        assertEquals("admin@company.com", AdminRepository.normalizeEmail("  Admin@Company.COM  "))
        assertTrue(AdminRepository.isValidEmail("fleet.ops+1@example.org"))
        assertFalse(AdminRepository.isValidEmail("not-an-email"))
        assertFalse(AdminRepository.isValidEmail("bad@email"))
        assertFalse(AdminRepository.isValidEmail(""))
    }

    @Test
    fun fleetAssignedEmailsSanitization_deduplicatesAndNormalizes() {
        val sanitized = FleetRepository.sanitizeAssignedEmails(
            listOf(
                "  DriverA@Company.com ",
                "drivera@company.com",
                "invalid-email",
                "DriverB@Company.com"
            )
        )
        assertEquals(listOf("drivera@company.com", "driverb@company.com"), sanitized)
    }

    @Test
    fun defaultQrCodeGeneration_normalizesRegistration() {
        assertEquals("WIT-FL-4829A", FleetRepository.defaultQrCodeForRegistration("fl-4829 a"))
    }

    @Test
    fun vehicleWithWaivers_computesActiveResolvedCountsAndOrdering() {
        val vehicle = VehicleEntity(
            id = "veh_1",
            fleetId = "fleet_north",
            assignedEmails = listOf("driver@company.com"),
            registrationNumber = "NR-101",
            serialNumber = "1FTBW2CM5MKA11111",
            make = "Ford",
            model = "Transit 250",
            year = 2024L,
            qrCode = "WIT-NR101"
        )
        val olderActive = WaiverItemEntity(
            id = "w1",
            vehicleId = "veh_1",
            fleetId = "fleet_north",
            category = WaiverCategory.MINOR_DENT.storageKey,
            areaLocation = "Left fender",
            description = "Small parking ding",
            resolved = false,
            recordedAt = Timestamp(Date(1_700_000_000_000L))
        )
        val newerActive = WaiverItemEntity(
            id = "w2",
            vehicleId = "veh_1",
            fleetId = "fleet_north",
            category = WaiverCategory.PAINT_SCUFF.storageKey,
            areaLocation = "Rear bumper",
            description = "2-inch scuff",
            resolved = false,
            recordedAt = Timestamp(Date(1_700_100_000_000L))
        )
        val resolvedItem = WaiverItemEntity(
            id = "w3",
            vehicleId = "veh_1",
            fleetId = "fleet_north",
            category = WaiverCategory.GLASS_CHIP.storageKey,
            areaLocation = "Passenger mirror",
            description = "Tiny bezel chip",
            resolved = true,
            recordedAt = Timestamp(Date(1_699_900_000_000L)),
            resolvedAt = Timestamp(Date(1_700_050_000_000L))
        )

        val summary = VehicleWithWaivers(
            vehicle = vehicle,
            waiverItems = listOf(olderActive, resolvedItem, newerActive)
        )

        assertEquals(2024, vehicle.yearInt)
        assertEquals(2, summary.activeWaiverCount)
        assertEquals(1, summary.resolvedWaiverCount)
        assertEquals("w2", summary.latestActiveWaiver?.id)

        val fleet = FleetEntity(
            id = "fleet_north",
            name = "North Logistics",
            passcodeHash = "abc",
            passcodeSalt = "def"
        )
        assertTrue(fleet.hasPasscode)
    }

    @Test
    fun sampleFleetCatalog_hasThreeFleetsThreeVehiclesAndOneToTwoWaiversPerVehicle() {
        val fleets = com.example.data.SampleFleetCatalog.fleets
        assertEquals(3, fleets.size)

        val seenFleetIds = mutableSetOf<String>()
        val seenVehicleIds = mutableSetOf<String>()
        val seenRegistrations = mutableSetOf<String>()
        val seenQrCodes = mutableSetOf<String>()
        val seenWaiverIds = mutableSetOf<String>()

        fleets.forEach { fleet ->
            assertTrue("Duplicate fleet id: ${fleet.id}", seenFleetIds.add(fleet.id))
            assertTrue("Passcode too short for ${fleet.name}", fleet.passcode.length >= FleetRepository.MIN_PASSCODE_LENGTH)
            assertEquals("Expected 3 vehicles in ${fleet.name}", 3, fleet.vehicles.size)

            fleet.vehicles.forEach { vehicle ->
                assertTrue("Duplicate vehicle id: ${vehicle.id}", seenVehicleIds.add(vehicle.id))
                assertTrue("Duplicate registration: ${vehicle.registrationNumber}", seenRegistrations.add(vehicle.registrationNumber))
                assertTrue("Duplicate QR: ${vehicle.qrCode}", seenQrCodes.add(vehicle.qrCode))
                assertTrue("Invalid year: ${vehicle.year}", vehicle.year in 1900..2035)
                assertTrue(
                    "Expected 1-2 waivers on ${vehicle.registrationNumber}, got ${vehicle.waivers.size}",
                    vehicle.waivers.size in 1..2
                )
                vehicle.waivers.forEach { waiver ->
                    assertTrue("Duplicate waiver id: ${waiver.id}", seenWaiverIds.add(waiver.id))
                    assertTrue(waiver.areaLocation.isNotBlank() && waiver.areaLocation.length <= 120)
                    assertTrue(waiver.description.isNotBlank() && waiver.description.length <= 500)
                }
            }
        }
    }

    @Test
    fun fleetAdminsMergeAndCheck_alwaysIncludesFleetAdminsInAssignedEmails() {
        val (mergedAssigned, mergedAdmins) = FleetRepository.mergeMembersAndFleetAdmins(
            assignedEmails = listOf("Driver.One@Company.com", "invalid"),
            fleetAdminEmails = listOf("  Lead.North@Company.com ", "driver.one@company.com")
        )
        assertEquals(
            listOf("lead.north@company.com", "driver.one@company.com"),
            mergedAssigned
        )
        assertEquals(
            listOf("lead.north@company.com", "driver.one@company.com"),
            mergedAdmins
        )

        val fleet = FleetEntity(
            id = "fleet_north",
            name = "North Region Logistics",
            assignedEmails = mergedAssigned,
            fleetAdminEmails = mergedAdmins
        )
        assertTrue(fleet.hasFleetAdmin("LEAD.NORTH@company.com"))
        assertFalse(fleet.hasFleetAdmin("metro.driver@company.com"))
    }
}

