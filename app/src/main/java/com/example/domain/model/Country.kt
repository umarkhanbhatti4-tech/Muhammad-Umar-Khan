package com.example.domain.model

data class Country(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val flag: String,
    val minDigits: Int,
    val maxDigits: Int,
    val formatHint: String,
    val region: String
) {
    fun formatDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when (isoCode) {
            "US", "CA" -> buildFormatted(digits, listOf(3, 3, 4))
            "GB" -> buildFormatted(digits, listOf(4, 3, 4))
            "PK", "IN", "BR", "TR" -> buildFormatted(digits, listOf(3, 3, 4, 2))
            "AE", "SA" -> buildFormatted(digits, listOf(2, 3, 4))
            "DE", "FR" -> buildFormatted(digits, listOf(3, 3, 4, 2))
            "JP", "KR" -> buildFormatted(digits, listOf(2, 4, 4))
            "SG", "HK" -> buildFormatted(digits, listOf(4, 4))
            "AU" -> buildFormatted(digits, listOf(3, 3, 3))
            "CN" -> buildFormatted(digits, listOf(3, 4, 4))
            "NG", "KE", "ZA" -> buildFormatted(digits, listOf(3, 3, 4))
            else -> buildFormatted(digits, listOf(3, 3, 4, 3))
        }
    }

    fun toE164(rawDigits: String): String {
        val digits = rawDigits.filter { it.isDigit() }.trimStart('0').ifEmpty {
            rawDigits.filter { it.isDigit() }
        }
        return "$dialCode$digits"
    }

    fun isValidLength(rawDigits: String): Boolean {
        val clean = rawDigits.filter { it.isDigit() }
        return clean.length in minDigits..maxDigits
    }

    private fun buildFormatted(digits: String, groups: List<Int>): String {
        val sb = StringBuilder()
        var index = 0
        for (group in groups) {
            if (index >= digits.length) break
            if (sb.isNotEmpty()) sb.append(' ')
            val end = minOf(index + group, digits.length)
            sb.append(digits.substring(index, end))
            index = end
        }
        if (index < digits.length) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(digits.substring(index))
        }
        return sb.toString()
    }
}

