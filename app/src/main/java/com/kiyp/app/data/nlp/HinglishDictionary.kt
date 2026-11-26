package com.kiyp.app.data.nlp

object HinglishDictionary {
    val commonWords = listOf(
        "kya", "hai", "kaise", "ho", "bhai", "haan", "nahi", "accha", "theek",
        "kab", "kaha", "kyu", "mat", "karo", "raha", "rahi", "hu", "tha", "thi",
        "kal", "aaj", "abhi", "baad", "me", "tum", "main", "hum", "sab", "koi",
        "kuch", "aisa", "waisa", "kaam", "naam", "time", "yaar", "jaldi", "aao",
        "jao", "chalo", "suno", "dekho", "bol", "batao", "pata", "mujhe", "tujhe",
        "usko", "isko", "unko", "inko", "kisko", "jisko", "mera", "tera", "uska",
        "iska", "hamara", "tumhara", "apna", "apni", "apne", "bahut", "thoda",
        "jyada", "kam", "bilkul", "sayad", "zaroor", "kabhi", "roz", "din", "raat",
        "subah", "shaam", "kya haal", "badiya", "mast", "thik", "ok", "hello",
        "hi", "bye", "good", "night", "morning", "kaise ho", "kaha ho", "kya kar",
        "rahe ho", "so jao", "uth jao", "kha liya", "pi liya", "paani", "khana",
        "sach", "jhooth", "galat", "sahi", "yaar", "bro", "dude", "sir", "madam",
        "khel", "padhai", "movie", "gaana", "sunna", "dekhna", "karna", "lena",
        "dena", "aana", "jaana", "milna", "baat", "call", "message", "reply",
        "online", "offline", "busy", "free", "wait", "ruko", "dekhte", "hain",
        "chahiye", "milega", "hoga", "ban", "gaya", "khatam", "shuru", "start",
        "end", "pagal", "crazy", "smart", "cute", "sweet", "awesome", "great",
        "nice", "super", "best", "worst", "bekar", "ganda", "faltu", "dimag",
        "kharaab", "gussa", "pyaar", "dost", "dosti", "paisa", "rupee", "kitna",
        "kaun", "kise", "kisko", "kaha se", "kidhar", "yaha", "waha", "idhar",
        "udhar", "upar", "neeche", "aage", "peeche", "saamne", "bahar", "andar",
        "door", "paas", "nazdeek", "samajh", "aaya", "gaya", "chuka", "rahe",
        "rahi", "raha", "wale", "wali", "wala", "jaisa", "jaisi", "jaise"
    )

    fun suggest(prefix: String, limit: Int = 3): List<String> {
        val p = prefix.lowercase().trim()
        if (p.isEmpty()) return emptyList()
        return commonWords.filter { it.startsWith(p) }.take(limit)
    }
}
