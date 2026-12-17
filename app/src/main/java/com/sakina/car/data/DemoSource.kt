package com.sakina.car.data

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Simulated car so you can see every feature (gauges, cruise, lane, seatbelt warning, hybrid, faults)
 * without an OBD adapter. Switch it off in Settings once a real adapter is selected.
 */
class DemoSource(private val hybrid: Boolean) : VehicleSource {
    /** Faults can be toggled from the test menu in the demo build. */
    private val _state = MutableStateFlow(VehicleState(connected = true))
    override val state: StateFlow<VehicleState> = _state.asStateFlow()
    private var job: Job? = null
    private var faults = listOf(DtcDescriptions.describe("P0420"))
    private var tick = 0L

    override fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch(Dispatchers.Default) {
            var speed = 0.0
            while (isActive) {
                tick++
                val t = tick / 20.0
                // drive profile: 0 -> accelerate -> cruise -> slow -> stop, repeating every ~80 s
                val phase = (t % 80)
                val target = when {
                    phase < 6 -> 0.0
                    phase < 25 -> 110.0
                    phase < 55 -> 92.0
                    phase < 70 -> 45.0
                    else -> 0.0
                }
                speed += (target - speed) * 0.03
                if (speed < 0.5 && target == 0.0) speed = 0.0
                val v = speed.toInt()
                val gearNum = when { v < 1 -> 1; v < 25 -> 1; v < 45 -> 2; v < 65 -> 3; v < 90 -> 4; v < 110 -> 5; else -> 6 }
                val cruiseOn = phase in 30.0..55.0
                val moving = v > 3
                val beltFrontPassenger = (t % 80) > 40          // passenger buckles up mid-trip
                _state.value = _state.value.copy(
                    connected = true,
                    speedKmh = v,
                    rpm = if (v < 1) 750 else (900 + v * 18 + (sin(t) * 60).toInt()),
                    coolantC = 89 + (sin(t / 7) * 2).toInt(),
                    oilC = 96 + (sin(t / 9) * 2).toInt(),
                    intakeC = 38, ambientC = 31,
                    gearOilC = (62 + min(26.0, speed * 0.22)).toInt(),
                    mafGs = if (v < 1) 3.2 else 4 + v * 0.16, timingDeg = 12 + sin(t * 1.3) * 4,
                    stftPct = sin(t * 0.8) * 3, ltftPct = 1.5, baroKpa = 101, fuelRailKpa = 350, o2V = 0.45 + sin(t * 3) * 0.35,
                    batteryV = 14.1 + sin(t / 5) * 0.05,
                    ecuV = 14.0,
                    fuelPct = 64, loadPct = min(95, 20 + v / 2), throttlePct = min(100, 10 + v / 3),
                    mapKpa = if (v < 1) 35 else max(30, min(180, 40 + v + (sin(t * 2) * 6).toInt())),
                    runtimeMin = (tick / 1200).toInt(),
                    vin = "DEMO0000000000000",
                    milOn = faults.isNotEmpty(),
                    dtcs = faults,
                    gear = if (v == 0 && phase < 3) Gear.P else Gear.D,
                    gearNumber = gearNum,
                    driveMode = if (v > 100) "رياضي" else "عادي",
                    cruise = CruiseInfo(cruiseOn, if (cruiseOn) 92 else null, adaptive = true),
                    lane = LaneInfo(enabled = true, warning = false),
                    seats = mapOf(
                        Seat.DRIVER to SeatInfo(true, true),
                        Seat.FRONT to SeatInfo(true, beltFrontPassenger),
                        Seat.REAR_R to SeatInfo(false, false),
                        Seat.REAR_M to SeatInfo(false, false),
                        Seat.REAR_L to SeatInfo(true, true)
                    ),
                    hybrid = if (hybrid) HybridInfo(
                        socPct = 62, evMode = v in 1..40, powerKw = if (v in 1..40) 6.0 else if (v > 100) 28.0 else -4.0,
                        hvVoltage = 201.6, hvTempC = 34, engineRunning = v > 40
                    ) else null
                )
                delay(50)
            }
        }
    }

    override fun stop() { job?.cancel() }
    override suspend fun rescanFaults() {}
    override suspend fun clearFaults() { faults = emptyList() }
}
