package com.sakina.car.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsData(
    val themeIndex: Int = 0,
    val carName: String = "تويوتا كامري 2025",
    val speedLimit: Int = 0,                 // 0 = off
    val autoStart: Boolean = false,
    val demoMode: Boolean = true,            // simulated data until an OBD adapter is chosen
    val obdAddress: String = "",
    val obdName: String = "",
    val directConnect: Boolean = true,      // keep trying to connect to the saved OBD part by itself
    val gaugeStyle: Int = 14,               // 0 classic, 1 neon, 2 sport, 3..12 extra styles
    val homeStyle: Int = 0,                 // 0..5 layouts, 6 = خريطتي (real map)
    val duaOn: Boolean = false,             // play the travel dua when the car starts
    val bellOn: Boolean = false,            // bell sound when the speed reaches 120
    val cityId: String = "riyadh",
    val navApp: String = "google",           // google | waze
    val cameraPackage: String = "",          // package of the 360 camera app / viewer
    val photoUri: String = "",
    val homeLabel: String = "البيت", val homeAddr: String = "",
    val workLabel: String = "العمل", val workAddr: String = "",
    val reminders: List<Reminder> = emptyList(),
    val odoBase: Int = 0,
    val isHybrid: Boolean = false,
    val maxCoolantC: Int = 105,
    val maxOilC: Int = 130,
    val lowBatteryV: Double = 11.8,
    val lowFuelPct: Int = 12,
    val tireMinPsi: Int = 30, val tireBar: Boolean = false, val tireManual: String = "",
    val tankL: Int = 60, val fuelEst: Float = -1f,   // fuel estimate for cars that do not report the tank level
    // trips + maintenance (distances in km)
    val tripA: Float = 0f, val tripB: Float = 0f, val odoKm: Float = 0f,
    val oilInterval: Int = 4800, val oilLastKm: Float = 0f,
    val gearOilInterval: Int = 40000, val gearOilLastKm: Float = 0f,
    val driveMode: Int = 1,                 // 0 eco, 1 normal, 2 sport
    val carplayPackage: String = "",        // app opened by the "كار بلاي" button
    val saherOn: Boolean = true,            // Saher camera alerts
    val saherDist: Int = 500,               // alert distance in meters
    val saherUrl: String = "",              // optional trusted data source (JSON / CSV)
    val saherSound: Boolean = true,         // play the Saher warning voice
    val homeTheme: Int = 0,                 // 0 = classic home (with أنماط), 1..4 = full alternative home designs
    val weatherOn: Boolean = true,          // weather warnings (rain, dust/fog, wind)
    val voiceAlways: Boolean = true,        // hands-free assistant (say "سكينة")
    val brand: String = "",                 // start-up logo: Brand.en, "custom" or empty (none)
    val splashOn: Boolean = true,
    val plateOn: Boolean = false,
    val plateShape: Int = 0,
    val plateLetters: String = "",
    val plateDigits: String = "",
    val uiV2: Boolean = false,                // new side-rail interface
    val parkSpot: String = "",               // "lat,lng,timeMillis" of the saved parking spot
    val dynBg: Boolean = true,               // home background follows time of day + weather
    val tripBg: Int = 0,
    val tripDim: Int = 1
)

