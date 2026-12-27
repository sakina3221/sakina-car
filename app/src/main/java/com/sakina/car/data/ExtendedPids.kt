package com.sakina.car.data

/**
 * Standard OBD-II (the same for every car) does NOT include: gear, cruise control, lane assist,
 * seatbelts, drive mode, hybrid battery... Each manufacturer exposes those through its own
 * proprietary requests on the CAN bus, and they differ per model and year.
 *
 * This file is the plug-in point. Implement [ExtendedPids] for your car (e.g. Toyota Camry 2025),
 * return an [ExtendedData] with whatever you decoded, and the whole UI (gear D⁴, cruise badge, lane icon,
 * seatbelt warnings, hybrid card) lights up automatically. Fields left null stay hidden.
 *
 * `send` sends a raw ELM327 command (e.g. "ATSH7E0" then "2101") and returns the response lines.
 */
interface ExtendedPids {
    /** Called once after the adapter is connected (set headers, open diagnostic session...). */
    fun init(send: (String) -> List<String>) {}

    /** Called every cycle; return null when nothing new. Keep it fast. */
    fun read(send: (String) -> List<String>): ExtendedData?
}

data class ExtendedData(
    val gear: Gear? = null,
    val gearNumber: Int? = null,
    val driveMode: String? = null,
    val cruise: CruiseInfo? = null,
    val lane: LaneInfo? = null,
    val seats: Map<Seat, SeatInfo>? = null,
    val hybrid: HybridInfo? = null,
    val oilC: Int? = null,
    val gearOilC: Int? = null,
    val fuelPct: Int? = null,
    val tiresPsi: List<Float?>? = null
) {
    fun applyTo(s: VehicleState) = s.copy(
        gear = gear ?: s.gear, gearNumber = gearNumber ?: s.gearNumber, driveMode = driveMode ?: s.driveMode,
        cruise = cruise ?: s.cruise, lane = lane ?: s.lane, seats = seats ?: s.seats, hybrid = hybrid ?: s.hybrid,
        oilC = oilC ?: s.oilC, gearOilC = gearOilC ?: s.gearOilC, fuelPct = fuelPct ?: s.fuelPct, tiresPsi = tiresPsi ?: s.tiresPsi
    )
}