object CountryCatalog {
    val all: List<Country> = listOf(
        Country("US", "United States", "+1", "🇺🇸", 10, 10, "415 555 0198", "North America"),
        Country("GB", "United Kingdom", "+44", "🇬🇧", 10, 10, "7700 900 123", "Europe"),
        Country("PK", "Pakistan", "+92", "🇵🇰", 10, 10, "300 123 4567", "Asia"),
        Country("IN", "India", "+91", "🇮🇳", 10, 10, "987 654 3210", "Asia"),
        Country("AE", "United Arab Emirates", "+971", "🇦🇪", 9, 9, "50 123 4567", "Middle East"),
        Country("SA", "Saudi Arabia", "+966", "🇸🇦", 9, 9, "50 123 4567", "Middle East"),
        Country("CA", "Canada", "+1", "🇨🇦", 10, 10, "416 555 0142", "North America"),
        Country("DE", "Germany", "+49", "🇩🇪", 10, 11, "151 234 5678", "Europe"),
        Country("FR", "France", "+33", "🇫🇷", 9, 9, "612 345 678", "Europe"),
        Country("ES", "Spain", "+34", "🇪🇸", 9, 9, "612 345 678", "Europe"),
        Country("IT", "Italy", "+39", "🇮🇹", 9, 10, "312 345 6789", "Europe"),
        Country("NL", "Netherlands", "+31", "🇳🇱", 9, 9, "612 345 678", "Europe"),
        Country("SE", "Sweden", "+46", "🇸🇪", 9, 9, "701 234 567", "Europe"),
        Country("CH", "Switzerland", "+41", "🇨🇭", 9, 9, "781 234 567", "Europe"),
        Country("PL", "Poland", "+48", "🇵🇱", 9, 9, "512 345 678", "Europe"),
        Country("TR", "Turkey", "+90", "🇹🇷", 10, 10, "532 123 4567", "Europe/Asia"),
        Country("AU", "Australia", "+61", "🇦🇺", 9, 9, "412 345 678", "Oceania"),
        Country("NZ", "New Zealand", "+64", "🇳🇿", 8, 10, "21 123 4567", "Oceania"),
        Country("JP", "Japan", "+81", "🇯🇵", 10, 10, "90 1234 5678", "Asia"),
        Country("KR", "South Korea", "+82", "🇰🇷", 9, 10, "10 1234 5678", "Asia"),
        Country("CN", "China", "+86", "🇨🇳", 11, 11, "138 0013 8000", "Asia"),
        Country("SG", "Singapore", "+65", "🇸🇬", 8, 8, "8123 4567", "Asia"),
        Country("HK", "Hong Kong", "+852", "🇭🇰", 8, 8, "9123 4567", "Asia"),
        Country("MY", "Malaysia", "+60", "🇲🇾", 9, 10, "12 345 6789", "Asia"),
        Country("ID", "Indonesia", "+62", "🇮🇩", 9, 12, "812 3456 7890", "Asia"),
        Country("PH", "Philippines", "+63", "🇵🇭", 10, 10, "917 123 4567", "Asia"),
        Country("TH", "Thailand", "+66", "🇹🇭", 9, 9, "81 234 5678", "Asia"),
        Country("VN", "Vietnam", "+84", "🇻🇳", 9, 10, "91 234 5678", "Asia"),
        Country("BD", "Bangladesh", "+880", "🇧🇩", 10, 10, "171 234 5678", "Asia"),
        Country("LK", "Sri Lanka", "+94", "🇱🇰", 9, 9, "71 234 5678", "Asia"),
        Country("NP", "Nepal", "+977", "🇳🇵", 10, 10, "984 123 4567", "Asia"),
        Country("QA", "Qatar", "+974", "🇶🇦", 8, 8, "5512 3456", "Middle East"),
        Country("KW", "Kuwait", "+965", "🇰🇼", 8, 8, "5001 2345", "Middle East"),
        Country("OM", "Oman", "+968", "🇴🇲", 8, 8, "9212 3456", "Middle East"),
        Country("JO", "Jordan", "+962", "🇯🇴", 9, 9, "79 123 4567", "Middle East"),
        Country("EG", "Egypt", "+20", "🇪🇬", 10, 10, "100 123 4567", "Africa"),
        Country("NG", "Nigeria", "+234", "🇳🇬", 10, 10, "802 123 4567", "Africa"),
        Country("ZA", "South Africa", "+27", "🇿🇦", 9, 9, "82 123 4567", "Africa"),
        Country("KE", "Kenya", "+254", "🇰🇪", 9, 9, "712 345 678", "Africa"),
        Country("MA", "Morocco", "+212", "🇲🇦", 9, 9, "612 345 678", "Africa"),
        Country("BR", "Brazil", "+55", "🇧🇷", 10, 11, "119 8765 4321", "South America"),
        Country("MX", "Mexico", "+52", "🇲🇽", 10, 10, "551 234 5678", "North America"),
        Country("AR", "Argentina", "+54", "🇦🇷", 10, 10, "911 2345 6789", "South America"),
        Country("CO", "Colombia", "+57", "🇨🇴", 10, 10, "300 123 4567", "South America"),
        Country("IE", "Ireland", "+353", "🇮🇪", 9, 9, "85 123 4567", "Europe"),
        Country("PT", "Portugal", "+351", "🇵🇹", 9, 9, "912 345 678", "Europe"),
        Country("BE", "Belgium", "+32", "🇧🇪", 9, 9, "470 123 456", "Europe"),
        Country("AT", "Austria", "+43", "🇦🇹", 10, 11, "664 123 4567", "Europe"),
        Country("NO", "Norway", "+47", "🇳🇴", 8, 8, "412 34 567", "Europe"),
        Country("DK", "Denmark", "+45", "🇩🇰", 8, 8, "20 12 34 56", "Europe")
    )

    val default: Country = all.first()

    fun findByIso(iso: String): Country = all.firstOrNull { it.isoCode.equals(iso, ignoreCase = true) } ?: default
}
