package com.wideostudiya.app

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as GCanvas
import android.graphics.Color as GColor
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext



enum class Sablon(val at: String, val ilki: String, val ilki2: String) {
    TEKST("Tekst", "Salam!\nBu wideo telefonymda ýasaldy\nInternetsiz işleýär", ""),
    SOYGI("Söýgi", "Seni söýýärin", "Hemişelik seniňki"),
    DOGLAN("Doglan gün", "Doglan gün gutly bolsun!", "Adyňy ýaz"),
    SLAYD("Slaýdşou", "Ýatlamalarym", "")
}

class Palitra(val at: String, val c1: Int, val c2: Int, val tekst: Int)

class Parametrler(
    val sablon: Sablon,
    val tekst: String,
    val tekst2: String,
    val palitra: Palitra,
    val suratlar: List<Bitmap>
)

val PALITRALAR = listOf(
    Palitra("Pembe", 0xFFFF6FA5.toInt(), 0xFF8E2DE2.toInt(), GColor.WHITE),
    Palitra("Gije", 0xFF0F2027.toInt(), 0xFF2C5364.toInt(), GColor.WHITE),
    Palitra("Gün", 0xFFFF9966.toInt(), 0xFFFF5E62.toInt(), GColor.WHITE),
    Palitra("Ýaşyl", 0xFF11998E.toInt(), 0xFF38EF7D.toInt(), GColor.WHITE),
    Palitra("Altyn", 0xFFFDC830.toInt(), 0xFFF37335.toInt(), 0xFF222222.toInt()),
    Palitra("Gara", 0xFF000000.toInt(), 0xFF434343.toInt(), GColor.WHITE)
)

/** Kadr çyzýan klas. Her çyzyjy (preview/enkoder) öz nusgasyny ulanýar. */
class Cizgi {
    private val bg = Paint()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val path = Path()
    private val ren = intArrayOf(
        0xFFFFD93D.toInt(), 0xFFFF6B6B.toInt(), 0xFF6BCB77.toInt(),
        0xFF4D96FF.toInt(), 0xFFFF9F1C.toInt(), 0xFFC77DFF.toInt()
    )

