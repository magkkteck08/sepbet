package com.cutroom.studio.core.media

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DraftSummary(
    val projectName: String,
    val clipCount: Int,
    val textCount: Int,
    val imageCount: Int,
    val hasMusic: Boolean,
    val lastModifiedMs: Long
)

data class StudioDraft(
    val clips: List<TimelineClip> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val aspectRatioName: String = "ORIGINAL",
    val videoVolume: Float = 1.0f,
    val musicUri: String? = null,
    val musicName: String? = null,
    val musicVolume: Float = 0.45f
)

object DraftStorage {
    private fun fileFor(context: Context, projectName: String): File {
        val dir = File(context.filesDir, "drafts").apply { mkdirs() }
        val safeKey = projectName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        return File(dir, "draft_${safeKey}.json")
    }

    fun save(context: Context, projectName: String, draft: StudioDraft) {
        runCatching {
            val root = JSONObject().apply {
                put("projectName", projectName)
                put("aspectRatioName", draft.aspectRatioName)
                put("videoVolume", draft.videoVolume.toDouble())
                put("musicUri", draft.musicUri ?: JSONObject.NULL)
                put("musicName", draft.musicName ?: JSONObject.NULL)
                put("musicVolume", draft.musicVolume.toDouble())
                put("clips", JSONArray().apply {
                    draft.clips.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("uri", c.uri)
                            put("displayName", c.displayName)
                            put("sourceDurationMs", c.sourceDurationMs)
                            put("trimStartMs", c.trimStartMs)
                            put("trimEndMs", c.trimEndMs)
                            put("width", c.width)
                            put("height", c.height)
                        })
                    }
                })
                put("textOverlays", JSONArray().apply {
                    draft.textOverlays.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("text", t.text)
                            put("startMs", t.startMs)
                            put("durationMs", t.durationMs)
                            put("xFraction", t.xFraction.toDouble())
                            put("yFraction", t.yFraction.toDouble())
                            put("style", t.style.name)
                            put("fontFamily", t.fontFamily.name)
                            put("fontSizeSp", t.fontSizeSp.toDouble())
                            put("rotationDeg", t.rotationDeg.toDouble())
                        })
                    }
                })
                put("imageOverlays", JSONArray().apply {
                    draft.imageOverlays.forEach { i ->
                        put(JSONObject().apply {
                            put("id", i.id)
                            put("uri", i.uri)
                            put("displayName", i.displayName)
                            put("startMs", i.startMs)
                            put("durationMs", i.durationMs)
                            put("scale", i.scale.toDouble())
                            put("opacity", i.opacity.toDouble())
                            put("xFraction", i.xFraction.toDouble())
                            put("yFraction", i.yFraction.toDouble())
                        })
                    }
                })
            }
            fileFor(context, projectName).writeText(root.toString())
        }
    }

    fun listDrafts(context: Context): List<DraftSummary> {
        val dir = File(context.filesDir, "drafts")
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("draft_") && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val root = JSONObject(file.readText())
                val clips = root.optJSONArray("clips")?.length() ?: 0
                val texts = root.optJSONArray("textOverlays")?.length() ?: 0
                val imgs = root.optJSONArray("imageOverlays")?.length() ?: 0
                val hasMusic = !root.isNull("musicUri") && root.optString("musicUri").isNotBlank()
                if (clips == 0 && texts == 0 && imgs == 0 && !hasMusic) return@mapNotNull null
                val fallbackName = file.name.removePrefix("draft_").removeSuffix(".json")
                val name = root.optString("projectName", fallbackName).ifBlank { fallbackName }
                DraftSummary(name, clips, texts, imgs, hasMusic, file.lastModified())
            }.getOrNull()
        }.sortedByDescending { it.lastModifiedMs }
    }

    fun clear(context: Context, projectName: String) {
        runCatching { fileFor(context, projectName).delete() }
    }

    fun load(context: Context, projectName: String): StudioDraft? {
        val file = fileFor(context, projectName)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val clips = mutableListOf<TimelineClip>()
            val clipsArr = root.optJSONArray("clips") ?: JSONArray()
            for (idx in 0 until clipsArr.length()) {
                val o = clipsArr.getJSONObject(idx)
                clips.add(TimelineClip(
                    id = o.optString("id"),
                    uri = o.getString("uri"),
                    displayName = o.optString("displayName", "Clip"),
                    sourceDurationMs = o.optLong("sourceDurationMs", 5_000L),
                    trimStartMs = o.optLong("trimStartMs", 0L),
                    trimEndMs = o.optLong("trimEndMs", 5_000L),
                    width = o.optInt("width", 0),
                    height = o.optInt("height", 0)
                ))
            }
            val texts = mutableListOf<TextOverlayItem>()
            val txtArr = root.optJSONArray("textOverlays") ?: JSONArray()
            for (idx in 0 until txtArr.length()) {
                val o = txtArr.getJSONObject(idx)
                val style = runCatching { TextStylePreset.valueOf(o.optString("style")) }.getOrDefault(TextStylePreset.DARK_GLASS)
                val font = runCatching { TextFontFamily.valueOf(o.optString("fontFamily")) }.getOrDefault(TextFontFamily.SANS)
                texts.add(TextOverlayItem(
                    id = o.optString("id"),
                    text = o.optString("text"),
                    startMs = o.optLong("startMs", 0L),
                    durationMs = o.optLong("durationMs", 3_000L),
                    xFraction = o.optDouble("xFraction", 0.5).toFloat(),
                    yFraction = o.optDouble("yFraction", 0.78).toFloat(),
                    style = style,
                    fontFamily = font,
                    fontSizeSp = o.optDouble("fontSizeSp", 16.0).toFloat(),
                    rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat()
                ))
            }
            val imgs = mutableListOf<ImageOverlayItem>()
            val imgArr = root.optJSONArray("imageOverlays") ?: JSONArray()
            for (idx in 0 until imgArr.length()) {
                val o = imgArr.getJSONObject(idx)
                imgs.add(ImageOverlayItem(
                    id = o.optString("id"),
                    uri = o.getString("uri"),
                    displayName = o.optString("displayName", "Image"),
                    startMs = o.optLong("startMs", 0L),
                    durationMs = o.optLong("durationMs", 3_000L),
                    scale = o.optDouble("scale", 0.35).toFloat(),
                    opacity = o.optDouble("opacity", 1.0).toFloat(),
                    xFraction = o.optDouble("xFraction", 0.78).toFloat(),
                    yFraction = o.optDouble("yFraction", 0.22).toFloat()
                ))
            }
            StudioDraft(
                clips = clips,
                textOverlays = texts,
                imageOverlays = imgs,
                aspectRatioName = root.optString("aspectRatioName", "ORIGINAL"),
                videoVolume = root.optDouble("videoVolume", 1.0).toFloat(),
                musicUri = if (root.isNull("musicUri")) null else root.optString("musicUri"),
                musicName = if (root.isNull("musicName")) null else root.optString("musicName"),
                musicVolume = root.optDouble("musicVolume", 0.45).toFloat()
            )
        }.getOrNull()
    }
}
