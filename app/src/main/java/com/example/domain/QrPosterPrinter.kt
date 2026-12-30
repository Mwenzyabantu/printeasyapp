package com.example.domain

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import com.example.data.ShopEntity
import java.io.File
import java.io.FileOutputStream

/**
 * Generates, prints, and saves a ready-to-hang A4 counter poster directly through
 * Android's Print Framework and zero-permission MediaStore gallery export.
 */
object QrPosterPrinter {

    fun printPoster(context: Context, shop: ShopEntity, targetUrl: String, isOfflineLan: Boolean): Boolean {
        val qrBitmap = QrCodeGenerator.generate(targetUrl, 520) ?: return false
        val printManager = context.getSystemService(PrintManager::class.java) ?: return false

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("PrintEasy_QR_${shop.shopCode}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?,
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("No destination available")
                    return
                }
                val doc = PdfDocument()
                try {
                    // A4 points (595 x 842)
                    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                    val page = doc.startPage(pageInfo)
                    drawPoster(page.canvas, shop, targetUrl, isOfflineLan, qrBitmap)
                    doc.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                } finally {
                    doc.close()
                }
            }
        }

        return runCatching {
            printManager.print("Print Easy QR Poster", adapter, null)
        }.isSuccess
    }

    /**
     * Renders the counter QR poster at 2x resolution (1190 × 1684 PNG) for crisp wall printing.
     */
    fun renderPosterBitmap(shop: ShopEntity, targetUrl: String, isOfflineLan: Boolean): Bitmap? {
        val qrBitmap = QrCodeGenerator.generate(targetUrl, 760) ?: return null
        val scale = 2f
        val bmp = Bitmap.createBitmap((595 * scale).toInt(), (842 * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        drawPoster(canvas, shop, targetUrl, isOfflineLan, qrBitmap)
        return bmp
    }

    /**
     * Saves the high-res PNG QR poster to the device Gallery (Pictures/PrintEasy) with zero
     * storage permissions on Android 10+, falling back to app Pictures directory on older APIs.
     */
    fun saveQrPosterToGallery(
        context: Context,
        shop: ShopEntity,
        targetUrl: String,
        isOfflineLan: Boolean,
    ): Result<String> = runCatching {
        val bmp = renderPosterBitmap(shop, targetUrl, isOfflineLan)
            ?: throw IllegalStateException("Could not generate QR image.")
        val fileName = "PrintEasy_QR_${shop.shopCode.ifBlank { "shop" }}_${System.currentTimeMillis()}.png"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PrintEasy")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gallery storage unavailable.")
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("Failed to encode QR image.")
                    }
                } ?: throw IllegalStateException("Could not write QR image.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved to Pictures/PrintEasy"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "PrintEasy").apply { mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                "Saved QR image to ${file.name}"
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun drawPoster(
        canvas: Canvas,
        shop: ShopEntity,
        url: String,
        isOfflineLan: Boolean,
        qr: android.graphics.Bitmap,
    ) {
        canvas.drawColor(Color.WHITE)

        val primaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D4ED8") }
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        // Top cobalt header band
        canvas.drawRect(0f, 0f, 595f, 130f, primaryPaint)
        val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val headerSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(shop.name, 297.5f, 68f, headerTitle)
        canvas.drawText(
            if (isOfflineLan) "Scan to Print • Shop Wi-Fi (0 Data)" else "Scan to Print • Auto-Uses Shop Wi-Fi or Online",
            297.5f,
            102f,
            headerSub,
        )

        // Centered QR box
        canvas.drawRoundRect(117.5f, 175f, 477.5f, 535f, 24f, 24f, borderPaint)
        val dst = android.graphics.Rect(142, 200, 453, 511)
        canvas.drawBitmap(qr, null, dst, null)

        // Instructions
        inkPaint.textAlign = Paint.Align.CENTER
        inkPaint.textSize = 22f
        inkPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("Shop Code: ${shop.shopCode}", 297.5f, 580f, inkPaint)

        mutedPaint.textAlign = Paint.Align.CENTER
        mutedPaint.textSize = 14f
        canvas.drawText(url, 297.5f, 608f, mutedPaint)

        inkPaint.textSize = 16f
        inkPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("1. Open your phone camera & scan the QR code above", 297.5f, 656f, inkPaint)
        canvas.drawText("2. Upload your PDF or image & pick B&W / Color / Binding", 297.5f, 684f, inkPaint)
        canvas.drawText("3. Show your 4-digit Pickup Code at the counter", 297.5f, 712f, inkPaint)

        // Rates strip
        val ratesPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawLine(70f, 748f, 525f, 748f, borderPaint)
        canvas.drawText(
            "B&W: ${PricingEngine.formatKwacha(shop.priceBw)}/pg   •   Color: ${PricingEngine.formatKwacha(shop.priceColor)}/pg   •   Binding: ${PricingEngine.formatKwacha(shop.bindingPrice)}",
            297.5f,
            782f,
            ratesPaint,
        )

        mutedPaint.textSize = 12f
        canvas.drawText("Powered by Print Easy  •  ${shop.location}", 297.5f, 816f, mutedPaint)
    }
}
