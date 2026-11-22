package com.cutroom.studio.core.rendering

import android.graphics.ColorMatrix
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment

enum class ColourControl(val label: String) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    TEMPERATURE("Temperature"),
    VIGNETTE("Vignette")
}

data class ColourGradeState(
    val presetName: String = "Natural",
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val temperature: Float = 0f,
    val vignette: Float = 0f
) {
    fun valueOf(control: ColourControl): Float = when (control) {
        ColourControl.BRIGHTNESS -> brightness
        ColourControl.CONTRAST -> contrast
        ColourControl.SATURATION -> saturation
        ColourControl.TEMPERATURE -> temperature
        ColourControl.VIGNETTE -> vignette
    }

    fun withControl(control: ColourControl, value: Float): ColourGradeState {
        val v = value.coerceIn(-1f, 1f)
        return when (control) {
            ColourControl.BRIGHTNESS -> copy(presetName = "Custom", brightness = v)
            ColourControl.CONTRAST -> copy(presetName = "Custom", contrast = v)
            ColourControl.SATURATION -> copy(presetName = "Custom", saturation = v)
            ColourControl.TEMPERATURE -> copy(presetName = "Custom", temperature = v)
            ColourControl.VIGNETTE -> copy(presetName = "Custom", vignette = v.coerceIn(0f, 1f))
        }
    }

    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f && temperature == 0f && vignette == 0f
}

object ColourPresets {
    val all: List<ColourGradeState> = listOf(
        ColourGradeState(presetName = "Natural"),
        ColourGradeState(presetName = "Cinematic", brightness = -0.05f, contrast = 0.34f, saturation = -0.15f, temperature = 0.12f, vignette = 0.38f),
        ColourGradeState(presetName = "Warm", brightness = 0.08f, contrast = 0.12f, saturation = 0.22f, temperature = 0.45f),
        ColourGradeState(presetName = "Cool", brightness = 0.02f, contrast = 0.18f, saturation = 0.08f, temperature = -0.45f),
        ColourGradeState(presetName = "B&W", contrast = 0.36f, saturation = -1.0f, vignette = 0.25f)
    )

    fun byName(name: String): ColourGradeState = all.firstOrNull { it.presetName == name } ?: all.first()
}

object ColourEffectBuilder {
    fun buildColorMatrix(grade: ColourGradeState): ColorMatrix {
        val result = ColorMatrix()
        if (grade.isNeutral) return result

        val sat = (1f + grade.saturation).coerceIn(0f, 2.2f)
        if (sat != 1f) {
            result.postConcat(ColorMatrix().apply { setSaturation(sat) })
        }

        val contrast = (1f + grade.contrast * 0.75f).coerceIn(0.25f, 2.2f)
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val brightOffset = grade.brightness * 90f

        val rScale = (contrast * (1f + grade.temperature * 0.32f)).coerceIn(0.2f, 2.4f)
        val gScale = contrast.coerceIn(0.2f, 2.4f)
        val bScale = (contrast * (1f - grade.temperature * 0.32f)).coerceIn(0.2f, 2.4f)

        result.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, translate + brightOffset,
                    0f, gScale, 0f, 0f, translate + brightOffset,
                    0f, 0f, bScale, 0f, translate + brightOffset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return result
    }

    @OptIn(UnstableApi::class)
    fun buildMedia3Effects(grade: ColourGradeState): List<Effect> {
        if (grade.isNeutral) return emptyList()
        val effects = mutableListOf<Effect>()

        val c = grade.contrast.coerceIn(-0.85f, 0.85f)
        if (c != 0f) effects.add(Contrast(c))

        val sat = (grade.saturation * 100f).coerceIn(-100f, 100f)
        val light = (grade.brightness * 65f).coerceIn(-80f, 80f)
        if (sat != 0f || light != 0f) {
            effects.add(HslAdjustment.Builder().adjustSaturation(sat).adjustLightness(light).build())
        }

        val rScale = (1f + grade.temperature * 0.30f).coerceIn(0.4f, 1.8f)
        val bScale = (1f - grade.temperature * 0.30f).coerceIn(0.4f, 1.8f)
        if (rScale != 1f || bScale != 1f) {
            effects.add(RgbAdjustment.Builder().setRedScale(rScale).setGreenScale(1f).setBlueScale(bScale).build())
        }

        return effects
    }
}
