package com.sakina.car

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sakina.car.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.LocalDateTime

class SakinaViewModel(app: Application) : AndroidViewModel(app) {

    val settings = AppSettings(app)

    private val _state = MutableStateFlow(VehicleState())
    val state: StateFlow<VehicleState> = _state.asStateFlow()

    private val _alert = MutableStateFlow<Alert?>(null)
    val alert: StateFlow<Alert?> = _alert.asStateFlow()

    val saher = com.sakina.car.data.SaherEngine(app, viewModelScope, { settings.flow.value }, { _state.value.speedKmh }) { t, m -> _alert.value = Alert(t, m, Severity.URGENT) }
    val weather = com.sakina.car.data.WeatherWatch(viewModelScope, { settings.flow.value },
        { saher.loc.value?.let { it.lat to it.lon } ?: Cities.byId(settings.flow.value.cityId).let { it.lat to it.lng } }) { t, m -> _alert.value = Alert(t, m, Severity.URGENT) }

    /** 0 = fine, 1 = belt icon blinks slowly, 2 = blinks fast (and the warning banner shows). */
    private val _beltPhase = MutableStateFlow(0)
    val beltPhase: StateFlow<Int> = _beltPhase.asStateFlow()

    private val _now = MutableStateFlow(LocalDateTime.now())
    val now: StateFlow<LocalDateTime> = _now.asStateFlow()

    private val _track = MutableStateFlow<MediaControl.Track?>(null)
    val track: StateFlow<MediaControl.Track?> = _track.asStateFlow()
    private val _bt = MutableStateFlow<String?>(null)
    val btName: StateFlow<String?> = _bt.asStateFlow()

    data class Trips(val a: Double, val b: Double, val odo: Double)
    private val _trips = MutableStateFlow(settings.flow.value.let { Trips(it.tripA.toDouble(), it.tripB.toDouble(), maxOf(it.odoKm, it.odoBase.toFloat()).toDouble()) })
    val trips: StateFlow<Trips> = _trips.asStateFlow()

    private val _mode = MutableStateFlow(DriveMode.entries[settings.flow.value.driveMode.coerceIn(0, 2)])
    val mode: StateFlow<DriveMode> = _mode.asStateFlow()
    /** Increases every time the driver presses Eco/Normal/Sport, so the UI can replay the transition. */
    private val _modeEvent = MutableStateFlow(0)
    val modeEvent: StateFlow<Int> = _modeEvent.asStateFlow()

    /** Settings stay locked while driving; "متوقفة؟" unlocks for 5 minutes once the car is stopped. */
    private val _unlockedUntil = MutableStateFlow(0L)
    val unlockedUntil: StateFlow<Long> = _unlockedUntil.asStateFlow()

    private var source: VehicleSource? = null
    private var sourceJob: Job? = null
    private val cooldowns = HashMap<String, Long>()
    private var unbeltedSince = 0L
    private var lastBeltSpeech = 0L
    private var lastDtcKey = ""

    var extendedPids: ExtendedPids? = null   // set by your car-specific implementation (see ExtendedPids.kt)

    init {
        val s0 = settings.flow.value
        checkReminders()
        restartSource()
        viewModelScope.launch {
            var lastKey = settingsKey(settings.flow.value)
            settings.flow.collect {
                val k = settingsKey(it)
                if (k != lastKey) { lastKey = k; restartSource() }
            }
        }
        viewModelScope.launch { while (true) { _now.value = LocalDateTime.now(); delay(1000) } }
        viewModelScope.launch { while (true) { _track.value = MediaControl.current(getApplication()); _bt.value = MediaControl.btName(getApplication()); delay(2000) } }
        viewModelScope.launch {
            var last = System.currentTimeMillis()
            while (true) {                                // trip distance by integrating speed
                delay(1000)
                val t = System.currentTimeMillis(); val dt = (t - last) / 3_600_000.0; last = t
                val d = _state.value.speedKmh * dt
                _trips.value = _trips.value.let { Trips(it.a + d, it.b + d, it.odo + d) }
                checkMaintenance()
                burnFuel(1.0)
            }
        }
        viewModelScope.launch { while (true) { delay(10_000); persistTrips(); if (!fuelReal && fuelEst >= 0 && kotlin.math.abs(settings.flow.value.fuelEst - fuelEst.toFloat()) > 0.2f) update { it.copy(fuelEst = fuelEst.toFloat()) } } }
    }

