package com.sakina.car.data

enum class Seat(val ar: String) {
    DRIVER("السائق"), FRONT("الراكب"), REAR_R("خلف يمين"), REAR_M("خلف وسط"), REAR_L("خلف يسار")
}

enum class Gear(val label: String) { P("P"), R("R"), N("N"), D("D"), S("S"), B("B") }

enum class Severity(val ar: String) { INFO("معلومة"), NORMAL("غير عاجل"), URGENT("عاجل") }

data class SeatInfo(val occupied: Boolean, val belted: Boolean)

/** Cruise control: active + the speed the driver set. */
data class CruiseInfo(val active: Boolean, val setSpeed: Int?, val adaptive: Boolean = false)

/** Lane departure / lane keep system. */
data class LaneInfo(val enabled: Boolean, val warning: Boolean = false)

data class HybridInfo(
    val socPct: Int,
    val evMode: Boolean,
    val powerKw: Double,        // negative = regen
    val hvVoltage: Double?,
    val hvTempC: Int?,
    val engineRunning: Boolean
)

data class Dtc(val code: String, val titleAr: String, val severity: Severity)

/** Which warning light a fault belongs to on the home screen. */
enum class FaultSystem(val ar: String) {
    ENGINE("المحرك"), ABS("فرامل ABS"), AIRBAG("الوسائد الهوائية"), TRANSMISSION("ناقل الحركة (القير)"),
    OIL("ضغط الزيت"), BATTERY("الشحن والبطارية"), NETWORK("شبكة الاتصال"), OTHER("السيارة")
}

val Dtc.system: FaultSystem
    get() = when {
        code.startsWith("C") -> FaultSystem.ABS
        code.startsWith("B") -> FaultSystem.AIRBAG
        code.startsWith("U") -> FaultSystem.NETWORK
        code.length >= 4 && code.startsWith("P07") -> FaultSystem.TRANSMISSION
        code.startsWith("P052") -> FaultSystem.OIL
        code.startsWith("P056") -> FaultSystem.BATTERY
        code.startsWith("P") -> FaultSystem.ENGINE
        else -> FaultSystem.OTHER
    }

/** Eco / Normal / Sport selected inside the app (changes the theme + plays a transition). */
enum class DriveMode(val label: String, val ar: String) { ECO("ECO", "اقتصادي"), NORMAL("NORMAL", "عادي"), SPORT("SPORT", "رياضي") }

/**
 * Everything the app knows about the car. Anything the car/adapter does not report stays null
 * and the UI simply hides it.
 */
data class VehicleState(
    val connected: Boolean = false,
    val speedKmh: Int = 0,
    val rpm: Int = 0,
    val coolantC: Int? = null,
    val oilC: Int? = null,
    val intakeC: Int? = null,
    val ambientC: Int? = null,
    val batteryV: Double? = null,
    val ecuV: Double? = null,
    val fuelPct: Int? = null,
    val fuelEstimated: Boolean = false,   // true when the car has no fuel-level PID and the app estimates it
    val loadPct: Int? = null,
    val throttlePct: Int? = null,
    val mapKpa: Int? = null,              // intake manifold pressure ("air pressure")
    val gearOilC: Int? = null,            // transmission oil temperature (manufacturer specific, see ExtendedPids)
    val mafGs: Double? = null,
    val timingDeg: Double? = null,
    val stftPct: Double? = null,
    val ltftPct: Double? = null,
    val baroKpa: Int? = null,
    val fuelRailKpa: Int? = null,
    val o2V: Double? = null,
    val runtimeMin: Int? = null,
    val vin: String? = null,
    val milOn: Boolean = false,
    val dtcs: List<Dtc> = emptyList(),
    // Extended data (modern cars; needs manufacturer specific PIDs, see ExtendedPids.kt)
    val gear: Gear? = null,
    val gearNumber: Int? = null,
    val driveMode: String? = null,        // عادي / اقتصادي / رياضي ...
    val cruise: CruiseInfo? = null,
    val lane: LaneInfo? = null,
    val seats: Map<Seat, SeatInfo>? = null,
    val hybrid: HybridInfo? = null,
    val tiresPsi: List<Float?>? = null    // front-left, front-right, rear-left, rear-right (psi), when the car reports them
)

fun Int.superscript(): String {
    val map = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹')
    return toString().map { map[it] ?: it }.joinToString("")
}

fun VehicleState.gearText(): String? {
    val g = gear ?: return null
    val n = gearNumber
    return if (n != null && (g == Gear.D || g == Gear.S)) g.label + n.superscript() else g.label
}

data class Destination(val label: String, val address: String, val kind: String = "place")

data class Reminder(val title: String, val epochDay: Long)

data class Alert(val title: String, val message: String, val severity: Severity = Severity.URGENT)
