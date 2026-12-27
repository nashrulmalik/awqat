package com.nashrulmalik.awqat.core

/** The daily times, in chronological order. [SUNRISE] is only the end of Fajr, not a prayer. */
enum class Prayer {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA;

    companion object {
        val obligatory = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

/**
 * Calculation conventions. Names are those of the issuing bodies, so they are not translated.
 *
 * @param ihtiyat safety margin in minutes; when set, times are rounded away from the risky side
 *   (starts are rounded up, sunrise is rounded down), as Kemenag does.
 */
enum class Method(
    val label: String,
    val fajrAngle: Double,
    val ishaAngle: Double = 0.0,
    val ishaMinutes: Int = 0,
    val maghribAngle: Double = 0.0,
    val ihtiyat: Int = 0,
    val tweaks: Map<Prayer, Int> = emptyMap(),
    val countries: String = "",
) {
    KEMENAG("Kemenag RI", 20.0, 18.0, ihtiyat = 2, countries = "ID"),
    JAKIM("JAKIM", 18.0, 18.0, ihtiyat = 1, countries = "MY BN"),
    MUIS("MUIS", 20.0, 18.0, ihtiyat = 1, countries = "SG"),
    MWL("Muslim World League", 18.0, 17.0),
    UMM_AL_QURA("Umm al-Qura", 18.5, ishaMinutes = 90, countries = "SA YE"),
    EGYPT("Egyptian General Authority of Survey", 19.5, 17.5, countries = "EG SD LY SY LB PS JO IQ DZ"),
    KARACHI("University of Islamic Sciences, Karachi", 18.0, 18.0, countries = "PK IN BD AF LK NP MV"),
    ISNA("ISNA", 15.0, 15.0, countries = "US CA"),
    DIYANET(
        "Diyanet", 18.0, 17.0, countries = "TR",
        tweaks = mapOf(Prayer.SUNRISE to -7, Prayer.DHUHR to 5, Prayer.ASR to 4, Prayer.MAGHRIB to 7),
    ),
    TEHRAN("University of Tehran", 17.7, 14.0, maghribAngle = 4.5, countries = "IR"),
    UOIF("UOIF", 12.0, 12.0, countries = "FR"),
    GULF("Gulf (18.2°)", 18.2, 18.2, countries = "AE OM"),
    QATAR("Qatar", 18.0, ishaMinutes = 90, countries = "QA BH"),
    KUWAIT("Kuwait", 18.0, 17.5, countries = "KW"),
    MOROCCO("Morocco", 19.0, 17.0, countries = "MA");

    companion object {
        fun forCountry(code: String?): Method =
            entries.firstOrNull { code != null && code.uppercase() in it.countries.split(' ') } ?: MWL
    }
}