    // ---- fuel level: real PID when the car answers, otherwise an estimate from MAF / distance (tank size + last fill set in settings)
    private var fuelEst = -1.0
    private var fuelReal = false
    private fun withFuel(s: VehicleState): VehicleState {
        if (s.fuelPct != null) { fuelReal = true; fuelEst = s.fuelPct.toDouble(); return s }
        fuelReal = false
        if (fuelEst < 0) { val saved = settings.flow.value.fuelEst; if (saved >= 0f) fuelEst = saved.toDouble() }
        return if (fuelEst < 0) s else s.copy(fuelPct = fuelEst.toInt().coerceIn(0, 100), fuelEstimated = true)
    }
    private fun burnFuel(dtSec: Double) {
        if (fuelReal || fuelEst <= 0) return
        val s = _state.value
        val tank = settings.flow.value.tankL.coerceAtLeast(10)
        val litres = if (s.mafGs != null) (s.mafGs / 14.7 / 745.0) * dtSec               // air flow -> fuel (petrol)
                     else if (s.speedKmh > 0) s.speedKmh * dtSec / 3600.0 * 8.0 / 100.0 else 0.0   // fallback ~8 L/100km
        fuelEst = (fuelEst - litres / tank * 100.0).coerceAtLeast(0.0)
        _state.value = withFuel(s.copy(fuelPct = null))
    }
    /** Manual tyre pressure entry (psi) for cars that do not report it. index: 0 FL, 1 FR, 2 RL, 3 RR */
    fun setTire(i: Int, psi: Float) {
        val cur = settings.flow.value.tireManual.split(",").map { it.trim().toFloatOrNull() }.let { if (it.size == 4) it else List(4) { null } }.toMutableList()
        cur[i] = psi.coerceIn(0f, 80f)
        update { it.copy(tireManual = cur.joinToString(",") { x -> x?.toString() ?: "" }) }
    }
    /** The user says how full the tank is (e.g. 100 after filling up). */
    fun setFuel(pct: Int) {
        fuelEst = pct.toDouble().coerceIn(0.0, 100.0)
        update { it.copy(fuelEst = fuelEst.toFloat()) }
        _state.value = withFuel(_state.value.copy(fuelPct = if (fuelReal) _state.value.fuelPct else null))
    }

    private fun settingsKey(s: SettingsData) = "${s.demoMode}|${s.obdAddress}|${s.isHybrid}|${s.directConnect}"

    private fun restartSource() {
        source?.stop(); sourceJob?.cancel()
        val s = settings.flow.value
        val src: VehicleSource? = when {
            s.demoMode -> DemoSource(s.isHybrid)
            s.obdAddress.isNotBlank() -> Elm327Source(getApplication(), s.obdAddress, extendedPids, retry = s.directConnect)
            else -> null
        }
        source = src
        if (src == null) { _state.value = VehicleState(); return }
        src.start(viewModelScope)
        sourceJob = viewModelScope.launch { src.state.collect { val x = withFuel(it); _state.value = x; evaluate(x) } }
    }

    // ---------------- alert logic ----------------

    private fun cooled(key: String, ms: Long): Boolean {
        val t = System.currentTimeMillis()
        if (t - (cooldowns[key] ?: 0L) < ms) return false
        cooldowns[key] = t; return true
    }

    private fun raise(key: String, title: String, msg: String, sev: Severity = Severity.URGENT, every: Long = 60_000) {
        if (!cooled(key, every)) return
        _alert.value = Alert(title, msg, sev)
    }

    private fun persistTrips() {
        val t = _trips.value
        settings.update { it.copy(tripA = t.a.toFloat(), tripB = t.b.toFloat(), odoKm = t.odo.toFloat()) }
    }

    fun oilLeftKm(): Double { val c = settings.flow.value; return c.oilInterval - (_trips.value.odo - c.oilLastKm) }
    fun gearOilLeftKm(): Double { val c = settings.flow.value; return c.gearOilInterval - (_trips.value.odo - c.gearOilLastKm) }

