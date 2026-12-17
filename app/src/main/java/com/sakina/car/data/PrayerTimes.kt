package com.sakina.car.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import kotlin.math.*

enum class Prayer(val ar: String) {
    FAJR("الفجر"), SUNRISE("الشروق"), DHUHR("الظهر"), ASR("العصر"), MAGHRIB("المغرب"), ISHA("العشاء")
}

/** Calculation method: sun angle for Fajr, and either an angle or fixed minutes after Maghrib for Isha. */
enum class Method(val fajr: Double, val isha: Double, val ishaMinutes: Int = 0) {
    UMM_AL_QURA(18.5, 0.0, 90),   // السعودية — أم القرى (120 دقيقة في رمضان)
    QATAR(18.0, 0.0, 90),
    KUWAIT(18.0, 17.5),
    GULF(18.2, 18.2),             // الإمارات
    EGYPT(19.5, 17.5),
    MWL(18.0, 17.0),              // رابطة العالم الإسلامي
    KARACHI(18.0, 18.0),
    ISNA(15.0, 15.0)
}

data class City(
    val id: String, val nameAr: String, val country: String,
    val lat: Double, val lng: Double, val zone: String, val method: Method
)

object PrayerCalc {

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fixAngle(a: Double) = (a % 360.0).let { if (it < 0) it + 360 else it }
    private fun fixHour(a: Double) = (a % 24.0).let { if (it < 0) it + 24 else it }

    private fun julian(y: Int, m: Int, d: Int): Double {
        var year = y; var month = m
        if (month <= 2) { year -= 1; month += 12 }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + d + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        return decl to eqt
    }

    /** Returns times as fractional local hours (0..24). */
    fun times(date: LocalDate, city: City, isRamadan: Boolean): Map<Prayer, Double> {
        val zone = ZoneId.of(city.zone)
        val tz = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - city.lng / (15.0 * 24.0)
        val m = city.method
        val lat = city.lat

        fun mid(t: Double): Double {
            val (_, eqt) = sunPosition(jd + t)
            return fixHour(12 - eqt)
        }
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val (decl, _) = sunPosition(jd + t)
            val x = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
            val h = deg(acos(x.coerceIn(-1.0, 1.0))) / 15.0
            return mid(t) + if (ccw) -h else h
        }
        fun asrTime(factor: Double, t: Double): Double {
            val (decl, _) = sunPosition(jd + t)
            val angle = -deg(atan(1.0 / (factor + tan(rad(abs(lat - decl))))))
            return angleTime(angle, t, false)
        }

        val adjust = tz - city.lng / 15.0
        val fajr = angleTime(m.fajr, 5 / 24.0, true) + adjust
        val sunrise = angleTime(0.833, 6 / 24.0, true) + adjust
        val dhuhr = mid(12 / 24.0) + adjust + 1.0 / 60.0   // +1 min safety
        val asr = asrTime(1.0, 13 / 24.0) + adjust
        val sunset = angleTime(0.833, 18 / 24.0, false) + adjust
        val maghrib = sunset + (if (m == Method.UMM_AL_QURA || m == Method.QATAR) 0.0 else 1.0 / 60.0)
        val isha = if (m.ishaMinutes > 0) {
            val mins = if (m == Method.UMM_AL_QURA && isRamadan) 120 else m.ishaMinutes
            maghrib + mins / 60.0
        } else angleTime(m.isha, 18 / 24.0, false) + adjust

