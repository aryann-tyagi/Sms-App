package dev.localsms

enum class Category(val label: String) { PERSONAL("Personal"), CODES("Codes"), TRANSACTIONS("Transactions"), OFFERS("Offers") }

object MessageRules {
    private val codeWords = Regex("(?i)\\b(otp|one[ -]?time(?: password| code)?|verification(?: code)?|security code|login code|sign[ -]?in code|passcode|authentication code)\\b")
    private val numbers = Regex("(?<![\\p{L}\\p{N}])\\d{4,8}(?![\\p{L}\\p{N}])")
    fun otp(body: String): String? {
        val markers = codeWords.findAll(body).toList()
        if (markers.isEmpty()) return null
        return numbers.findAll(body).mapNotNull { code ->
            val distance = markers.minOf { marker ->
                when {
                    code.range.first > marker.range.last -> code.range.first - marker.range.last
                    marker.range.first > code.range.last -> marker.range.first - code.range.last
                    else -> 0
                }
            }
            if (distance <= 48) code.value to distance else null
        }.minByOrNull { it.second }?.first
    }
    fun category(body: String): Category = when {
        otp(body) != null -> Category.CODES
        Regex("(?i)\\b(debited|credited|transaction|payment|balance|purchase|spent)\\b").containsMatchIn(body) -> Category.TRANSACTIONS
        Regex("(?i)\\b(sale|offer|discount|unsubscribe|coupon|deal)\\b").containsMatchIn(body) -> Category.OFFERS
        else -> Category.PERSONAL
    }
    fun validRecipient(value: String): Boolean = Regex("\\+?[0-9][0-9 ()-]{1,24}").matches(value.trim())
    fun recent(date: Long, now: Long): Boolean = date <= now && now - date <= 5 * 60_000L
}