    private fun checkMaintenance() {
        if (oilLeftKm() <= 0) raise("oilDue", "حان موعد غيار زيت المحرك", "وصلت إلى ${settings.flow.value.oilInterval} كم منذ آخر تغيير", Severity.NORMAL, every = 600_000)
        if (gearOilLeftKm() <= 0) raise("gearDue", "حان موعد غيار زيت القير", "وصلت إلى ${settings.flow.value.gearOilInterval} كم منذ آخر تغيير", Severity.NORMAL, every = 600_000)
    }

    fun resetTrip(which: Char) {
        _trips.value = _trips.value.let { if (which == 'A') it.copy(a = 0.0) else it.copy(b = 0.0) }
        persistTrips()
    }
    fun setOdometer(km: Int) {
        _trips.value = _trips.value.copy(odo = km.toDouble())
        persistTrips()
        settings.update { it.copy(odoBase = 0) }
    }
    /** Typed by the driver: Trip A / Trip B distance in km. */
    fun setTrip(which: Char, km: Double) {
        val v = km.coerceIn(0.0, 99999.0)
        _trips.value = _trips.value.let { if (which == 'A') it.copy(a = v) else it.copy(b = v) }
        persistTrips()
    }
    /** Typed by the driver: how many km are left until the engine-oil change. */
    fun setOilLeft(km: Int) {
        persistTrips()
        settings.update { it.copy(oilLastKm = (_trips.value.odo - (it.oilInterval - km)).toFloat()) }
    }
    /** Typed by the driver: how many km are left until the gear-oil change. */
    fun setGearOilLeft(km: Int) {
        persistTrips()
        settings.update { it.copy(gearOilLastKm = (_trips.value.odo - (it.gearOilInterval - km)).toFloat()) }
    }
    fun oilChanged() { persistTrips(); settings.update { it.copy(oilLastKm = _trips.value.odo.toFloat()) } }
    fun gearOilChanged() { persistTrips(); settings.update { it.copy(gearOilLastKm = _trips.value.odo.toFloat()) } }

    fun setMode(m: DriveMode) {
        if (m == _mode.value) return
        _mode.value = m; _modeEvent.value++
        settings.update { it.copy(driveMode = m.ordinal) }
    }

    // reminders: add / edit / delete (index based, list is kept in insertion order)
    fun addReminder(title: String, epochDay: Long) = settings.update { it.copy(reminders = it.reminders + Reminder(title, epochDay)) }
    fun editReminder(old: Reminder, title: String, epochDay: Long) =
        settings.update { c -> c.copy(reminders = c.reminders.map { if (it == old) Reminder(title, epochDay) else it }) }
    fun deleteReminder(r: Reminder) = settings.update { c -> c.copy(reminders = c.reminders - r) }

    // ---- sounds: travel dua when the car starts, bell when the speed reaches 120
    private var wasConnected = false
    private var wasRunning = false
    private var lastDuaAt = 0L
    private var duaDone = false
    private var offSince = 0L
    private var bellArmed = true

    private fun evaluateSounds(s: VehicleState, cfg: SettingsData) {
        val app = getApplication<Application>()
        val running = s.connected && s.rpm > 300
        val started = (s.connected && !wasConnected) || (running && !wasRunning)
        val now = System.currentTimeMillis()
        // the dua is said once when the car is started; stopping and moving again (or a dropped connection) never repeats it.
        // Only after the car stayed off for 30 minutes does the next start say it again.
        if (running) { if (offSince > 0 && now - offSince > 30 * 60_000) duaDone = false; offSince = 0 }
        else if (offSince == 0L) offSince = now
        if (started && cfg.duaOn && !duaDone) {
            duaDone = true
            lastDuaAt = now
            Sounds.dua(app)
        }
        wasConnected = s.connected
        if (!s.connected || s.rpm < 100) wasRunning = false else if (running) wasRunning = true

        if (s.connected && s.speedKmh >= 120) {
            if (bellArmed && cfg.bellOn) Sounds.bell(app)
            bellArmed = false
        } else if (s.speedKmh < 115) bellArmed = true
    }