        return mapOf(
            Prayer.FAJR to fixHour(fajr), Prayer.SUNRISE to fixHour(sunrise), Prayer.DHUHR to fixHour(dhuhr),
            Prayer.ASR to fixHour(asr), Prayer.MAGHRIB to fixHour(maghrib), Prayer.ISHA to fixHour(isha)
        )
    }

    data class Next(val prayer: Prayer, val timeHours: Double, val minutesLeft: Int)

    fun next(city: City, now: LocalDateTime = LocalDateTime.now()): Next {
        val today = now.toLocalDate()
        val t = times(today, city, isRamadan(today))
        val nowH = now.hour + now.minute / 60.0 + now.second / 3600.0
        val order = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        for (p in order) {
            val v = t.getValue(p)
            if (v > nowH) return Next(p, v, ceil((v - nowH) * 60).toInt())
        }
        val tomorrow = today.plusDays(1)
        val t2 = times(tomorrow, city, isRamadan(tomorrow))
        val v = t2.getValue(Prayer.FAJR)
        return Next(Prayer.FAJR, v, ceil((v + 24 - nowH) * 60).toInt())
    }

    fun isRamadan(d: LocalDate): Boolean = try { HijrahDate.from(d).get(java.time.temporal.ChronoField.MONTH_OF_YEAR) == 9 } catch (e: Exception) { false }

    fun formatTime(hours: Double, use12: Boolean = true): String {
        val totalMin = (hours * 60).roundToInt()
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        return if (use12) {
            val hh = if (h % 12 == 0) 12 else h % 12
            "%d:%02d".format(hh, m)
        } else "%02d:%02d".format(h, m)
    }

    fun amPm(hours: Double): String = if (((hours * 60).roundToInt() / 60) % 24 < 12) "ص" else "م"

    private val hijriMonths = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    fun hijri(d: LocalDate = LocalDate.now()): String = try {
        val h = HijrahChronology.INSTANCE.date(d)
        val day = h.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
        val mon = h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
        val yr = h.get(java.time.temporal.ChronoField.YEAR)
        "$day ${hijriMonths[mon - 1]} $yr هـ"
    } catch (e: Exception) { "" }

    val weekdays = mapOf(
        java.time.DayOfWeek.SATURDAY to "السبت", java.time.DayOfWeek.SUNDAY to "الأحد",
        java.time.DayOfWeek.MONDAY to "الاثنين", java.time.DayOfWeek.TUESDAY to "الثلاثاء",
        java.time.DayOfWeek.WEDNESDAY to "الأربعاء", java.time.DayOfWeek.THURSDAY to "الخميس",
        java.time.DayOfWeek.FRIDAY to "الجمعة"
    )
    val gregMonths = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
}

object Cities {
    private const val SA = "Asia/Riyadh"
    private fun sa(id: String, n: String, lat: Double, lng: Double) =
        City(id, n, "السعودية", lat, lng, SA, Method.UMM_AL_QURA)

