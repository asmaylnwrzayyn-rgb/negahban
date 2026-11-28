package com.negahban.app

object Words {

    val DEFAULT = listOf(
        "porn", "porno", "pornography", "xxx", "nsfw", "hentai", "nude", "nudes",
        "naked", "sex", "sexy", "milf", "camgirl", "camgirls",
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "spankbang",
        "eporner", "brazzers", "onlyfans", "chaturbate", "stripchat", "bongacams",
        "livejasmin", "tube8", "porntrex", "hqporner", "rule34",
        "سکس", "سکسی", "پورن", "پورنو", "پورنوگرافی", "برهنه", "لختی",
        "فیلم سوپر", "کلیپ سوپر", "عکس سوپر", "فیلم سکسی", "کلیپ سکسی",
        "جنده", "کیر", "کص", "شهوانی"
    )

    fun normalize(s: String): String =
        s.replace('ي', 'ی').replace('ك', 'ک').replace('\u200C', ' ')

    fun buildRegex(listText: String): Regex? {
        val items = listText.lines()
            .map { normalize(it.trim()) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (items.isEmpty()) return null
        val alt = items.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        return Regex("(?<![\\p{L}\\p{N}])(?:$alt)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    }
}