    private fun evaluate(s: VehicleState) {
        val cfg = settings.flow.value
        evaluateSounds(s, cfg)
        if (!s.connected) return

        s.coolantC?.let { if (it >= cfg.maxCoolantC) raise("cool", "حرارة المحرك مرتفعة جدًا", "$it درجة. توقّف في مكان آمن وأطفئ المحرك") }
        s.oilC?.let { if (it >= cfg.maxOilC) raise("oil", "حرارة الزيت مرتفعة", "$it درجة. خفّف السرعة وتوقف عند أول فرصة") }
        s.batteryV?.let {
        }
        run {
            val names = listOf("الكفر الأمامي الأيسر", "الكفر الأمامي الأيمن", "الكفر الخلفي الأيسر", "الكفر الخلفي الأيمن")
            val tp: List<Float?>? = s.tiresPsi ?: cfg.tireManual.split(",").map { it.trim().toFloatOrNull() }.takeIf { it.size == 4 }
            tp?.forEachIndexed { i, v -> if (v != null && v > 0f && v < cfg.tireMinPsi) raise("tire$i", "ضغط ${names[i]} منخفض", "${"%.0f".format(v)} PSI، والحد الأدنى ${cfg.tireMinPsi}", Severity.URGENT, every = 600_000) }
        }
        s.fuelPct?.let { if (it <= cfg.lowFuelPct) raise("fuel", "الوقود قارب على الانتهاء", "المتبقي $it بالمئة", Severity.NORMAL, every = 300_000) }

        if (cfg.speedLimit > 0 && s.speedKmh > cfg.speedLimit)
            raise("speed", "تجاوزت السرعة المحددة", "الحد ${cfg.speedLimit} كم/س", Severity.NORMAL, every = 20_000)

        // check-engine light / new fault codes
        val key = s.dtcs.joinToString(",") { it.code } + s.milOn
        if (key != lastDtcKey) {
            lastDtcKey = key
            if (s.milOn && s.dtcs.isNotEmpty())
                raise("mil", "لمبة فحص المحرك اشتغلت", s.dtcs.first().titleAr, Severity.URGENT, every = 0)
        }

        evaluateSeatbelts(s)
    }

    private fun evaluateSeatbelts(s: VehicleState) {
        val seats = s.seats
        val unbelted = seats != null && s.speedKmh > 5 && seats.values.any { it.occupied && !it.belted }
        val t = System.currentTimeMillis()
        if (!unbelted) { unbeltedSince = 0L; _beltPhase.value = 0; return }
        if (unbeltedSince == 0L) unbeltedSince = t
        val elapsed = t - unbeltedSince
        _beltPhase.value = if (elapsed < 6_000) 1 else 2           // slow blink, then fast blink
        if (elapsed >= 6_000 && t - lastBeltSpeech > 60_000) {
            lastBeltSpeech = t
            _alert.value = Alert("ربط حزام الأمان", "أنت تقود ${settings.flow.value.carName} دون ربط حزام الأمان. لسلامتك الرجاء ربط الحزام واتباع قوانين المرور", Severity.URGENT)
        }
    }

    private fun checkReminders() {
        val today = LocalDate.now().toEpochDay()
        val soon = settings.flow.value.reminders.filter { it.epochDay - today in 0..7 }
        if (soon.isNotEmpty()) {
            val r = soon.minBy { it.epochDay }
            val d = r.epochDay - today
            _alert.value = Alert("تذكير: ${r.title}", if (d == 0L) "ينتهي اليوم" else "باقي $d أيام", Severity.NORMAL)
        }
    }

    // ---------------- actions ----------------

    fun dismissAlert() { _alert.value = null }

    fun tryUnlockSettings(): Boolean {
        val parked = _state.value.speedKmh == 0
        if (parked) _unlockedUntil.value = System.currentTimeMillis() + 5 * 60_000
        return parked
    }

    fun isUnlocked(): Boolean = _state.value.speedKmh == 0

    /** "اتصل الآن": starts a fresh connection attempt to the saved OBD part. */
    fun reconnectNow() = restartSource()

    fun rescan() { viewModelScope.launch { source?.rescanFaults() } }
    fun clearFaults() { viewModelScope.launch { source?.clearFaults() } }

    fun update(block: (SettingsData) -> SettingsData) = settings.update(block)

    fun nextPrayer(cityId: String) = PrayerCalc.next(Cities.byId(cityId), _now.value)

    override fun onCleared() { persistTrips(); source?.stop() }
}
