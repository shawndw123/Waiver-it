package com.example

import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.data.FleetRepository
import com.example.data.MembershipValidationResult
import com.example.data.PasscodeHasher
import com.example.data.UserMembershipSnapshot
import com.example.data.UserProfileRepository
import com.example.data.VehicleEntity
import com.example.data.VehicleWithWaivers
import com.example.data.WaiverCategory
import com.example.data.WaiverItemEntity
import com.example.qr.VehicleDeepLink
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

    @Test
    fun vehicleDeepLink_buildsAndParsesCleanlyWithoutDoubleWrapping() {
        val uri = VehicleDeepLink.buildUri("WIT-NR4821")
        assertEquals("https://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-NR4821", uri)
        assertEquals("WIT-NR4821", VehicleDeepLink.extractCode(uri))
        // Building from an existing HTTPS deep link must not double-wrap
        assertEquals("https://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-NR4821", VehicleDeepLink.buildUri(uri))

        // Legacy custom-scheme builder and parser remain backward compatible
        val legacyUri = VehicleDeepLink.buildAppUri("WIT-NR4821")
        assertEquals("waiverit://vehicle?code=WIT-NR4821", legacyUri)
        assertEquals("WIT-NR4821", VehicleDeepLink.extractCode(legacyUri))
        assertEquals("https://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-NR4821", VehicleDeepLink.buildUri(legacyUri))

        // HTTPS variations: without trailing slash, lowercase path, URL-encoded query, path segment
        assertEquals(
            "WIT-FL 4829",
            VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle?code=WIT-FL%204829")
        )
        assertEquals(
            "WIT-LOWER-77",
            VehicleDeepLink.extractCode("https://shawndw123.github.io/waiver-it/vehicle/?code=WIT-LOWER-77")
        )
        assertEquals(
            "WIT-PATH-02",
            VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle/WIT-PATH-02")
        )
        assertEquals(
            "WIT-PARAM-88",
            VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle/?foo=bar&code=WIT-PARAM-88&fallback=1")
        )

        // Legacy path-based and URL-encoded URIs
        assertEquals("WIT-FL 4829", VehicleDeepLink.extractCode("waiverit://vehicle?code=WIT-FL%204829"))
        assertEquals("WIT-METRO-01", VehicleDeepLink.extractCode("waiverit://vehicle/WIT-METRO-01"))

        // Plain QR stickers pass through cleanly (with control chars stripped)
        assertEquals("WIT-PLAIN-99", VehicleDeepLink.extractCode("  WIT-PLAIN-99\n\t "))

        // Malformed Waiver It URIs and unsafe schemes are rejected
        assertEquals("", VehicleDeepLink.extractCode("http://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-123"))
        assertEquals("", VehicleDeepLink.extractCode("https://user@shawndw123.github.io/Waiver-it/vehicle/?code=WIT-123"))
        assertEquals("", VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle-other/?code=WIT-123"))
        assertEquals("", VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle/"))
        assertEquals("", VehicleDeepLink.extractCode("https://shawndw123.github.io/Waiver-it/vehicle/index.html"))
        assertEquals("", VehicleDeepLink.extractCode("waiverit://other?code=WIT-123"))
        assertEquals("", VehicleDeepLink.extractCode("waiverit://vehicle"))
        assertEquals("", VehicleDeepLink.extractCode("javascript:alert(1)"))
        assertEquals("", VehicleDeepLink.extractCode("data:text/html,abc"))
        assertEquals("", VehicleDeepLink.extractCode("   "))

        // Strict incoming OS deep-link parser rejects plain text and untrusted third-party hosts
        assertEquals("", VehicleDeepLink.parseDeepLinkUri("WIT-PLAIN-99"))
        assertEquals("", VehicleDeepLink.parseDeepLinkUri("https://evil.example.com/Waiver-it/vehicle/?code=WIT-123"))
        assertEquals("", VehicleDeepLink.parseDeepLinkUri("http://shawndw123.github.io/Waiver-it/vehicle/?code=WIT-123"))
    }

    @Test
    fun vehicleDeepLink_supportsUnknownExistingStickersAndOversizedPayloads() {
        // Pre-existing third-party HTTPS / HTTP QR sticker already attached to a vehicle
        val vendorSticker = "https://fleetvendor.example.com/units/TRK-402"
        assertEquals(vendorSticker, VehicleDeepLink.extractCode(vendorSticker))

        // Generated Waiver It HTTPS card wraps the third-party sticker and round-trips cleanly
        val wrappedHttps = VehicleDeepLink.buildUri(vendorSticker)
        assertTrue(wrappedHttps.startsWith("https://shawndw123.github.io/Waiver-it/vehicle/?code="))
        assertEquals(vendorSticker, VehicleDeepLink.extractCode(wrappedHttps))
        assertEquals(vendorSticker, VehicleDeepLink.parseDeepLinkUri(wrappedHttps))
        assertEquals(wrappedHttps, VehicleDeepLink.buildUri(wrappedHttps))

        // Pre-existing HTTP sticker also round-trips cleanly
        val legacyHttpSticker = "http://shop.local/asset/9812"
        assertEquals(legacyHttpSticker, VehicleDeepLink.extractCode(legacyHttpSticker))
        assertEquals(legacyHttpSticker, VehicleDeepLink.parseDeepLinkUri(VehicleDeepLink.buildUri(legacyHttpSticker)))

        // Oversized (>128 char) unknown physical stickers map to a deterministic Firestore-safe EXT- fingerprint
        val hugeSticker = "https://vendor.example.com/assets/inspection?unit=TRK-900&vin=1FTBW2CM5MKA12345&depot=north-bay-04&token=abcdef1234567890abcdef1234567890"
        assertTrue(hugeSticker.length > VehicleDeepLink.MAX_CODE_LENGTH)
        val firstFingerprint = VehicleDeepLink.extractCode(hugeSticker)
        val secondFingerprint = VehicleDeepLink.extractCode(hugeSticker)
        assertEquals(firstFingerprint, secondFingerprint)
        assertTrue(firstFingerprint.startsWith("EXT-"))
        assertTrue(firstFingerprint.length <= VehicleDeepLink.MAX_CODE_LENGTH)

        // Fingerprinted sticker wraps cleanly into an HTTPS camera link and round-trips
        val fingerprintedHttps = VehicleDeepLink.buildUri(hugeSticker)
        assertEquals(firstFingerprint, VehicleDeepLink.parseDeepLinkUri(fingerprintedHttps))
    }

    @Test
    fun membershipCap_regularMemberLimitedToSingleFleet() {
        val driver = "driver@company.com"

        // First fleet assignment succeeds
        val first = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_1",
            previousMembers = emptyList(),
            previousFleetAdmins = emptyList(),
            nextMembers = listOf(driver),
            nextFleetAdmins = emptyList(),
            currentSnapshots = emptyMap()
        )
        assertTrue(first is MembershipValidationResult.Valid)
        val firstPlans = (first as MembershipValidationResult.Valid).plans
        assertEquals(1, firstPlans.size)
        assertEquals(listOf("fleet_1"), firstPlans[0].nextMemberFleetIds)
        assertTrue(firstPlans[0].nextAdminFleetIds.isEmpty())

        // Second fleet assignment as regular member is rejected
        val second = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_2",
            previousMembers = emptyList(),
            previousFleetAdmins = emptyList(),
            nextMembers = listOf(driver),
            nextFleetAdmins = emptyList(),
            currentSnapshots = mapOf(
                driver to UserMembershipSnapshot(
                    email = driver,
                    existsInFirestore = true,
                    isEnterpriseAdmin = false,
                    memberFleetIds = listOf("fleet_1"),
                    adminFleetIds = emptyList()
                )
            )
        )
        assertTrue(second is MembershipValidationResult.Violated)
        assertTrue((second as MembershipValidationResult.Violated).message.contains("1 fleet"))
    }

    @Test
    fun membershipCap_fleetAdminAllowedUpToThreeFleetsAndBlockedOnFourth() {
        val lead = "lead@company.com"

        // 3rd fleet succeeds for a Fleet Admin
        val third = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_3",
            previousMembers = emptyList(),
            previousFleetAdmins = emptyList(),
            nextMembers = listOf(lead),
            nextFleetAdmins = listOf(lead),
            currentSnapshots = mapOf(
                lead to UserMembershipSnapshot(
                    email = lead,
                    existsInFirestore = true,
                    isEnterpriseAdmin = false,
                    memberFleetIds = listOf("fleet_1", "fleet_2"),
                    adminFleetIds = listOf("fleet_1", "fleet_2")
                )
            )
        )
        assertTrue(third is MembershipValidationResult.Valid)
        val thirdPlan = (third as MembershipValidationResult.Valid).plans.single()
        assertEquals(listOf("fleet_1", "fleet_2", "fleet_3"), thirdPlan.nextMemberFleetIds)
        assertEquals(listOf("fleet_1", "fleet_2", "fleet_3"), thirdPlan.nextAdminFleetIds)

        // 4th fleet is rejected for a Fleet Admin
        val fourth = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_4",
            previousMembers = emptyList(),
            previousFleetAdmins = emptyList(),
            nextMembers = listOf(lead),
            nextFleetAdmins = listOf(lead),
            currentSnapshots = mapOf(
                lead to UserMembershipSnapshot(
                    email = lead,
                    existsInFirestore = true,
                    isEnterpriseAdmin = false,
                    memberFleetIds = listOf("fleet_1", "fleet_2", "fleet_3"),
                    adminFleetIds = listOf("fleet_1", "fleet_2", "fleet_3")
                )
            )
        )
        assertTrue(fourth is MembershipValidationResult.Violated)
        assertTrue((fourth as MembershipValidationResult.Violated).message.contains("3 fleets"))
    }

    @Test
    fun membershipCap_demotingFleetAdminWithMultipleFleetsIsRejected() {
        val lead = "lead@company.com"
        val demotion = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_1",
            previousMembers = listOf(lead),
            previousFleetAdmins = listOf(lead),
            nextMembers = listOf(lead),
            nextFleetAdmins = emptyList(),
            currentSnapshots = mapOf(
                lead to UserMembershipSnapshot(
                    email = lead,
                    existsInFirestore = true,
                    isEnterpriseAdmin = false,
                    memberFleetIds = listOf("fleet_1", "fleet_2"),
                    adminFleetIds = listOf("fleet_1")
                )
            )
        )
        assertTrue(demotion is MembershipValidationResult.Violated)
        assertTrue((demotion as MembershipValidationResult.Violated).message.contains("extra fleets"))
    }

    @Test
    fun membershipCap_enterpriseAdminAllowedUnlimitedFleetsAndRemovalClearsMembership() {
        val boss = "enterprise@company.com"
        val fourthForEnterprise = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_4",
            previousMembers = emptyList(),
            previousFleetAdmins = emptyList(),
            nextMembers = listOf(boss),
            nextFleetAdmins = emptyList(),
            currentSnapshots = mapOf(
                boss to UserMembershipSnapshot(
                    email = boss,
                    existsInFirestore = true,
                    isEnterpriseAdmin = true,
                    memberFleetIds = listOf("fleet_1", "fleet_2", "fleet_3"),
                    adminFleetIds = emptyList()
                )
            )
        )
        assertTrue(fourthForEnterprise is MembershipValidationResult.Valid)
        val plan = (fourthForEnterprise as MembershipValidationResult.Valid).plans.single()
        assertEquals(4, plan.nextMemberFleetIds.size)

        // Removing a member / leaving a fleet clears both member and admin lists
        val leave = FleetRepository.validateMembershipAssignments(
            fleetId = "fleet_1",
            previousMembers = listOf("lead@company.com"),
            previousFleetAdmins = listOf("lead@company.com"),
            nextMembers = emptyList(),
            nextFleetAdmins = emptyList(),
            currentSnapshots = mapOf(
                "lead@company.com" to UserMembershipSnapshot(
                    email = "lead@company.com",
                    existsInFirestore = true,
                    isEnterpriseAdmin = false,
                    memberFleetIds = listOf("fleet_1"),
                    adminFleetIds = listOf("fleet_1")
                )
            )
        )
        assertTrue(leave is MembershipValidationResult.Valid)
        val leavePlan = (leave as MembershipValidationResult.Valid).plans.single()
        assertTrue(leavePlan.nextMemberFleetIds.isEmpty())
        assertTrue(leavePlan.nextAdminFleetIds.isEmpty())
    }

    @Test
    fun usernameNormalizationAndValidation_matchesFirestoreRules() {
        assertEquals("Alex Rivera", UserProfileRepository.normalizeUsername("  Alex   Rivera  "))
        assertTrue(UserProfileRepository.isValidUsername("Alex Rivera"))
        assertTrue(UserProfileRepository.isValidUsername("driver_01.west-2"))
        assertTrue(UserProfileRepository.isValidUsername("abc"))
        assertTrue(UserProfileRepository.isValidUsername("a".repeat(30)))

        // Too short or too long
        assertFalse(UserProfileRepository.isValidUsername("ab"))
        assertFalse(UserProfileRepository.isValidUsername("   "))
        assertFalse(UserProfileRepository.isValidUsername("a".repeat(31)))

        // Disallowed characters or leading/trailing symbols
        assertFalse(UserProfileRepository.isValidUsername("bad!name"))
        assertFalse(UserProfileRepository.isValidUsername("user@domain"))
        assertFalse(UserProfileRepository.isValidUsername("-leading"))
        assertFalse(UserProfileRepository.isValidUsername("trailing."))
        assertFalse(UserProfileRepository.isValidUsername("_underscore_"))
    }
}



