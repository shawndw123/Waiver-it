package com.example.data

data class SampleWaiverSpec(
    val id: String,
    val category: WaiverCategory,
    val areaLocation: String,
    val description: String
)

data class SampleVehicleSpec(
    val id: String,
    val registrationNumber: String,
    val serialNumber: String,
    val make: String,
    val model: String,
    val year: Int,
    val waivers: List<SampleWaiverSpec>
) {
    val qrCode: String
        get() = FleetRepository.defaultQrCodeForRegistration(registrationNumber)
}

data class SampleFleetSpec(
    val id: String,
    val name: String,
    val passcode: String,
    val assignToSeederEmail: Boolean,
    val vehicles: List<SampleVehicleSpec>
)

/**
 * Starter dataset containing 3 enterprise fleets, 3 vehicles per fleet, and 1–2 non-safety waiver
 * items per vehicle. Uses deterministic document IDs so seeding is idempotent across app updates.
 */
object SampleFleetCatalog {

    val fleets: List<SampleFleetSpec> = listOf(
        SampleFleetSpec(
            id = "sample_fleet_north",
            name = "North Region Logistics",
            passcode = "north123",
            assignToSeederEmail = true,
            vehicles = listOf(
                SampleVehicleSpec(
                    id = "sample_veh_nr4821",
                    registrationNumber = "NR-4821",
                    serialNumber = "1FTBW2CM5RKA48210",
                    make = "Ford",
                    model = "Transit 250",
                    year = 2024,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_nr4821_1",
                            category = WaiverCategory.PAINT_SCUFF,
                            areaLocation = "Rear right bumper",
                            description = "3-inch surface scuff along lower plastic bumper lip from loading dock apron."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_nr4821_2",
                            category = WaiverCategory.INTERIOR_WEAR,
                            areaLocation = "Driver armrest",
                            description = "Minor fabric fraying on outer seam; cushion and latch fully intact."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_nr5104",
                    registrationNumber = "NR-5104",
                    serialNumber = "W1Y4EBHY8PT510422",
                    make = "Freightliner",
                    model = "Sprinter 2500",
                    year = 2023,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_nr5104_1",
                            category = WaiverCategory.MINOR_DENT,
                            areaLocation = "Sliding cargo door",
                            description = "Shallow quarter-sized dent below handle; door track and lock operate normally."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_nr6092",
                    registrationNumber = "NR-6092",
                    serialNumber = "3C6MRVJG4SE609218",
                    make = "Ram",
                    model = "ProMaster 3500",
                    year = 2025,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_nr6092_1",
                            category = WaiverCategory.TRIM_DECAL,
                            areaLocation = "Left cargo side panel",
                            description = "Peeling corner on fleet vinyl decal stripe."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_nr6092_2",
                            category = WaiverCategory.GLASS_CHIP,
                            areaLocation = "Passenger lower windshield corner",
                            description = "Pinhead surface pit outside wiper sweep and driver sightline; sealed."
                        )
                    )
                )
            )
        ),
        SampleFleetSpec(
            id = "sample_fleet_metro",
            name = "Metro Express Delivery",
            passcode = "metro123",
            assignToSeederEmail = true,
            vehicles = listOf(
                SampleVehicleSpec(
                    id = "sample_veh_me2044",
                    registrationNumber = "ME-2044",
                    serialNumber = "JALC4W160R7204411",
                    make = "Isuzu",
                    model = "NPR-HD",
                    year = 2024,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_me2044_1",
                            category = WaiverCategory.PAINT_SCUFF,
                            areaLocation = "Passenger cab step",
                            description = "Boot scuffing and minor clear-coat wear on outer step edge."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_me2044_2",
                            category = WaiverCategory.MINOR_DENT,
                            areaLocation = "Box body upper left rail",
                            description = "Small cosmetic crease from low tree branch; weather seal intact."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_me3178",
                    registrationNumber = "ME-3178",
                    serialNumber = "1FTBW9CK2PKA31784",
                    make = "Ford",
                    model = "E-Transit",
                    year = 2023,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_me3178_1",
                            category = WaiverCategory.INTERIOR_WEAR,
                            areaLocation = "Cargo bulkhead mat",
                            description = "Scuffed rubber floor mat near side entry threshold."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_me4490",
                    registrationNumber = "ME-4490",
                    serialNumber = "2G56M2R38S9449012",
                    make = "Chevrolet",
                    model = "BrightDrop 400",
                    year = 2025,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_me4490_1",
                            category = WaiverCategory.TRIM_DECAL,
                            areaLocation = "Rear roll-up door",
                            description = "Faded unit number sticker on lower right panel."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_me4490_2",
                            category = WaiverCategory.OTHER,
                            areaLocation = "Front grille surround",
                            description = "Light discoloration on matte black lower fascia trim."
                        )
                    )
                )
            )
        ),
        SampleFleetSpec(
            id = "sample_fleet_pacific",
            name = "Pacific Heavy Haul",
            passcode = "pacific123",
            assignToSeederEmail = false,
            vehicles = listOf(
                SampleVehicleSpec(
                    id = "sample_veh_ph7710",
                    registrationNumber = "PH-7710",
                    serialNumber = "1XKYDP9X2RJ771035",
                    make = "Kenworth",
                    model = "T680",
                    year = 2024,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_ph7710_1",
                            category = WaiverCategory.PAINT_SCUFF,
                            areaLocation = "Driver sleeper fairing",
                            description = "Light horizontal rub mark on lower fiberglass skirt."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_ph7710_2",
                            category = WaiverCategory.TRIM_DECAL,
                            areaLocation = "Right fuel tank strap",
                            description = "Minor chrome finish flaking on decorative cover band."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_ph8342",
                    registrationNumber = "PH-8342",
                    serialNumber = "4V4NC9EH7PN834291",
                    make = "Volvo",
                    model = "VNL 760",
                    year = 2023,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_ph8342_1",
                            category = WaiverCategory.MINOR_DENT,
                            areaLocation = "Passenger hood fender edge",
                            description = "Dime-sized cosmetic ding near mudflap bracket."
                        )
                    )
                ),
                SampleVehicleSpec(
                    id = "sample_veh_ph9125",
                    registrationNumber = "PH-9125",
                    serialNumber = "1XPBD49X0SD912564",
                    make = "Peterbilt",
                    model = "579",
                    year = 2025,
                    waivers = listOf(
                        SampleWaiverSpec(
                            id = "sample_waiver_ph9125_1",
                            category = WaiverCategory.GLASS_CHIP,
                            areaLocation = "Passenger sleeper side window",
                            description = "Tiny outer bezel chip on fixed sleeper glass; no crack propagation."
                        ),
                        SampleWaiverSpec(
                            id = "sample_waiver_ph9125_2",
                            category = WaiverCategory.INTERIOR_WEAR,
                            areaLocation = "Center console tray",
                            description = "Light surface scratches on cupholder trim insert."
                        )
                    )
                )
            )
        )
    )
}
