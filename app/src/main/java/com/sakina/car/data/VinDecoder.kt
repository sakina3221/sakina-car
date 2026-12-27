package com.sakina.car.data

/** Maker name (Arabic) from the first characters of the VIN. Returns null when the prefix isn't in the table. */
object VinDecoder {
    private val T: Map<String, String> = buildMap {
        fun add(name: String, vararg p: String) = p.forEach { put(it, name) }
        add("لكزس", "JTH", "JTJ", "2T2", "JTK")
        add("تويوتا", "JT", "4T", "5T", "2T", "MR0", "SB1", "VNK", "MHF", "AHT", "NMT", "JTD", "JTN")
        add("نيسان", "JN", "1N", "3N", "SJN", "MNT", "VSK")
        add("إنفينيتي", "JNK", "JNR")
        add("هوندا", "JH", "1H", "2H", "5J", "SHH", "MRH", "19X", "93H")
        add("مازدا", "JM", "3MZ", "4F2", "4F4")
        add("سوبارو", "JF", "4S3", "4S4")
        add("سوزوكي", "JS", "TSM", "MA3")
        add("ميتسوبيشي", "JMB", "JA3", "JA4", "MMB", "MMC")
        add("إيسوزو", "JAA", "JAL", "MPA")
        add("جينيسيس", "KMT")
        add("هيونداي", "KM", "5NP", "5NM", "MALA", "NLH", "TMA")
        add("كيا", "KN", "5XY", "5XX", "U5Y")
        add("بي إم دبليو", "WBA", "WBS", "WBY", "4US", "5UX", "5YM")
        add("مرسيدس بنز", "WDB", "WDC", "WDD", "WDF", "W1K", "W1N", "W1V", "4JG", "55S")
        add("أودي", "WAU", "WA1", "TRU")
        add("فولكس واجن", "WVW", "WVG", "WV1", "WV2", "3VW", "1VW", "AAV", "9BW")
        add("بورش", "WP0", "WP1")
        add("أوبل", "W0L")
        add("شيفروليه", "1G1", "1GC", "2G1", "3GN", "KL1", "KL7", "3G1", "9BG")
        add("جي إم سي", "1GT", "3GT", "2GT")
        add("كاديلاك", "1GY", "1G6")
        add("فورد", "1F", "2F", "3F", "WF0", "MAJ", "6FP", "9BF")
        add("جيب", "1J4", "1C4J", "1J8")
        add("كرايسلر", "1C3", "2C3", "1C4R")
        add("دودج", "1B3", "2B3", "2D")
        add("رام", "1C6", "3C6", "3D7")
        add("لينكولن", "5LM", "1LN")
        add("تسلا", "5YJ", "7SA", "LRW", "XP7")
        add("لاند روفر", "SAL")
        add("جاكوار", "SAJ")
        add("لوتس", "SCC")
        add("رولز رويس", "SCA")
        add("بنتلي", "SCB")
        add("أستون مارتن", "SCF")
        add("ماكلارين", "SBM")
        add("ميني", "WMW")
        add("فيراري", "ZFF")
        add("لامبورغيني", "ZHW")
        add("مازيراتي", "ZAM")
        add("فيات", "ZFA")
        add("ألفا روميو", "ZAR")
        add("رينو", "VF1")
        add("بيجو", "VF3")
        add("سيتروين", "VF7")
        add("فولفو", "YV1", "LYV")
        add("سكودا", "TMB")
        add("بي واي دي", "LC0", "LGX")
        add("شيري", "LVV")
        add("جيلي", "L6T", "LB3")
        add("جريت وول", "LGW")
        add("شانجان", "LS5")
        add("إم جي", "LSJ", "SDP")
    }

    fun maker(vin: String?): String? {
        val v = vin?.trim()?.uppercase() ?: return null
        if (v.length < 3) return null
        for (n in intArrayOf(4, 3, 2)) { if (v.length >= n) T[v.substring(0, n)]?.let { return it } }
        return null
    }
}
