package com.cutroom.studio.core.media

import android.content.Context
import org.json.JSONObject
import java.io.File

data class BrandKit(
    val ctaText: String = "",
    val logoUri: String? = null,
    val logoName: String? = null,
    val style: TextStylePreset = TextStylePreset.GOLD_TAG,
    val fontFamily: TextFontFamily = TextFontFamily.SANS
)

object BrandKitStorage {
    private fun file(context: Context): File = File(context.filesDir, "brand_kit.json")

    fun save(context: Context, kit: BrandKit) {
        runCatching {
            val root = JSONObject().apply {
                put("ctaText", kit.ctaText)
                put("logoUri", kit.logoUri ?: JSONObject.NULL)
                put("logoName", kit.logoName ?: JSONObject.NULL)
                put("style", kit.style.name)
                put("fontFamily", kit.fontFamily.name)
            }
            file(context).writeText(root.toString())
        }
    }

    fun load(context: Context): BrandKit {
        val f = file(context)
        if (!f.exists()) return BrandKit()
        return runCatching {
            val root = JSONObject(f.readText())
            val style = runCatching { TextStylePreset.valueOf(root.optString("style")) }.getOrDefault(TextStylePreset.GOLD_TAG)
            val font = runCatching { TextFontFamily.valueOf(root.optString("fontFamily")) }.getOrDefault(TextFontFamily.SANS)
            BrandKit(
                ctaText = root.optString("ctaText", ""),
                logoUri = if (root.isNull("logoUri")) null else root.optString("logoUri").ifBlank { null },
                logoName = if (root.isNull("logoName")) null else root.optString("logoName").ifBlank { null },
                style = style,
                fontFamily = font
            )
        }.getOrDefault(BrandKit())
    }
}
