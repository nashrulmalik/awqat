package com.nashrulmalik.awqat.data

import java.text.Collator
import java.util.Locale

/** The name to show. Settings keep the Latin one; a detected place already has the phone's language. */
fun Place.nameIn(locale: Locale): String =
    if (zoneId != null && locale.language == "ar") ARABIC[name] ?: name else name

/** All places in alphabetical order for [locale]. */
fun Places.sortedFor(locale: Locale): List<Place> =
    if (locale.language == "ar") all.sortedWith(compareBy(Collator.getInstance(locale)) { it.nameIn(locale) }) else all

private val ARABIC: Map<String, String> by lazy {
    RAW.trim().lines().associate { line -> line.trim().split('|').let { (latin, arabic) -> latin to arabic } }
}

private const val RAW = """
    Jakarta|جاكرتا
    Yogyakarta|يوجياكرتا
    Sleman|سليمان
    Bantul|بانتول
    Surabaya|سورابايا
    Bandung|باندونغ
    Semarang|سيمارانغ
    Surakarta|سوراكارتا
    Magelang|ماغيلانغ
    Malang|مالانغ
    Kediri|كيديري
    Jember|جيمبر
    Purwokerto|بوروكرتو
    Tegal|تيغال
    Cirebon|سيريبون
    Tasikmalaya|تاسيكمالايا
    Bogor|بوغور
    Depok|ديبوك
    Bekasi|بيكاسي
    Tangerang|تانغيرانغ
    Serang|سيرانغ
    Banda Aceh|باندا آتشيه
    Medan|ميدان
    Padang|بادانغ
    Pekanbaru|بيكانبارو
    Batam|باتام
    Jambi|جامبي
    Palembang|باليمبانغ
    Bengkulu|بنغكولو
    Pangkalpinang|بانغكال بينانغ
    Bandar Lampung|بندر لامبونغ
    Pontianak|بونتياناك
    Palangka Raya|بالانغكا رايا
    Makassar|ماكاسار
    Denpasar|دينباسار
    Mataram|ماتارام
    Kupang|كوبانغ
    Banjarmasin|بنجرماسين
    Samarinda|ساماريندا
    Balikpapan|باليكبابان
    Tarakan|تاراكان
    Palu|بالو
    Kendari|كنداري
    Gorontalo|غورونتالو
    Manado|مانادو
    Jayapura|جايابورا
    Ambon|أمبون
    Ternate|تيرناتي
    Sorong|سورونغ
    Kuala Lumpur|كوالالمبور
    Johor Bahru|جوهور باهرو
    George Town|جورج تاون
    Kota Bharu|كوتا بهارو
    Kuching|كوتشينغ
    Kota Kinabalu|كوتا كينابالو
    Singapore|سنغافورة
    Bandar Seri Begawan|بندر سري بكاوان
    Bangkok|بانكوك
    Manila|مانيلا
    Hanoi|هانوي
    Ho Chi Minh City|هو تشي منه
    Beijing|بكين
    Shanghai|شنغهاي
    Guangzhou|غوانزو
    Xi'an|شيآن
    Lanzhou|لانتشو
    Yinchuan|ينتشوان
    Ürümqi|أورومتشي
    Hong Kong|هونغ كونغ
    Taipei|تايبيه
    Seoul|سول
    Busan|بوسان
    Tokyo|طوكيو
    Osaka|أوساكا
    Nagoya|ناغويا
    Delhi|دلهي
    Mumbai|مومباي
    Hyderabad|حيدر آباد
    Kolkata|كلكتا
    Bengaluru|بنغالور
    Chennai|تشيناي
    Lucknow|لكناو
    Srinagar|سريناغار
    Karachi|كراتشي
    Lahore|لاهور
    Islamabad|إسلام آباد
    Peshawar|بيشاور
    Quetta|كويتا
    Dhaka|دكا
    Chattogram|شيتاغونغ
    Sylhet|سلهت
    Colombo|كولومبو
    Malé|ماليه
    Kathmandu|كاتماندو
    Kabul|كابل
    Tehran|طهران
    Mashhad|مشهد
    Isfahan|أصفهان
    Tashkent|طشقند
    Almaty|ألماتي
    Baku|باكو
    Riyadh|الرياض
    Makkah|مكة المكرمة
    Madinah|المدينة المنورة
    Jeddah|جدة
    Dubai|دبي
    Abu Dhabi|أبو ظبي
    Muscat|مسقط
    Doha|الدوحة
    Manama|المنامة
    Kuwait City|مدينة الكويت
    Sanaa|صنعاء
    Baghdad|بغداد
    Erbil|أربيل
    Damascus|دمشق
    Beirut|بيروت
    Amman|عمّان
    Jerusalem|القدس
    Gaza|غزة
    Istanbul|إسطنبول
    Ankara|أنقرة
    Izmir|إزمير
    Konya|قونية
    Cairo|القاهرة
    Alexandria|الإسكندرية
    Khartoum|الخرطوم
    Tripoli|طرابلس
    Tunis|تونس
    Algiers|الجزائر العاصمة
    Casablanca|الدار البيضاء
    Rabat|الرباط
    Dakar|داكار
    Lagos|لاغوس
    Ibadan|إبادان
    Ilorin|إلورين
    Kano|كانو
    Abuja|أبوجا
    Accra|أكرا
    Addis Ababa|أديس أبابا
    Mogadishu|مقديشو
    Nairobi|نيروبي
    Mombasa|مومباسا
    Dar es Salaam|دار السلام
    Zanzibar|زنجبار
    Kampala|كمبالا
    Johannesburg|جوهانسبرغ
    Cape Town|كيب تاون
    London|لندن
    Birmingham|برمنغهام
    Manchester|مانشستر
    Paris|باريس
    Marseille|مرسيليا
    Lyon|ليون
    Brussels|بروكسل
    Amsterdam|أمستردام
    Berlin|برلين
    Hamburg|هامبورغ
    Cologne|كولونيا
    Frankfurt|فرانكفورت
    Munich|ميونخ
    Vienna|فيينا
    Zurich|زيورخ
    Rome|روما
    Milan|ميلانو
    Madrid|مدريد
    Barcelona|برشلونة
    Lisbon|لشبونة
    Stockholm|ستوكهولم
    Oslo|أوسلو
    Copenhagen|كوبنهاغن
    Helsinki|هلسنكي
    Sarajevo|سراييفو
    Moscow|موسكو
    Kazan|قازان
    Makhachkala|محج قلعة
    Ufa|أوفا
    New York|نيويورك
    Washington|واشنطن
    Detroit|ديترويت
    Chicago|شيكاغو
    Houston|هيوستن
    Los Angeles|لوس أنجلوس
    San Francisco|سان فرانسيسكو
    Toronto|تورونتو
    Montreal|مونتريال
    Vancouver|فانكوفر
    Mexico City|مدينة مكسيكو
    Bogotá|بوغوتا
    Lima|ليما
    Santiago|سانتياغو
    Buenos Aires|بوينس آيرس
    São Paulo|ساو باولو
    Rio de Janeiro|ريو دي جانيرو
    Sydney|سيدني
    Melbourne|ملبورن
    Perth|بيرث
    Auckland|أوكلاند
"""
