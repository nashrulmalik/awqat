package com.nashrulmalik.awqat.data

import java.time.ZoneId
import java.util.TimeZone

data class Place(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    /** Null for a device location: the phone's own time zone applies. */
    val zoneId: String?,
) {
    val zone: ZoneId
        get() = zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
}

object Places {
    val all: List<Place> by lazy {
        RAW.trim().lines().map { line ->
            val (name, country, lat, lon, zone) = line.trim().split('|')
            Place(name, country, lat.toDouble(), lon.toDouble(), zone)
        }.sortedBy { it.name }
    }

    /** First-run guess: a listed city in the phone's time zone, else Makkah. */
    fun guess(zone: String = TimeZone.getDefault().id): Place =
        RAW.trim().lines().map { it.trim().split('|') }.firstOrNull { it[4] == zone }
            ?.let { row -> all.first { it.name == row[0] && it.country == row[1] } }
            ?: all.first { it.name == "Makkah" }

    // Within a time zone the first city is the one guessed, so list the largest first.
    private const val RAW = """
        Jakarta|ID|-6.2088|106.8456|Asia/Jakarta
        Yogyakarta|ID|-7.7956|110.3695|Asia/Jakarta
        Sleman|ID|-7.7161|110.3554|Asia/Jakarta
        Bantul|ID|-7.8881|110.3289|Asia/Jakarta
        Surabaya|ID|-7.2575|112.7521|Asia/Jakarta
        Bandung|ID|-6.9175|107.6191|Asia/Jakarta
        Semarang|ID|-6.9667|110.4167|Asia/Jakarta
        Surakarta|ID|-7.5755|110.8243|Asia/Jakarta
        Magelang|ID|-7.4797|110.2177|Asia/Jakarta
        Malang|ID|-7.9666|112.6326|Asia/Jakarta
        Kediri|ID|-7.8480|112.0178|Asia/Jakarta
        Jember|ID|-8.1845|113.6681|Asia/Jakarta
        Purwokerto|ID|-7.4245|109.2302|Asia/Jakarta
        Tegal|ID|-6.8797|109.1256|Asia/Jakarta
        Cirebon|ID|-6.7320|108.5523|Asia/Jakarta
        Tasikmalaya|ID|-7.3274|108.2207|Asia/Jakarta
        Bogor|ID|-6.5971|106.8060|Asia/Jakarta
        Depok|ID|-6.4025|106.7942|Asia/Jakarta
        Bekasi|ID|-6.2383|106.9756|Asia/Jakarta
        Tangerang|ID|-6.1783|106.6319|Asia/Jakarta
        Serang|ID|-6.1201|106.1503|Asia/Jakarta
        Banda Aceh|ID|5.5483|95.3238|Asia/Jakarta
        Medan|ID|3.5952|98.6722|Asia/Jakarta
        Padang|ID|-0.9471|100.4172|Asia/Jakarta
        Pekanbaru|ID|0.5071|101.4478|Asia/Jakarta
        Batam|ID|1.1301|104.0529|Asia/Jakarta
        Jambi|ID|-1.6101|103.6131|Asia/Jakarta
        Palembang|ID|-2.9761|104.7754|Asia/Jakarta
        Bengkulu|ID|-3.7928|102.2608|Asia/Jakarta
        Pangkalpinang|ID|-2.1316|106.1169|Asia/Jakarta
        Bandar Lampung|ID|-5.3971|105.2668|Asia/Jakarta
        Pontianak|ID|-0.0263|109.3425|Asia/Pontianak
        Palangka Raya|ID|-2.2161|113.9135|Asia/Pontianak
        Makassar|ID|-5.1477|119.4327|Asia/Makassar
        Denpasar|ID|-8.6705|115.2126|Asia/Makassar
        Mataram|ID|-8.5833|116.1167|Asia/Makassar
        Kupang|ID|-10.1772|123.6070|Asia/Makassar
        Banjarmasin|ID|-3.3186|114.5944|Asia/Makassar
        Samarinda|ID|-0.5022|117.1536|Asia/Makassar
        Balikpapan|ID|-1.2379|116.8529|Asia/Makassar
        Tarakan|ID|3.3274|117.5785|Asia/Makassar
        Palu|ID|-0.8917|119.8707|Asia/Makassar
        Kendari|ID|-3.9985|122.5130|Asia/Makassar
        Gorontalo|ID|0.5435|123.0568|Asia/Makassar
        Manado|ID|1.4748|124.8421|Asia/Makassar
        Jayapura|ID|-2.5916|140.6690|Asia/Jayapura
        Ambon|ID|-3.6954|128.1814|Asia/Jayapura
        Ternate|ID|0.7906|127.3842|Asia/Jayapura
        Sorong|ID|-0.8762|131.2558|Asia/Jayapura
        Kuala Lumpur|MY|3.1390|101.6869|Asia/Kuala_Lumpur
        Johor Bahru|MY|1.4927|103.7414|Asia/Kuala_Lumpur
        George Town|MY|5.4141|100.3288|Asia/Kuala_Lumpur
        Kota Bharu|MY|6.1254|102.2381|Asia/Kuala_Lumpur
        Kuching|MY|1.5533|110.3592|Asia/Kuching
        Kota Kinabalu|MY|5.9804|116.0735|Asia/Kuching
        Singapore|SG|1.3521|103.8198|Asia/Singapore
        Bandar Seri Begawan|BN|4.9031|114.9398|Asia/Brunei
        Bangkok|TH|13.7563|100.5018|Asia/Bangkok
        Manila|PH|14.5995|120.9842|Asia/Manila
        Hanoi|VN|21.0278|105.8342|Asia/Bangkok
        Ho Chi Minh City|VN|10.8231|106.6297|Asia/Ho_Chi_Minh
        Beijing|CN|39.9042|116.4074|Asia/Shanghai
        Shanghai|CN|31.2304|121.4737|Asia/Shanghai
        Guangzhou|CN|23.1291|113.2644|Asia/Shanghai
        Xi'an|CN|34.3416|108.9398|Asia/Shanghai
        Lanzhou|CN|36.0611|103.8343|Asia/Shanghai
        Yinchuan|CN|38.4872|106.2309|Asia/Shanghai
        Ürümqi|CN|43.8256|87.6168|Asia/Shanghai
        Hong Kong|HK|22.3193|114.1694|Asia/Hong_Kong
        Taipei|TW|25.0330|121.5654|Asia/Taipei
        Seoul|KR|37.5665|126.9780|Asia/Seoul
        Busan|KR|35.1796|129.0756|Asia/Seoul
        Tokyo|JP|35.6762|139.6503|Asia/Tokyo
        Osaka|JP|34.6937|135.5023|Asia/Tokyo
        Nagoya|JP|35.1815|136.9066|Asia/Tokyo
        Delhi|IN|28.6139|77.2090|Asia/Kolkata
        Mumbai|IN|19.0760|72.8777|Asia/Kolkata
        Hyderabad|IN|17.3850|78.4867|Asia/Kolkata
        Kolkata|IN|22.5726|88.3639|Asia/Kolkata
        Bengaluru|IN|12.9716|77.5946|Asia/Kolkata
        Chennai|IN|13.0827|80.2707|Asia/Kolkata
        Lucknow|IN|26.8467|80.9462|Asia/Kolkata
        Srinagar|IN|34.0837|74.7973|Asia/Kolkata
        Karachi|PK|24.8607|67.0011|Asia/Karachi
        Lahore|PK|31.5204|74.3587|Asia/Karachi
        Islamabad|PK|33.6844|73.0479|Asia/Karachi
        Peshawar|PK|34.0151|71.5249|Asia/Karachi
        Quetta|PK|30.1798|66.9750|Asia/Karachi
        Dhaka|BD|23.8103|90.4125|Asia/Dhaka
        Chattogram|BD|22.3569|91.7832|Asia/Dhaka
        Sylhet|BD|24.8949|91.8687|Asia/Dhaka
        Colombo|LK|6.9271|79.8612|Asia/Colombo
        Malé|MV|4.1755|73.5093|Indian/Maldives
        Kathmandu|NP|27.7172|85.3240|Asia/Kathmandu
        Kabul|AF|34.5553|69.2075|Asia/Kabul
        Tehran|IR|35.6892|51.3890|Asia/Tehran
        Mashhad|IR|36.2605|59.6168|Asia/Tehran
        Isfahan|IR|32.6546|51.6680|Asia/Tehran
        Tashkent|UZ|41.2995|69.2401|Asia/Tashkent
        Almaty|KZ|43.2220|76.8512|Asia/Almaty
        Baku|AZ|40.4093|49.8671|Asia/Baku
        Riyadh|SA|24.7136|46.6753|Asia/Riyadh
        Makkah|SA|21.4225|39.8262|Asia/Riyadh
        Madinah|SA|24.4672|39.6111|Asia/Riyadh
        Jeddah|SA|21.4858|39.1925|Asia/Riyadh
        Dubai|AE|25.2048|55.2708|Asia/Dubai
        Abu Dhabi|AE|24.4539|54.3773|Asia/Dubai
        Muscat|OM|23.5880|58.3829|Asia/Muscat
        Doha|QA|25.2854|51.5310|Asia/Qatar
        Manama|BH|26.2285|50.5860|Asia/Bahrain
        Kuwait City|KW|29.3759|47.9774|Asia/Kuwait
        Sanaa|YE|15.3694|44.1910|Asia/Aden
        Baghdad|IQ|33.3152|44.3661|Asia/Baghdad
        Erbil|IQ|36.1901|44.0091|Asia/Baghdad
        Damascus|SY|33.5138|36.2765|Asia/Damascus
        Beirut|LB|33.8938|35.5018|Asia/Beirut
        Amman|JO|31.9454|35.9284|Asia/Amman
        Jerusalem|PS|31.7683|35.2137|Asia/Jerusalem
        Gaza|PS|31.5017|34.4668|Asia/Gaza
        Istanbul|TR|41.0082|28.9784|Europe/Istanbul
        Ankara|TR|39.9334|32.8597|Europe/Istanbul
        Izmir|TR|38.4237|27.1428|Europe/Istanbul
        Konya|TR|37.8746|32.4932|Europe/Istanbul
        Cairo|EG|30.0444|31.2357|Africa/Cairo
        Alexandria|EG|31.2001|29.9187|Africa/Cairo
        Khartoum|SD|15.5007|32.5599|Africa/Khartoum
        Tripoli|LY|32.8872|13.1913|Africa/Tripoli
        Tunis|TN|36.8065|10.1815|Africa/Tunis
        Algiers|DZ|36.7538|3.0588|Africa/Algiers
        Casablanca|MA|33.5731|-7.5898|Africa/Casablanca
        Rabat|MA|34.0209|-6.8416|Africa/Casablanca
        Dakar|SN|14.7167|-17.4677|Africa/Dakar
        Lagos|NG|6.5244|3.3792|Africa/Lagos
        Ibadan|NG|7.3775|3.9470|Africa/Lagos
        Ilorin|NG|8.4799|4.5418|Africa/Lagos
        Kano|NG|12.0022|8.5920|Africa/Lagos
        Abuja|NG|9.0765|7.3986|Africa/Lagos
        Accra|GH|5.6037|-0.1870|Africa/Accra
        Addis Ababa|ET|8.9806|38.7578|Africa/Addis_Ababa
        Mogadishu|SO|2.0469|45.3182|Africa/Mogadishu
        Nairobi|KE|-1.2921|36.8219|Africa/Nairobi
        Mombasa|KE|-4.0435|39.6682|Africa/Nairobi
        Dar es Salaam|TZ|-6.7924|39.2083|Africa/Dar_es_Salaam
        Zanzibar|TZ|-6.1659|39.2026|Africa/Dar_es_Salaam
        Kampala|UG|0.3476|32.5825|Africa/Kampala
        Johannesburg|ZA|-26.2041|28.0473|Africa/Johannesburg
        Cape Town|ZA|-33.9249|18.4241|Africa/Johannesburg
        London|GB|51.5074|-0.1278|Europe/London
        Birmingham|GB|52.4862|-1.8904|Europe/London
        Manchester|GB|53.4808|-2.2426|Europe/London
        Paris|FR|48.8566|2.3522|Europe/Paris
        Marseille|FR|43.2965|5.3698|Europe/Paris
        Lyon|FR|45.7640|4.8357|Europe/Paris
        Brussels|BE|50.8503|4.3517|Europe/Brussels
        Amsterdam|NL|52.3676|4.9041|Europe/Amsterdam
        Berlin|DE|52.5200|13.4050|Europe/Berlin
        Hamburg|DE|53.5511|9.9937|Europe/Berlin
        Cologne|DE|50.9375|6.9603|Europe/Berlin
        Frankfurt|DE|50.1109|8.6821|Europe/Berlin
        Munich|DE|48.1351|11.5820|Europe/Berlin
        Vienna|AT|48.2082|16.3738|Europe/Vienna
        Zurich|CH|47.3769|8.5417|Europe/Zurich
        Rome|IT|41.9028|12.4964|Europe/Rome
        Milan|IT|45.4642|9.1900|Europe/Rome
        Madrid|ES|40.4168|-3.7038|Europe/Madrid
        Barcelona|ES|41.3874|2.1686|Europe/Madrid
        Lisbon|PT|38.7223|-9.1393|Europe/Lisbon
        Stockholm|SE|59.3293|18.0686|Europe/Stockholm
        Oslo|NO|59.9139|10.7522|Europe/Oslo
        Copenhagen|DK|55.6761|12.5683|Europe/Copenhagen
        Helsinki|FI|60.1699|24.9384|Europe/Helsinki
        Sarajevo|BA|43.8563|18.4131|Europe/Sarajevo
        Moscow|RU|55.7558|37.6173|Europe/Moscow
        Kazan|RU|55.7961|49.1064|Europe/Moscow
        Makhachkala|RU|42.9849|47.5047|Europe/Moscow
        Ufa|RU|54.7388|55.9721|Asia/Yekaterinburg
        New York|US|40.7128|-74.0060|America/New_York
        Washington|US|38.9072|-77.0369|America/New_York
        Detroit|US|42.3314|-83.0458|America/Detroit
        Chicago|US|41.8781|-87.6298|America/Chicago
        Houston|US|29.7604|-95.3698|America/Chicago
        Los Angeles|US|34.0522|-118.2437|America/Los_Angeles
        San Francisco|US|37.7749|-122.4194|America/Los_Angeles
        Toronto|CA|43.6532|-79.3832|America/Toronto
        Montreal|CA|45.5017|-73.5673|America/Toronto
        Vancouver|CA|49.2827|-123.1207|America/Vancouver
        Mexico City|MX|19.4326|-99.1332|America/Mexico_City
        Bogotá|CO|4.7110|-74.0721|America/Bogota
        Lima|PE|-12.0464|-77.0428|America/Lima
        Santiago|CL|-33.4489|-70.6693|America/Santiago
        Buenos Aires|AR|-34.6037|-58.3816|America/Argentina/Buenos_Aires
        São Paulo|BR|-23.5505|-46.6333|America/Sao_Paulo
        Rio de Janeiro|BR|-22.9068|-43.1729|America/Sao_Paulo
        Sydney|AU|-33.8688|151.2093|Australia/Sydney
        Melbourne|AU|-37.8136|144.9631|Australia/Melbourne
        Perth|AU|-31.9523|115.8613|Australia/Perth
        Auckland|NZ|-36.8509|174.7645|Pacific/Auckland
    """
}