    fun kadr(c: GCanvas, w: Int, h: Int, t: Float, dur: Float, prm: Parametrler) {
        when (prm.sablon) {
            Sablon.TEKST -> tekstSahna(c, w, h, t, dur, prm)
            Sablon.SOYGI -> soygiSahna(c, w, h, t, prm)
            Sablon.DOGLAN -> doglanSahna(c, w, h, t, prm)
            Sablon.SLAYD -> slaydSahna(c, w, h, t, dur, prm)
        }
        // ahyrynda gara reňke ýuwaş solmak
        val a = smooth((t - (dur - 0.4f)) / 0.4f)
        if (a > 0f) {
            p.shader = null
            p.color = GColor.argb((255 * a).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
    }

    // ---------- sahnalar ----------

    private fun tekstSahna(c: GCanvas, w: Int, h: Int, t: Float, dur: Float, prm: Parametrler) {
        fon(c, w, h, t, prm.palitra)
        halkalar(c, w, h, t)
        val ls = prm.tekst.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("...") }
        val seg = dur / ls.size
        val i = min((t / seg).toInt(), ls.size - 1)
        val lt = t - i * seg
        val a1 = smooth(lt / 0.6f)
        val a2 = if (i == ls.size - 1) 1f else 1f - smooth((lt - (seg - 0.5f)) / 0.5f)
        val m = min(w, h).toFloat()
        yaz(c, ls[i], w / 2f, h / 2f + (1f - a1) * m * 0.08f, w * 0.84f, m * 0.09f, prm.palitra.tekst, min(a1, a2))
        if (prm.tekst2.isNotBlank()) {
            yaz(c, prm.tekst2, w / 2f, h * 0.88f, w * 0.8f, m * 0.045f, prm.palitra.tekst, smooth((t - 1f) / 0.8f) * 0.85f)
        }
    }

    private fun soygiSahna(c: GCanvas, w: Int, h: Int, t: Float, prm: Parametrler) {
        fon(c, w, h, t, prm.palitra)
        val m = min(w, h).toFloat()
        for (i in 0 until 22) {
            val s = (0.04f + rnd(i, 4) * 0.08f) * m
            val sp = 0.05f + rnd(i, 2) * 0.09f
            val f = (t * sp + rnd(i, 3)) % 1f
            val y = h * (1.1f - f * 1.25f)
            val x = rnd(i, 1) * w + sin(t * 1.4f + i) * s
            p.shader = null
            p.color = GColor.argb((60 + rnd(i, 5) * 90).toInt(), 255, 255, 255)
            yurek(c, x, y, s)
        }
        val a = smooth(t / 1.2f)
        val puls = 1f + 0.05f * sin(t * 3.5f)
        p.shader = null
        p.color = GColor.argb((50 * a).toInt(), 255, 255, 255)
        yurek(c, w / 2f, h * 0.42f, m * 0.45f * puls)
        yaz(c, prm.tekst, w / 2f, h * 0.45f, w * 0.78f, m * 0.1f, prm.palitra.tekst, a, puls)
        if (prm.tekst2.isNotBlank()) {
            yaz(c, prm.tekst2, w / 2f, h * 0.78f, w * 0.8f, m * 0.05f, prm.palitra.tekst, smooth((t - 1.5f) / 0.8f) * 0.9f)
        }
    }

    private fun doglanSahna(c: GCanvas, w: Int, h: Int, t: Float, prm: Parametrler) {
        fon(c, w, h, t, prm.palitra)
        val m = min(w, h).toFloat()
        // şarlar
        for (i in 0 until 5) {
            val bx = (i + 0.5f) / 5f * w + sin(t * 0.9f + i * 1.7f) * m * 0.03f
            val f = (t * 0.07f + rnd(i, 7)) % 1f
            val by = h * (1.15f - f * 1.4f)
            val bw = m * 0.07f
            val bh = bw * 1.25f
            p.shader = null
            p.color = ren[(i + 2) % ren.size]
            c.drawOval(bx - bw, by - bh, bx + bw, by + bh, p)
            p.color = GColor.argb(130, 255, 255, 255)
            p.style = Paint.Style.STROKE
            p.strokeWidth = m * 0.004f
            c.drawLine(bx, by + bh, bx + sin(t * 2f + i) * bw * 0.4f, by + bh * 2.6f, p)
            p.style = Paint.Style.FILL
        }
        // konfetti
        for (i in 0 until 70) {
            val x = rnd(i, 1) * w + sin(t * 2f + i) * w * 0.02f
            val f = (t * (0.12f + rnd(i, 2) * 0.22f) + rnd(i, 3)) % 1f
            val y = (f * 1.1f - 0.05f) * h
            val s = (0.012f + rnd(i, 4) * 0.018f) * m
            p.color = ren[i % ren.size]
            c.save()
            c.translate(x, y)
            c.rotate(t * (90f + rnd(i, 5) * 300f) + i * 20f)
            c.drawRect(-s, -s * 0.5f, s, s * 0.5f, p)
            c.restore()
        }
        val k = backOut(t / 1.0f) * (1f + 0.03f * sin(t * 4f))
        yaz(c, prm.tekst, w / 2f, h * 0.42f, w * 0.82f, m * 0.1f, prm.palitra.tekst, smooth(t / 0.4f), k)
        if (prm.tekst2.isNotBlank()) {
            yaz(c, prm.tekst2, w / 2f, h * 0.62f, w * 0.8f, m * 0.08f, prm.palitra.tekst,
                smooth((t - 0.8f) / 0.3f), backOut((t - 0.8f) / 0.8f))
        }
    }

    private fun slaydSahna(c: GCanvas, w: Int, h: Int, t: Float, dur: Float, prm: Parametrler) {
        val m = min(w, h).toFloat()
        if (prm.suratlar.isEmpty()) {
            fon(c, w, h, t, prm.palitra)
            yaz(c, "Suratlary saýla", w / 2f, h / 2f, w * 0.8f, m * 0.08f, prm.palitra.tekst, 1f)
            return
        }
        c.drawColor(GColor.BLACK)
        val n = prm.suratlar.size
        val seg = dur / n
        val i = min((t / seg).toInt(), n - 1)
        val lt = t - i * seg
        if (i > 0 && lt < 0.7f) suret(c, prm.suratlar[i - 1], w, h, 1.08f, 1f)
        suret(c, prm.suratlar[i], w, h, 1f + 0.08f * clamp01(lt / seg), smooth(lt / 0.7f))
        if (prm.tekst.isNotBlank()) {
            val y0 = h * 0.65f
            p.shader = LinearGradient(0f, y0, 0f, h.toFloat(), 0, 0xAA000000.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, y0, w.toFloat(), h.toFloat(), p)
            p.shader = null
            yaz(c, prm.tekst, w / 2f, h * 0.9f, w * 0.84f, m * 0.06f, GColor.WHITE, smooth(t / 1f))
        }
    }

    // ---------- kömekçiler ----------

    private fun fon(c: GCanvas, w: Int, h: Int, t: Float, pal: Palitra) {
        val ang = t * 0.4f
        val dx = cos(ang) * w * 0.5f
        val dy = sin(ang) * h * 0.5f
        bg.shader = LinearGradient(w / 2f - dx, h / 2f - dy, w / 2f + dx, h / 2f + dy,
            pal.c1, pal.c2, Shader.TileMode.MIRROR)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
    }

    private fun halkalar(c: GCanvas, w: Int, h: Int, t: Float) {
        val m = min(w, h).toFloat()
        p.shader = null
        p.color = GColor.argb(28, 255, 255, 255)
        for (i in 0 until 8) {
            val cx = rnd(i, 1) * w + sin(t * 0.5f + i) * w * 0.05f
            val cy = rnd(i, 2) * h + cos(t * 0.4f + i) * h * 0.03f
            c.drawCircle(cx, cy, (0.08f + rnd(i, 3) * 0.18f) * m, p)
        }
    }

    private fun yurek(c: GCanvas, cx: Float, cy: Float, s: Float) {
        path.reset()
        path.moveTo(cx, cy + s * 0.5f)
        path.cubicTo(cx - s * 1.0f, cy, cx - s * 0.55f, cy - s * 0.85f, cx, cy - s * 0.3f)
        path.cubicTo(cx + s * 0.55f, cy - s * 0.85f, cx + s * 1.0f, cy, cx, cy + s * 0.5f)
        path.close()
        c.drawPath(path, p)
    }

    private fun suret(c: GCanvas, b: Bitmap, w: Int, h: Int, zoom: Float, alpha: Float) {
        val s = max(w / b.width.toFloat(), h / b.height.toFloat()) * zoom
        p.shader = null
        p.alpha = (255 * clamp01(alpha)).toInt()
        c.save()
        c.translate(w / 2f, h / 2f)
        c.scale(s, s)
        c.translate(-b.width / 2f, -b.height / 2f)
        c.drawBitmap(b, 0f, 0f, p)
        c.restore()
        p.alpha = 255
    }

    private fun yaz(
        c: GCanvas, s: String, cx: Float, cy: Float, gen: Float, size: Float,
        color: Int, alpha: Float, scale: Float = 1f
    ) {
        if (s.isBlank() || alpha <= 0f || scale <= 0f) return
        tp.textSize = size
        tp.color = color
        tp.alpha = (255 * clamp01(alpha)).toInt()
        tp.setShadowLayer(size * 0.08f, 0f, size * 0.04f, GColor.argb((90 * clamp01(alpha)).toInt(), 0, 0, 0))
        val l = StaticLayout.Builder.obtain(s, 0, s.length, tp, gen.toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        c.save()
        c.translate(cx, cy)
        c.scale(scale, scale)
        c.translate(-l.width / 2f, -l.height / 2f)
        l.draw(c)
        c.restore()
    }

    private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
    private fun smooth(x: Float): Float { val t = clamp01(x); return t * t * (3f - 2f * t) }
    private fun backOut(x: Float): Float {
        val t = clamp01(x) - 1f
        val s = 1.70158f
        return t * t * ((s + 1f) * t + s) + 1f
    }
    private fun rnd(i: Int, k: Int): Float {
        var x = i * 374761393 + k * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return (x and 0xFFFF) / 65535f
    }
}



object VideoMaker {
    /** Kadrlary çyzyp H.264 .mp4 faýla ýazýar. Fon thread-de çagyrmaly. */
    fun yasa(
        w0: Int, h0: Int, fps: Int, sek: Int, fayl: File,
        progress: (Float) -> Unit,
        ciz: (GCanvas, Float) -> Unit
    ) {
        val w = w0 and 1.inv()
        val h = h0 and 1.inv()
        val fmt = MediaFormat.createVideoFormat("video/avc", w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val enc = MediaCodec.createEncoderByType("video/avc")
        val mux = MediaMuxer(fayl.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var surf: Surface? = null
        var iz = -1
        var basladi = false
        var baz = -1L
        val info = MediaCodec.BufferInfo()

        fun bosat(son: Boolean) {
            if (son) enc.signalEndOfInputStream()
            while (true) {
                val i = enc.dequeueOutputBuffer(info, if (son) 10_000L else 0L)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (son) continue else return
                }
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    iz = mux.addTrack(enc.outputFormat)
                    mux.start()
                    basladi = true
                    continue
                }
                if (i < 0) continue
                val buf = enc.getOutputBuffer(i)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && basladi) {
                    if (baz < 0) baz = info.presentationTimeUs
                    info.presentationTimeUs -= baz
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    mux.writeSampleData(iz, buf, info)
                }
                enc.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }

        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surf = enc.createInputSurface()
            enc.start()

            val jemi = fps * sek
            val t0 = System.nanoTime()
            for (n in 0 until jemi) {
                val c = surf.lockCanvas(null)
                try {
                    ciz(c, n / fps.toFloat())
                } finally {
                    surf.unlockCanvasAndPost(c)
                }
                bosat(false)
                progress((n + 1f) / jemi)
                val indiki = t0 + (n + 1) * 1_000_000_000L / fps
                val d = (indiki - System.nanoTime()) / 1_000_000L
                if (d > 0) Thread.sleep(d)
            }
            bosat(true)
        } finally {
            runCatching { enc.stop() }
            runCatching { enc.release() }
            runCatching { surf?.release() }
            if (basladi) runCatching { mux.stop() }
            runCatching { mux.release() }
        }
    }
}



object Saver {
    /** Wideony Movies/WideoStudiya bukjasyna (galereýa) göçürýär. */
    fun galereya(ctx: Context, src: File): Uri {
        val ady = "Wideo_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val v = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, ady)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/WideoStudiya")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val r = ctx.contentResolver
        val uri = r.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v)
            ?: error("Faýl döredip bolmady")
        r.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
        v.clear()
        v.put(MediaStore.Video.Media.IS_PENDING, 0)
        r.update(uri, v, null, null)
        return uri
    }
}



