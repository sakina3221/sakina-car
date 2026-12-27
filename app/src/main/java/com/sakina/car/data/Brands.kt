package com.sakina.car.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Brand(val country: String, val ar: String, val en: String, val altSlug: String = "")

/** Car makers the user can pick for the start-up logo (Arabic or English name works in the search box). */
object Brands {
    val all = listOf(
    Brand("اليابان", "تويوتا", "Toyota"),
    Brand("اليابان", "لكزس", "Lexus"),
    Brand("اليابان", "نيسان", "Nissan"),
    Brand("اليابان", "إنفينيتي", "Infiniti"),
    Brand("اليابان", "هوندا", "Honda"),
    Brand("اليابان", "مازدا", "Mazda"),
    Brand("اليابان", "ميتسوبيشي", "Mitsubishi"),
    Brand("اليابان", "سوزوكي", "Suzuki"),
    Brand("اليابان", "إيسوزو", "Isuzu"),
    Brand("اليابان", "سوبارو", "Subaru"),
    Brand("كوريا", "هيونداي", "Hyundai"),
    Brand("كوريا", "كيا", "Kia"),
    Brand("كوريا", "جينيسيس", "Genesis"),
    Brand("كوريا", "كي جي إم", "KGM", "ssangyong"),
    Brand("الصين", "جيلي", "Geely"),
    Brand("الصين", "شانجان", "Changan"),
    Brand("الصين", "شيري", "Chery"),
    Brand("الصين", "جيتور", "Jetour"),
    Brand("الصين", "هافال", "Haval"),
    Brand("الصين", "جريت وول", "Great Wall"),
    Brand("الصين", "تانك", "Tank"),
    Brand("الصين", "إم جي", "MG"),
    Brand("الصين", "بي واي دي", "BYD"),
    Brand("الصين", "جي إيه سي", "GAC", "gac-group"),
    Brand("الصين", "جاك", "JAC"),
    Brand("الصين", "دونغ فينغ", "Dongfeng"),
    Brand("الصين", "هونشي", "Hongqi"),
    Brand("الصين", "بايك", "BAIC"),
    Brand("الصين", "فاو", "FAW"),
    Brand("الصين", "بستيون", "Bestune"),
    Brand("الصين", "إكسيد", "Exeed"),
    Brand("الصين", "أومودا", "Omoda"),
    Brand("الصين", "جايكو", "Jaecoo"),
    Brand("الصين", "لينك آند كو", "Lynk & Co", "lynk-co"),
    Brand("الصين", "زيكر", "Zeekr"),
    Brand("الصين", "دينزا", "Denza"),
    Brand("الصين", "ديبال", "Deepal"),
    Brand("الصين", "روكس", "Rox"),
    Brand("الصين", "فورثينغ", "Forthing"),
    Brand("الصين", "سكاي ويل", "Skywell"),
    Brand("الصين", "ماكسوس", "Maxus"),
    Brand("الصين", "فوتون", "Foton"),
    Brand("الصين", "سوإيست", "Soueast"),
    Brand("الصين", "كايي", "Kaiyi"),
    Brand("الصين", "فوياه", "Voyah"),
    Brand("الصين", "آيكاور", "iCaur"),
    Brand("الصين", "ليب موتور", "Leapmotor"),
    Brand("أمريكا", "فورد", "Ford"),
    Brand("أمريكا", "شيفروليه", "Chevrolet"),
    Brand("أمريكا", "جي إم سي", "GMC"),
    Brand("أمريكا", "كاديلاك", "Cadillac"),
    Brand("أمريكا", "جيب", "Jeep"),
    Brand("أمريكا", "دودج", "Dodge"),
    Brand("أمريكا", "كرايسلر", "Chrysler"),
    Brand("أمريكا", "لينكولن", "Lincoln"),
    Brand("أمريكا", "رام", "Ram"),
    Brand("أمريكا", "تسلا", "Tesla"),
    Brand("أمريكا", "لوسيد", "Lucid"),
    Brand("ألمانيا", "مرسيدس بنز", "Mercedes-Benz", "mercedes"),
    Brand("ألمانيا", "بي إم دبليو", "BMW"),
    Brand("ألمانيا", "أودي", "Audi"),
    Brand("ألمانيا", "فولكس واجن", "Volkswagen"),
    Brand("ألمانيا", "بورش", "Porsche"),
    Brand("ألمانيا", "أوبل", "Opel"),
    Brand("بريطانيا", "رولز رويس", "Rolls-Royce"),
    Brand("بريطانيا", "بنتلي", "Bentley"),
    Brand("بريطانيا", "أستون مارتن", "Aston Martin"),
    Brand("بريطانيا", "لاند روفر", "Land Rover"),
    Brand("بريطانيا", "جاكوار", "Jaguar"),
    Brand("بريطانيا", "ميني", "Mini"),
    Brand("بريطانيا", "ماكلارين", "McLaren"),
    Brand("بريطانيا", "لوتس", "Lotus"),
    Brand("إيطاليا", "فيراري", "Ferrari"),
    Brand("إيطاليا", "لامبورغيني", "Lamborghini"),
    Brand("إيطاليا", "مازيراتي", "Maserati"),
    Brand("إيطاليا", "فيات", "Fiat"),
    Brand("إيطاليا", "ألفا روميو", "Alfa Romeo"),
    Brand("فرنسا", "رينو", "Renault"),
    Brand("فرنسا", "بيجو", "Peugeot"),
    Brand("فرنسا", "سيتروين", "Citroën", "citroen"),
    Brand("السويد", "فولفو", "Volvo"),
    Brand("السويد", "بولستار", "Polestar"),
    Brand("التشيك", "سكودا", "Skoda"),
    Brand("فيتنام", "فين فاست", "VinFast")
    )

