package nl.julian.aerial.wallpaper

import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import nl.julian.aerial.data.PictureBlur
import nl.julian.aerial.data.PictureColour
import nl.julian.aerial.data.VideoQuality

/** How much [PictureColour.Soft] takes out of the colours, from 0 (none) to 1 (black and white). */
private const val SOFTER = 0.45f

/**
 * Colour and blur for the video, run on the GPU by Media3 before the frame
 * reaches the SurfaceView (which can't be filtered after). Brightness isn't
 * here: a dark layer on top does it for free, HDR included.
 */
@OptIn(UnstableApi::class)
internal fun videoEffects(colour: PictureColour, blur: PictureBlur): List<Effect> = buildList {
    when (colour) {
        PictureColour.Full -> Unit
        PictureColour.Soft -> add(HslAdjustment.Builder().adjustSaturation(-SOFTER * 100).build())
        PictureColour.Mono -> add(RgbFilter.createGrayscaleFilter())
    }
    // Blurred, the detail is gone anyway: shrink first, so the blur is cheap even on a slow TV.
    when (blur) {
        PictureBlur.Off -> Unit
        PictureBlur.Soft -> { add(Presentation.createForHeight(360)); add(slower()); add(GaussianBlur(3f)) }
        PictureBlur.Strong -> { add(Presentation.createForHeight(270)); add(slower()); add(GaussianBlur(6f)) }
    }
}

/** Half the frames of most clips: behind a blur the difference is hard to see, and each costs the same work. */
@OptIn(UnstableApi::class)
private fun slower() = FrameDropEffect.createDefaultFrameDropEffect(15f)

/** The surface for a blurred picture, which has no more detail than this; the TV scales it up for free. */
internal const val BLURRED_WIDTH = 640
internal const val BLURRED_HEIGHT = 360

/**
 * The stream to play with effects on: a blurred picture needs no more than
 * 1080p, and the effects work in SDR, so 4K HDR becomes plain 4K.
 */
internal fun streamWithEffects(best: VideoQuality, blur: PictureBlur): VideoQuality = when {
    blur != PictureBlur.Off -> VideoQuality.HD
    best == VideoQuality.Hdr -> VideoQuality.UHD
    else -> best
}

/** The same colour change for photos, drawn by Compose. */
internal fun photoColourFilter(colour: PictureColour): ColorFilter? = when (colour) {
    PictureColour.Full -> null
    PictureColour.Soft -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1 - SOFTER) })
    PictureColour.Mono -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
}

/** Blur radius for photos, in dp at 1080p; 0 = none. */
internal fun photoBlurDp(blur: PictureBlur): Float = when (blur) {
    PictureBlur.Off -> 0f
    PictureBlur.Soft -> 9f
    PictureBlur.Strong -> 22f
}