class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) { Ekran() }
        }
    }
}

private class Olcek(val at: String, val w: Int, val h: Int)

private val OLCEGLER = listOf(
    Olcek("9:16", 720, 1280),
    Olcek("1:1", 720, 720),
    Olcek("16:9", 1280, 720)
)

private fun suratYukle(ctx: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val m = maxOf(info.size.width, info.size.height)
        if (m > 1280) {
            val k = 1280f / m
            d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
        }
    }
}.getOrNull()

@Composable
fun Ekran() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var sablon by remember { mutableStateOf(Sablon.TEKST) }
    var tekst by remember { mutableStateOf(Sablon.TEKST.ilki) }
    var tekst2 by remember { mutableStateOf(Sablon.TEKST.ilki2) }
    var palIdx by remember { mutableIntStateOf(0) }
    var sek by remember { mutableFloatStateOf(10f) }
    var olcegIdx by remember { mutableIntStateOf(0) }
    var suratlar by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var netije by remember { mutableStateOf<Uri?>(null) }
    var habar by remember { mutableStateOf("") }
    var prevT by remember { mutableFloatStateOf(0f) }

    val olcek = OLCEGLER[olcegIdx]
    val rendering = progress >= 0f

    // Preview aýlawy (ýasalýan wagty durýar)
    LaunchedEffect(rendering) {
        if (!rendering) {
            var t0 = -1L
            while (true) {
                androidx.compose.runtime.withFrameNanos { n ->
                    if (t0 < 0) t0 = n
                    prevT = ((n - t0) / 1_000_000_000f) % maxOf(sek, 1f)
                }
            }
        }
    }

    val saylayjy = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val list = withContext(Dispatchers.IO) { uris.take(12).mapNotNull { suratYukle(ctx, it) } }
                suratlar = list
            }
        }
    }

    val cizgi = remember { Cizgi() }
    val prm = Parametrler(sablon, tekst, tekst2, PALITRALAR[palIdx], suratlar)

    Column(
        Modifier
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Wideo Studiýa", fontSize = 24.sp, fontWeight = FontWeight.Bold)

        // Preview
        val ratio = olcek.w.toFloat() / olcek.h
        val frac = if (ratio < 0.8f) 0.5f else if (ratio < 1.2f) 0.7f else 1f
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth(frac).aspectRatio(ratio)) {
                val s = size.width / olcek.w
                drawIntoCanvas { cv ->
                    val nc = cv.nativeCanvas
                    nc.save()
                    nc.scale(s, s)
                    nc.clipRect(0f, 0f, olcek.w.toFloat(), olcek.h.toFloat())
                    cizgi.kadr(nc, olcek.w, olcek.h, prevT, sek, prm)
                    nc.restore()
                }
            }
        }

        Text("Şablon", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sablon.values().forEach { s ->
                FilterChip(
                    selected = sablon == s,
                    onClick = { sablon = s; tekst = s.ilki; tekst2 = s.ilki2 },
                    label = { Text(s.at) }
                )
            }
        }

        OutlinedTextField(
            value = tekst, onValueChange = { tekst = it },
            label = { Text(if (sablon == Sablon.TEKST) "Tekst (her setir aýry sahna)" else "Esasy tekst") },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = tekst2, onValueChange = { tekst2 = it },
            label = { Text("Aşaky tekst / at") },
            modifier = Modifier.fillMaxWidth()
        )

        if (sablon == Sablon.SLAYD) {
            OutlinedButton(onClick = { saylayjy.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text("Suratlary saýla (${suratlar.size})")
            }
        }

        Text("Reňk", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PALITRALAR.forEachIndexed { i, pal ->
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(pal.c1), Color(pal.c2))))
                        .border(if (i == palIdx) 3.dp else 0.dp, Color(0xFF222222), CircleShape)
                        .clickable { palIdx = i }
                )
            }
        }

        Text("Ölçeg", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OLCEGLER.forEachIndexed { i, o ->
                FilterChip(
                    selected = olcegIdx == i,
                    onClick = { olcegIdx = i },
                    label = { Text("${o.at}  (${o.w}×${o.h})") }
                )
            }
        }

        Text("Wagt: ${sek.toInt()} sek", fontWeight = FontWeight.SemiBold)
        Slider(value = sek, onValueChange = { sek = it }, valueRange = 5f..30f, steps = 24)

        Button(
            enabled = !rendering,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                netije = null
                habar = ""
                progress = 0f
                val act = ctx as? Activity
                act?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val w = olcek.w
                val h = olcek.h
                val dur = sek.toInt()
                val p2 = Parametrler(sablon, tekst, tekst2, PALITRALAR[palIdx], suratlar)
                scope.launch {
                    val f = File(ctx.cacheDir, "wideo_tmp.mp4")
                    val r = withContext(Dispatchers.IO) {
                        runCatching {
                            val cz = Cizgi()
                            VideoMaker.yasa(w, h, 30, dur, f, { progress = it }) { cv, t ->
                                cz.kadr(cv, w, h, t, dur.toFloat(), p2)
                            }
                            Saver.galereya(ctx, f)
                        }
                    }
                    f.delete()
                    r.onSuccess {
                        netije = it
                        habar = "Taýýar! Movies/WideoStudiya bukjasyna ýazyldy."
                    }.onFailure {
                        habar = "Säwlik: ${it.message}"
                    }
                    progress = -1f
                    act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        ) { Text(if (rendering) "Ýasalýar… ${(progress * 100).toInt()}%" else "Wideo ýasa") }

        if (rendering) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text("Ekrany ýapma, wideo real wagtda ýazylýar.", fontSize = 12.sp)
        }

        if (habar.isNotEmpty()) Text(habar)

        netije?.let { uri ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(i, "Paýlaş"))
                }) { Text("Paýlaş") }
                OutlinedButton(onClick = {
                    val i = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(i)
                }) { Text("Aç") }
            }
        }
    }
}