    fun norm(s: String): String = s.lowercase()
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ة", "ه").replace("ى", "ي")
        .replace(Regex("[^a-z0-9\\u0600-\\u06FF]"), "")

    fun find(key: String): Brand? = all.firstOrNull { it.en == key }
    fun search(q: String): List<Brand> {
        val n = norm(q)
        return if (n.isBlank()) all else all.filter { norm(it.ar).contains(n) || norm(it.en).contains(n) }
    }

    // ---- logos: downloaded once from the open "car-logos-dataset" (via jsDelivr) and kept on the device, so they work offline afterwards
    private const val BASE = "https://cdn.jsdelivr.net/gh/filippofilip95/car-logos-dataset@v2.8.0/logos/"

    private fun get(u: String): ByteArray? = try {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000
        if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
    } catch (_: Throwable) { null }

    private fun index(ctx: Context): List<Triple<String, String, String>> {   // slug, name, file
        val f = File(ctx.filesDir, "brands_index.json")
        var txt: String? = null
        if (f.exists() && f.length() > 100) txt = f.readText()
        if (txt == null) { txt = get(BASE + "data.json")?.toString(Charsets.UTF_8); if (txt != null) try { f.writeText(txt) } catch (_: Throwable) {} }
        return try {
            val a = JSONArray(txt ?: return emptyList())
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val slug = o.optString("slug")
                val img = o.optJSONObject("image")
                val file = (img?.optString("localOptimized")?.takeIf { it.isNotBlank() } ?: "./optimized/$slug.png").removePrefix("./")
                Triple(slug, o.optString("name"), file)
            }
        } catch (_: Throwable) { emptyList() }
    }

    fun customFile(ctx: Context) = File(ctx.filesDir, "brand_custom.png")

    /** The brand logo as a bitmap, or null when it isn't available (no internet the first time, or the dataset has no logo for it). */
    fun logo(ctx: Context, key: String): Bitmap? {
        if (key == "custom") return customFile(ctx).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        val b = find(key) ?: return null
        val dir = File(ctx.filesDir, "brands").apply { mkdirs() }
        val cache = File(dir, norm(b.en) + ".png")
        if (cache.exists()) return BitmapFactory.decodeFile(cache.path)
        val idx = index(ctx)
        if (idx.isEmpty()) return null
        val wanted = listOf(b.en, b.altSlug).filter { it.isNotBlank() }.map { norm(it) }
        val hit = idx.firstOrNull { e -> wanted.any { w -> norm(e.first) == w || norm(e.second) == w } }
            ?: idx.firstOrNull { e -> wanted.any { w -> norm(e.second).startsWith(w) || norm(e.first).startsWith(w) } }
            ?: return null
        val bytes = get(BASE + hit.third) ?: return null
        try { cache.writeBytes(bytes) } catch (_: Throwable) {}
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }
}
