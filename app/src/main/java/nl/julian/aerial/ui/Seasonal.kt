package nl.julian.aerial.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import nl.julian.aerial.data.LauncherConfig
import java.time.LocalDate
import java.time.Month
import kotlin.math.sin
import kotlin.random.Random

/** A gold frame on New Year's Eve and Day, when switched on. The snow falls behind it, see [Snow]. */
@Composable
fun Seasonal(config: LauncherConfig) {
    val today = remember { LocalDate.now() }
    val newYear = (today.month == Month.DECEMBER && today.dayOfMonth == 31) || (today.month == Month.JANUARY && today.dayOfMonth == 1)
    if (config.newYearFrame && newYear) {
        Box(
            Modifier.fillMaxSize().border(
                6.dp,
                Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFC9A227), Color(0xFFFFF1C2), Color(0xFFC9A227))),
                RectangleShape,
            )
        )
    }
}

/** Whether it snows today: switched on, and December. */
fun LauncherConfig.snowing() = snow && LocalDate.now().month == Month.DECEMBER

/**
 * A snowfall over the video: 110 soft flakes drifting down. On a surface
 * of its own, which the TV lays between the video and the home screen: drawn
 * with the home screen, every tile on it was drawn again for each frame of snow.
 */
@Composable
fun Snow() = AndroidView(::SnowView, Modifier.fillMaxSize())

/** The same over a photo, which is drawn in the window itself and would cover [Snow]. */
@Composable
fun SnowOnPhoto() {
    val flakes = remember { Flakes() }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { flakes.draw(it.nativeCanvas, t, density) } }
}

private class Flakes {
    private val flakes = List(110) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), 0.4f + Random.nextFloat()) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** [t] in seconds; [density] in pixels of [canvas] per dp. */
    fun draw(canvas: android.graphics.Canvas, t: Float, density: Float) = flakes.forEach { (x0, y0, depth) ->
        // Nearer flakes (larger depth) are bigger, brighter and fall faster. Bold
        // enough for the brightness and the home screen's shade drawn over them.
        val y = (y0 + t * 0.04f * depth) % 1f
        val x = x0 + sin(t * 0.6f + y0 * 20f) * 0.01f
        paint.color = Color.White.copy(alpha = 0.7f + 0.3f * (depth - 0.4f)).toArgb()
        canvas.drawCircle(x * canvas.width, y * canvas.height, (2.2f * depth + 0.8f) * density, paint)
    }
}

/** Half the frames at half the size: flakes are soft and slow, and it leaves the GPU to the home screen. */
private class SnowView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private val flakes = Flakes()
    @Volatile private var thread: HandlerThread? = null

    init {
        setZOrderMediaOverlay(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.setFixedSize(WIDTH, HEIGHT)
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val worker = HandlerThread("snow").also { it.start() }
        thread = worker
        Handler(worker.looper).post {
            // Frame callbacks stop when the screen goes off, so nothing runs in standby.
            val frames = Choreographer.getInstance()
            frames.postFrameCallback(object : Choreographer.FrameCallback {
                var start = 0L
                var skip = false
                override fun doFrame(now: Long) {
                    if (thread !== worker) return
                    if (start == 0L) start = now
                    if (!skip) runCatching {
                        val canvas = holder.surface.lockHardwareCanvas()
                        try {
                            canvas.drawColor(0, PorterDuff.Mode.CLEAR)
                            flakes.draw(canvas, (now - start) / 1e9f, resources.displayMetrics.density * canvas.width / this@SnowView.width.coerceAtLeast(1))
                        } finally {
                            holder.surface.unlockCanvasAndPost(canvas)
                        }
                    }
                    skip = !skip
                    frames.postFrameCallback(this)
                }
            })
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    /** The surface is gone once this returns, so wait for a frame still being drawn; not long, this is the main thread. */
    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val worker = thread ?: return
        thread = null
        worker.quit()
        worker.join(200)
    }

    private companion object {
        const val WIDTH = 960
        const val HEIGHT = 540
    }
}