class AppSettings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("sakina", Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(load())
    val flow: StateFlow<SettingsData> = _flow.asStateFlow()

    fun update(block: (SettingsData) -> SettingsData) {
        val n = block(_flow.value)
        _flow.value = n
        save(n)
    }

    private fun load(): SettingsData {
        val d = SettingsData()
        return SettingsData(
            themeIndex = sp.getInt("theme", d.themeIndex),
            carName = sp.getString("carName", d.carName) ?: d.carName,
            speedLimit = sp.getInt("speedLimit", d.speedLimit),
            autoStart = sp.getBoolean("autoStart", d.autoStart),
            demoMode = sp.getBoolean("demo", d.demoMode),
            obdAddress = sp.getString("obd", "") ?: "",
            obdName = sp.getString("obdName", "") ?: "",
            directConnect = sp.getBoolean("direct", d.directConnect),
            gaugeStyle = sp.getInt("gStyle2", d.gaugeStyle),
            homeStyle = sp.getInt("homeStyle", d.homeStyle),
            duaOn = sp.getBoolean("duaOn", d.duaOn),
            bellOn = sp.getBoolean("bellOn", d.bellOn),
            cityId = sp.getString("city", d.cityId) ?: d.cityId,
            navApp = sp.getString("navApp", d.navApp) ?: d.navApp,
            cameraPackage = sp.getString("camPkg", "") ?: "",
            photoUri = sp.getString("photo", "") ?: "",
            homeLabel = sp.getString("homeL", d.homeLabel) ?: d.homeLabel,
            homeAddr = sp.getString("homeA", "") ?: "",
            workLabel = sp.getString("workL", d.workLabel) ?: d.workLabel,
            workAddr = sp.getString("workA", "") ?: "",
            reminders = decodeReminders(sp.getString("reminders", "") ?: ""),
            odoBase = sp.getInt("odoBase", 0),
            isHybrid = sp.getBoolean("hybrid", false),
            maxCoolantC = sp.getInt("maxCool", d.maxCoolantC),
            maxOilC = sp.getInt("maxOil", d.maxOilC),
            lowBatteryV = sp.getFloat("lowBat", d.lowBatteryV.toFloat()).toDouble(),
            lowFuelPct = sp.getInt("lowFuel", d.lowFuelPct), tankL = sp.getInt("tankL", d.tankL), tireMinPsi = sp.getInt("tireMin", d.tireMinPsi), tireBar = sp.getBoolean("tireBar", d.tireBar), tireManual = sp.getString("tireMan", "") ?: "", fuelEst = sp.getFloat("fuelEst", d.fuelEst),
            tripA = sp.getFloat("tripA", 0f), tripB = sp.getFloat("tripB", 0f), odoKm = sp.getFloat("odoKm", 0f),
            oilInterval = sp.getInt("oilInt", d.oilInterval), oilLastKm = sp.getFloat("oilLast", 0f),
            gearOilInterval = sp.getInt("gearInt", d.gearOilInterval), gearOilLastKm = sp.getFloat("gearLast", 0f),
            driveMode = sp.getInt("driveMode", 1),
            carplayPackage = sp.getString("cpPkg", "") ?: "",
            saherOn = sp.getBoolean("saherOn", d.saherOn), saherDist = sp.getInt("saherDist", d.saherDist), saherUrl = sp.getString("saherUrl", "") ?: "", saherSound = sp.getBoolean("saherSound", d.saherSound),
            homeTheme = sp.getInt("homeTheme", 0), weatherOn = sp.getBoolean("weatherOn", true),
            voiceAlways = sp.getBoolean("voiceAlways", true), brand = sp.getString("brand", "") ?: "", splashOn = sp.getBoolean("splashOn", true),
            plateOn = sp.getBoolean("plateOn", false), plateShape = sp.getInt("plateShape", 0), plateLetters = sp.getString("plateL", "") ?: "", plateDigits = sp.getString("plateD", "") ?: "",
            uiV2 = sp.getBoolean("uiV2", false), parkSpot = sp.getString("parkSpot", "") ?: "",
            dynBg = sp.getBoolean("dynBg", true), tripBg = sp.getInt("tripBg", 0), tripDim = sp.getInt("tripDim", 1)
        )
    }

    private fun save(s: SettingsData) {
        sp.edit()
            .putInt("theme", s.themeIndex).putString("carName", s.carName).putInt("speedLimit", s.speedLimit)
            .putBoolean("autoStart", s.autoStart).putBoolean("demo", s.demoMode)
            .putString("obd", s.obdAddress).putString("obdName", s.obdName).putBoolean("direct", s.directConnect).putInt("gStyle2", s.gaugeStyle).putInt("homeStyle", s.homeStyle).putBoolean("duaOn", s.duaOn).putBoolean("bellOn", s.bellOn).putString("city", s.cityId).putString("navApp", s.navApp)
            .putString("camPkg", s.cameraPackage).putString("photo", s.photoUri)
            .putString("homeL", s.homeLabel).putString("homeA", s.homeAddr)
            .putString("workL", s.workLabel).putString("workA", s.workAddr)
            .putString("reminders", encodeReminders(s.reminders))
            .putInt("odoBase", s.odoBase).putBoolean("hybrid", s.isHybrid)
            .putInt("maxCool", s.maxCoolantC).putInt("maxOil", s.maxOilC)
            .putFloat("lowBat", s.lowBatteryV.toFloat()).putInt("lowFuel", s.lowFuelPct).putInt("tankL", s.tankL).putInt("tireMin", s.tireMinPsi).putBoolean("tireBar", s.tireBar).putString("tireMan", s.tireManual).putFloat("fuelEst", s.fuelEst)
            .putFloat("tripA", s.tripA).putFloat("tripB", s.tripB).putFloat("odoKm", s.odoKm)
            .putInt("oilInt", s.oilInterval).putFloat("oilLast", s.oilLastKm)
            .putInt("gearInt", s.gearOilInterval).putFloat("gearLast", s.gearOilLastKm)
            .putInt("driveMode", s.driveMode)
            .putString("cpPkg", s.carplayPackage).putBoolean("saherOn", s.saherOn).putInt("saherDist", s.saherDist).putString("saherUrl", s.saherUrl).putBoolean("saherSound", s.saherSound).putInt("homeTheme", s.homeTheme).putBoolean("weatherOn", s.weatherOn).putBoolean("voiceAlways", s.voiceAlways).putString("brand", s.brand).putBoolean("splashOn", s.splashOn).putBoolean("plateOn", s.plateOn).putInt("plateShape", s.plateShape).putString("plateL", s.plateLetters).putString("plateD", s.plateDigits).putBoolean("uiV2", s.uiV2).putString("parkSpot", s.parkSpot).putBoolean("dynBg", s.dynBg).putInt("tripBg", s.tripBg).putInt("tripDim", s.tripDim)
            .apply()
    }

    private fun encodeReminders(l: List<Reminder>) =
        l.joinToString("\u0002") { it.title.replace("\u0001", " ").replace("\u0002", " ") + "\u0001" + it.epochDay }

    private fun decodeReminders(s: String): List<Reminder> =
        if (s.isBlank()) emptyList() else s.split("\u0002").mapNotNull {
            val p = it.split("\u0001")
            val day = p.getOrNull(1)?.toLongOrNull()
            if (p.size == 2 && day != null) Reminder(p[0], day) else null
        }
}
