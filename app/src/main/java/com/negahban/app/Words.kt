package com.negahban.app

object Words {

    // Default blocked words and sites. Each entry matches as a whole word
    // (so "porn" does not block "pornhub" by itself — that's why both are listed).
    val DEFAULT = listOf(
        // English
        "porn", "porno", "pornography", "xxx", "nsfw", "hentai", "nude", "nudes",
        "naked", "sex", "sexy", "milf", "camgirl", "camgirls",
        // Sites
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "spankbang",
        "eporner", "brazzers", "onlyfans", "chaturbate", "stripchat", "bongacams",
        "livejasmin", "tube8", "porntrex", "hqporner", "rule34",
        // Persian
        "سکس", "سکسی", "پورن", "پورنو", "پورنوگرافی", "برهنه", "لختی",
        "فیلم سوپر", "کلیپ سوپر", "عکس سوپر", "فیلم سکسی", "کلیپ سکسی",
        "جنده", "کیر", "کص", "شهوانی"
    )

    // Unify Arabic and Persian letters, drop marks and tatweel, lowercase.
    fun normalize(s: String): String =
        s.replace('ي', 'ی').replace('ك', 'ک').replace('ە', 'ه').replace('ۀ', 'ه')
            .replace('\u200c', ' ').replace("\u200d", "").replace("ـ", "")
            .replace(Regex("\\p{Mn}"), "")
            .lowercase()

    // Built-in words match as whole words (so "sex" does not block "Essex").
    // Words you add yourself match anywhere inside text: more sensitive.
    fun buildRegex(listText: String): Regex? {
        val items = listText.lines()
            .map { normalize(it.trim()) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (items.isEmpty()) return null
        val builtin = DEFAULT.map { normalize(it) }.toSet()
        val strict = items.filter { it in builtin }.sortedByDescending { it.length }
        val loose = items.filter { it !in builtin }.sortedByDescending { it.length }
        val parts = ArrayList<String>()
        if (strict.isNotEmpty()) {
            parts.add("(?<![\\p{L}\\p{N}])(?:" + strict.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{N}])")
        }
        if (loose.isNotEmpty()) {
            parts.add("(?:" + loose.joinToString("|") { Regex.escape(it) } + ")")
        }
        return Regex(parts.joinToString("|"), RegexOption.IGNORE_CASE)
    }
}
