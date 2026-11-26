package com.kiyp.app.data.emoji

import com.google.gson.annotations.SerializedName

data class EmojiItem(
    val name: String?,
    val unified: String,
    @SerializedName("non_qualified") val nonQualified: String?,
    @SerializedName("short_name") val shortName: String?,
    @SerializedName("short_names") val shortNames: List<String>?,
    val category: String?,
    val subcategory: String?,
    @SerializedName("sort_order") val sortOrder: Int,
    @SerializedName("skin_variations") val skinVariations: Map<String, SkinVariation>?
) {
    @Transient
    private var cachedEmojiString: String? = null

    fun getEmojiString(): String {
        var cached = cachedEmojiString
        if (cached == null) {
            cached = parseUnified(unified)
            cachedEmojiString = cached
        }
        return cached
    }

    companion object {
        fun parseUnified(unifiedStr: String): String {
            return try {
                unifiedStr.split("-").map {
                    String(Character.toChars(it.toInt(16)))
                }.joinToString("")
            } catch (e: Exception) {
                ""
            }
        }
    }
}

data class SkinVariation(
    val unified: String,
    @SerializedName("non_qualified") val nonQualified: String?,
    val image: String?
) {
    @Transient
    private var cachedEmojiString: String? = null

    fun getEmojiString(): String {
        var cached = cachedEmojiString
        if (cached == null) {
            cached = EmojiItem.parseUnified(unified)
            cachedEmojiString = cached
        }
        return cached
    }
}
