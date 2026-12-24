package com.auramusic.player.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.auramusic.player.ui.theme.AuraPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class LyricCardStyle(val label: String) {
    CHAMELEON("Camaleón"),
    OBSIDIAN("Obsidiana"),
    IVORY("Editorial")
}

object LyricCardRenderer {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350

    fun renderLyricCardBitmap(
        songTitle: String,
        artistName: String,
        selectedLines: List<String>,
        artwork: Bitmap?,
        palette: AuraPalette,
        style: LyricCardStyle
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val accentArgb = palette.primaryAccent.toArgb()
        val ambientArgb = palette.ambientGlow.toArgb()
        val secondaryAmbientArgb = palette.secondaryAmbientGlow.toArgb()

        val isLight = style == LyricCardStyle.IVORY
        val bgBase = when (style) {
            LyricCardStyle.CHAMELEON -> 0xFF0E0E10.toInt()
            LyricCardStyle.OBSIDIAN -> 0xFF09090B.toInt()
            LyricCardStyle.IVORY -> 0xFFF2F0EA.toInt()
        }
        val primaryTextColor = if (isLight) 0xFF121214.toInt() else 0xFFF5F5F7.toInt()
        val secondaryTextColor = if (isLight) 0xFF5A5A62.toInt() else 0xFFA6A6B0.toInt()
        val mutedTextColor = if (isLight) 0xFF8A8A94.toInt() else 0xFF6E6E78.toInt()
        val barColor = when (style) {
            LyricCardStyle.CHAMELEON -> accentArgb
            LyricCardStyle.OBSIDIAN -> 0xFFF2F0EA.toInt()
            LyricCardStyle.IVORY -> 0xFF1A1A1E.toInt()
        }

        // 1. Solid base background
        canvas.drawColor(bgBase)

        // 2. Ambient / Editorial lighting
        if (style == LyricCardStyle.CHAMELEON) {
            val topGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    CARD_WIDTH * 0.22f,
                    CARD_HEIGHT * 0.16f,
                    CARD_WIDTH * 0.92f,
                    intArrayOf(
                        withAlpha(ambientArgb, 0.52f),
                        withAlpha(ambientArgb, 0.18f),
                        0x00000000
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), topGlow)

            val bottomGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    CARD_WIDTH * 0.84f,
                    CARD_HEIGHT * 0.86f,
                    CARD_WIDTH * 0.78f,
                    intArrayOf(
                        withAlpha(secondaryAmbientArgb, 0.36f),
                        withAlpha(secondaryAmbientArgb, 0.10f),
                        0x00000000
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bottomGlow)
        } else if (style == LyricCardStyle.OBSIDIAN) {
            val subtleVignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, CARD_HEIGHT.toFloat(),
                    0xFF141418.toInt(),
                    0xFF09090B.toInt(),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), subtleVignette)
        }

        // Subtle inner editorial frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 2f
            color = if (isLight) 0x1A000000 else 0x1AFFFFFF
        }
        canvas.drawRoundRect(
            RectF(42f, 42f, CARD_WIDTH - 42f, CARD_HEIGHT - 42f),
            36f,
            36f,
            framePaint
        )

        val marginX = 96f
        val headerTop = 108f
        val artSize = 148f

        // 3. Album Artwork (rounded square)
        val artRect = RectF(marginX, headerTop, marginX + artSize, headerTop + artSize)
        val artPath = Path().apply { addRoundRect(artRect, 24f, 24f, Path.Direction.CW) }

        if (artwork != null && !artwork.isRecycled) {
            canvas.save()
            canvas.clipPath(artPath)
            val srcSize = minOf(artwork.width, artwork.height)
            val srcLeft = (artwork.width - srcSize) / 2
            val srcTop = (artwork.height - srcSize) / 2
            val srcRect = android.graphics.Rect(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize)
            canvas.drawBitmap(artwork, srcRect, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLight) 0xFFE2DFD7.toInt() else 0xFF1C1C22.toInt()
            }
            canvas.drawRoundRect(artRect, 24f, 24f, placeholderPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = barColor
                textSize = 64f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("♪", artRect.centerX(), artRect.centerY() + 22f, notePaint)
        }

        // 4. Song Title & Artist beside Artwork
        val metaLeft = marginX + artSize + 34f
        val metaWidth = (CARD_WIDTH - marginX - metaLeft).toInt().coerceAtLeast(200)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryTextColor
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(songTitle.ifBlank { "Sin título" }, 0, songTitle.ifBlank { "Sin título" }.length, titlePaint, metaWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()

        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryTextColor
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val artistText = artistName.ifBlank { "Artista desconocido" }
        val artistLayout = StaticLayout.Builder
            .obtain(artistText, 0, artistText.length, artistPaint, metaWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(1)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()

        val totalMetaHeight = titleLayout.height + 10f + artistLayout.height
        val metaStartY = headerTop + (artSize - totalMetaHeight) / 2f

        canvas.save()
        canvas.translate(metaLeft, metaStartY)
        titleLayout.draw(canvas)
        canvas.translate(0f, titleLayout.height + 10f)
        artistLayout.draw(canvas)
        canvas.restore()

        // 5. Lyric Lines (auto-sized so 1-4 lines always fit cleanly with editorial presence)
        val cleanLines = selectedLines
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(4)
            .ifEmpty { listOf("♪") }

        val joinedLyrics = cleanLines.joinToString("\n\n")
        val lyricAreaTop = 340f
        val lyricAreaBottom = CARD_HEIGHT - 190f
        val availableHeight = (lyricAreaBottom - lyricAreaTop).toInt()
        val lyricLeft = marginX + 28f
        val lyricWidth = (CARD_WIDTH - marginX - lyricLeft).toInt()

        var fontSize = when {
            cleanLines.size == 1 && joinedLyrics.length < 48 -> 68f
            cleanLines.size <= 2 && joinedLyrics.length < 110 -> 58f
            cleanLines.size <= 3 -> 50f
            else -> 44f
        }

        var lyricLayout: StaticLayout
        while (true) {
            val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryTextColor
                textSize = fontSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            lyricLayout = StaticLayout.Builder
                .obtain(joinedLyrics, 0, joinedLyrics.length, lyricPaint, lyricWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(10f, 1.12f)
                .build()

            if (lyricLayout.height <= availableHeight || fontSize <= 28f) break
            fontSize -= 3f
        }

        val lyricStartY = lyricAreaTop + ((availableHeight - lyricLayout.height) / 2f).coerceAtLeast(0f)

        // Left editorial accent bar aligned to lyric block
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = barColor
        }
        canvas.drawRoundRect(
            RectF(marginX, lyricStartY + 8f, marginX + 8f, lyricStartY + lyricLayout.height - 8f),
            4f,
            4f,
            barPaint
        )

        canvas.save()
        canvas.translate(lyricLeft, lyricStartY)
        lyricLayout.draw(canvas)
        canvas.restore()

        // 6. Discreet Minimal Footer
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLight) 0x20000000 else 0x20FFFFFF
            strokeWidth = 2f
        }
        canvas.drawLine(marginX, CARD_HEIGHT - 148f, CARD_WIDTH - marginX, CARD_HEIGHT - 148f, dividerPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedTextColor
            textSize = 24f
            letterSpacing = 0.28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("AURA", marginX, CARD_HEIGHT - 96f, brandPaint)

        return bitmap
    }

    suspend fun saveLyricCardToGallery(
        context: Context,
        bitmap: Bitmap,
        songTitle: String
    ): Boolean = withContext(Dispatchers.IO) {
        val safeTitle = songTitle.replace(Regex("[^a-zA-Z0-9\\-_ ]"), "").trim().take(32).ifBlank { "Aura" }
        val fileName = "Aura_${safeTitle}_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Aura Music")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        runCatching {
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return@withContext false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun shareLyricCard(
        context: Context,
        bitmap: Bitmap,
        songTitle: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val outFile = File(dir, "aura_lyric_card.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, songTitle)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartir tarjeta de letra").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            true
        }.getOrDefault(false)
    }

    private fun withAlpha(argb: Int, alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return (argb and 0x00FFFFFF) or (alpha shl 24)
    }
}