    val all: List<City> = listOf(
        sa("riyadh", "الرياض", 24.7136, 46.6753), sa("jeddah", "جدة", 21.4858, 39.1925),
        sa("makkah", "مكة المكرمة", 21.3891, 39.8579), sa("madinah", "المدينة المنورة", 24.5247, 39.5692),
        sa("dammam", "الدمام", 26.4207, 50.0888), sa("khobar", "الخبر", 26.2172, 50.1971),
        sa("dhahran", "الظهران", 26.2361, 50.0393), sa("hofuf", "الأحساء", 25.3648, 49.5877),
        sa("taif", "الطائف", 21.2703, 40.4158), sa("buraydah", "بريدة", 26.3260, 43.9750),
        sa("unaizah", "عنيزة", 26.0840, 43.9940), sa("hail", "حائل", 27.5114, 41.7208),
        sa("tabuk", "تبوك", 28.3838, 36.5550), sa("abha", "أبها", 18.2164, 42.5053),
        sa("khamis", "خميس مشيط", 18.3000, 42.7333), sa("najran", "نجران", 17.4917, 44.1322),
        sa("jazan", "جازان", 16.8892, 42.5511), sa("yanbu", "ينبع", 24.0895, 38.0618),
        sa("jubail", "الجبيل", 27.0046, 49.6460), sa("qatif", "القطيف", 26.5565, 50.0089),
        sa("kharj", "الخرج", 24.1556, 47.3120), sa("baha", "الباحة", 20.0129, 41.4677),
        sa("sakaka", "سكاكا", 29.9697, 40.2064), sa("arar", "عرعر", 30.9753, 41.0381),
        sa("qurayyat", "القريات", 31.3317, 37.3428), sa("rass", "الرس", 25.8694, 43.4973),
        sa("zulfi", "الزلفي", 26.2994, 44.8150), sa("majmaah", "المجمعة", 25.9000, 45.3500),
        sa("shaqra", "شقراء", 25.2500, 45.2500), sa("dawadmi", "الدوادمي", 24.5000, 44.4000),
        sa("wadi_dawasir", "وادي الدواسر", 20.4833, 44.7833), sa("bisha", "بيشة", 19.9833, 42.6000),
        sa("muhayil", "محايل عسير", 18.5333, 42.0500), sa("qunfudhah", "القنفذة", 19.1281, 41.0789),
        sa("rabigh", "رابغ", 22.7986, 39.0349), sa("alula", "العلا", 26.6085, 37.9232),
        sa("wajh", "الوجه", 26.2333, 36.4667), sa("hafr", "حفر الباطن", 28.4328, 45.9708),
        sa("ras_tanura", "رأس تنورة", 26.6444, 50.1597), sa("afif", "عفيف", 23.9067, 42.9172),
        sa("sabya", "صبيا", 17.1500, 42.6250), sa("duba", "ضباء", 27.3500, 35.6833),
        sa("laith", "الليث", 20.1500, 40.2667), sa("khafji", "الخفجي", 28.4390, 48.4913),
        sa("buqayq", "بقيق", 25.9333, 49.6667), sa("saihat", "سيهات", 26.4833, 50.0333),
        sa("diriyah", "الدرعية", 24.7400, 46.5700), sa("muzahimiyah", "المزاحمية", 24.4667, 46.2667),
        sa("aflaj", "الأفلاج", 22.2833, 46.7333), sa("rafha", "رفحاء", 29.6200, 43.4900),
        sa("turaif", "طريف", 31.6725, 38.6637), sa("badr", "بدر", 23.7800, 38.7900),
        sa("mahd", "مهد الذهب", 23.4900, 40.8600),
        // الخليج
        City("kuwait", "الكويت", "الكويت", 29.3759, 47.9774, "Asia/Kuwait", Method.KUWAIT),
        City("manama", "المنامة", "البحرين", 26.2285, 50.5860, "Asia/Bahrain", Method.UMM_AL_QURA),
        City("doha", "الدوحة", "قطر", 25.2854, 51.5310, "Asia/Qatar", Method.QATAR),
        City("abudhabi", "أبوظبي", "الإمارات", 24.4539, 54.3773, "Asia/Dubai", Method.GULF),
        City("dubai", "دبي", "الإمارات", 25.2048, 55.2708, "Asia/Dubai", Method.GULF),
        City("sharjah", "الشارقة", "الإمارات", 25.3463, 55.4209, "Asia/Dubai", Method.GULF),
        City("muscat", "مسقط", "عُمان", 23.5880, 58.3829, "Asia/Muscat", Method.MWL),
        // العالم
        City("cairo", "القاهرة", "مصر", 30.0444, 31.2357, "Africa/Cairo", Method.EGYPT),
        City("amman", "عمّان", "الأردن", 31.9454, 35.9284, "Asia/Amman", Method.MWL),
        City("baghdad", "بغداد", "العراق", 33.3152, 44.3661, "Asia/Baghdad", Method.MWL),
        City("damascus", "دمشق", "سوريا", 33.5138, 36.2765, "Asia/Damascus", Method.MWL),
        City("beirut", "بيروت", "لبنان", 33.8938, 35.5018, "Asia/Beirut", Method.MWL),
        City("sanaa", "صنعاء", "اليمن", 15.3694, 44.1910, "Asia/Aden", Method.UMM_AL_QURA),
        City("rabat", "الرباط", "المغرب", 34.0209, -6.8416, "Africa/Casablanca", Method.MWL),
        City("tunis", "تونس", "تونس", 36.8065, 10.1815, "Africa/Tunis", Method.MWL),
        City("algiers", "الجزائر", "الجزائر", 36.7538, 3.0588, "Africa/Algiers", Method.MWL),
        City("tripoli", "طرابلس", "ليبيا", 32.8872, 13.1913, "Africa/Tripoli", Method.EGYPT),
        City("khartoum", "الخرطوم", "السودان", 15.5007, 32.5599, "Africa/Khartoum", Method.EGYPT),
        City("istanbul", "إسطنبول", "تركيا", 41.0082, 28.9784, "Europe/Istanbul", Method.MWL),
        City("london", "لندن", "بريطانيا", 51.5074, -0.1278, "Europe/London", Method.MWL),
        City("paris", "باريس", "فرنسا", 48.8566, 2.3522, "Europe/Paris", Method.MWL),
        City("newyork", "نيويورك", "أمريكا", 40.7128, -74.0060, "America/New_York", Method.ISNA),
        City("karachi", "كراتشي", "باكستان", 24.8607, 67.0011, "Asia/Karachi", Method.KARACHI),
        City("jakarta", "جاكرتا", "إندونيسيا", -6.2088, 106.8456, "Asia/Jakarta", Method.MWL),
        City("kualalumpur", "كوالالمبور", "ماليزيا", 3.1390, 101.6869, "Asia/Kuala_Lumpur", Method.MWL)
    )

    fun byId(id: String): City = all.firstOrNull { it.id == id } ?: all.first()
}
