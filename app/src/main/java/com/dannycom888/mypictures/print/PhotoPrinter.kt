package com.dannycom888.mypictures.print

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.bumptech.glide.Glide
import com.dannycom888.mypictures.R
import java.io.FileOutputStream
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * Prints the current photo through the system PrintManager (printer or
 * "Save as PDF"), same approach as My Notepad v1.0.7's printing: hand
 * the system a PrintDocumentAdapter and let it drive the flow.
 * The bitmap is scaled FIT (whole image on the page, never cropped /
 * truncated). Photos only — the viewer never calls this for videos.
 */
object PhotoPrinter {

    fun print(context: Context, photoUri: Uri, displayName: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.UNKNOWN_PORTRAIT)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        manager.print(displayName, PhotoPrintAdapter(context, photoUri, displayName), attrs)
    }

    private class PhotoPrintAdapter(
        private val context: Context,
        private val photoUri: Uri,
        private val jobName: String,
    ) : PrintDocumentAdapter() {

        @Volatile private var bitmap: Bitmap? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            thread(name = "print-load") {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return@thread
                }
                if (bitmap == null) {
                    bitmap = runCatching {
                        Glide.with(context.applicationContext)
                            .asBitmap()
                            .load(photoUri)
                            .submit()
                            .get()
                    }.getOrNull()
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            thread(name = "print-write") {
                val bmp = bitmap
                if (bmp == null) {
                    callback.onWriteFailed(context.getString(R.string.print_load_failed))
                    return@thread
                }
                try {
                    val pdf = android.graphics.pdf.PdfDocument()
                    // Page size comes from a standard photo-friendly default;
                    // the print service re-scales to the chosen paper.
                    val pageInfo = android.graphics.pdf.PdfDocument.PageInfo
                        .Builder(2480, 3508, 1).create()
                    val page = pdf.startPage(pageInfo)
                    drawFit(page.canvas, bmp, pageInfo.pageWidth.toFloat(), pageInfo.pageHeight.toFloat())
                    pdf.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
                    pdf.close()
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: context.getString(R.string.print_failed))
                }
            }
        }

        /** Scale the whole bitmap to fit inside the page, centered. No cropping. */
        private fun drawFit(canvas: Canvas, bmp: Bitmap, pageW: Float, pageH: Float) {
            val scale = min(pageW / bmp.width, pageH / bmp.height)
            val w = bmp.width * scale
            val h = bmp.height * scale
            val left = (pageW - w) / 2f
            val top = (pageH - h) / 2f
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), paint)
        }
    }
}
