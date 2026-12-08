package com.geekulator.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily as AndroidFontFamily
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class CustomFontImportError {
    UNSUPPORTED_FORMAT,
    FILE_TOO_LARGE,
    CORRUPT_OR_INVALID_FONT,
    READ_FAILED,
}

sealed interface CustomFontImportResult {
    data class Success(
        val storedPath: String,
        val displayName: String,
    ) : CustomFontImportResult

    data class Failure(val error: CustomFontImportError) : CustomFontImportResult
}

/**
 * Pure format & binary magic-header validator for user-supplied font files
 * (`.ttf`, `.otf`, `.ttc`, `.otc`). Unit-testable on JVM without Android framework.
 */
object CustomFontValidator {
    const val MAX_FONT_FILE_BYTES: Long = 25L * 1024L * 1024L

    val SUPPORTED_EXTENSIONS: Set<String> = setOf("ttf", "otf", "ttc", "otc")

    fun extractSupportedExtension(fileName: String?): String? {
        if (fileName.isNullOrBlank()) return null
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "")
            .trim()
            .lowercase(Locale.US)
        return ext.takeIf { it in SUPPORTED_EXTENSIONS }
    }

    /**
     * Validates OpenType / TrueType / Collection 4-byte SFNT header magic:
     * - `00 01 00 00` or `true` -> TrueType (.ttf)
     * - `OTTO` -> OpenType CFF (.otf)
     * - `ttcf` -> TrueType / OpenType Font Collection (.ttc / .otc)
     */
    fun hasValidFontMagicHeader(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        val isTtfVersion = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val tag = String(byteArrayOf(header[0], header[1], header[2], header[3]), Charsets.US_ASCII)
        return isTtfVersion || tag == "OTTO" || tag == "ttcf" || tag == "true"
    }

    fun cleanDisplayName(fileName: String?): String {
        if (fileName.isNullOrBlank()) return "Custom"
        val base = fileName.substringAfterLast('/').substringBeforeLast('.').trim()
        return base.ifBlank { "Custom" }
    }
}

/**
 * Imports, validates, persists, and loads custom user font files with full Android system
 * fallback (so mathematical symbols and icons missing from the custom font render cleanly).
 */
object CustomFontManager {
    private const val FONTS_DIR = "custom_fonts"
    private const val SYSTEM_FALLBACK_FAMILY = "sans-serif"

    @Volatile
    private var cachedPath: String? = null

    @Volatile
    private var cachedLastModified: Long = -1L

    @Volatile
    private var cachedFamily: FontFamily? = null

    fun resolveCustomFontFamily(customFontPath: String?): FontFamily? {
        if (customFontPath.isNullOrBlank()) return null
        val file = File(customFontPath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val mod = file.lastModified()
        if (cachedPath == customFontPath && cachedLastModified == mod && cachedFamily != null) {
            return cachedFamily
        }
        val typeface = buildTypefaceWithSystemFallback(file) ?: return null
        val composeFamily = FontFamily(typeface)
        cachedPath = customFontPath
        cachedLastModified = mod
        cachedFamily = composeFamily
        return composeFamily
    }

    fun importFromUri(context: Context, uri: Uri): CustomFontImportResult {
        val rawName = queryDisplayName(context, uri)
        val ext = CustomFontValidator.extractSupportedExtension(rawName)
            ?: return CustomFontImportResult.Failure(CustomFontImportError.UNSUPPORTED_FORMAT)

        val fontsDir = File(context.filesDir, FONTS_DIR).apply { if (!exists()) mkdirs() }
        val tempFile = File(fontsDir, "import_temp.$ext")
        if (tempFile.exists()) tempFile.delete()

        try {
            var totalBytes = 0L
            val header = ByteArray(4)
            var headerRead = 0

            val opened = context.contentResolver.openInputStream(uri)
                ?: return CustomFontImportResult.Failure(CustomFontImportError.READ_FAILED)

            opened.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (headerRead < 4) {
                            val toCopy = minOf(4 - headerRead, read)
                            System.arraycopy(buffer, 0, header, headerRead, toCopy)
                            headerRead += toCopy
                        }
                        totalBytes += read
                        if (totalBytes > CustomFontValidator.MAX_FONT_FILE_BYTES) {
                            output.close()
                            tempFile.delete()
                            return CustomFontImportResult.Failure(CustomFontImportError.FILE_TOO_LARGE)
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }

            if (totalBytes <= 4L || !CustomFontValidator.hasValidFontMagicHeader(header)) {
                tempFile.delete()
                return CustomFontImportResult.Failure(CustomFontImportError.UNSUPPORTED_FORMAT)
            }

            // Validate that Android can actually parse & build a real Typeface from this file
            val validatedTypeface = buildTypefaceWithSystemFallback(tempFile)
            if (validatedTypeface == null) {
                tempFile.delete()
                return CustomFontImportResult.Failure(CustomFontImportError.CORRUPT_OR_INVALID_FONT)
            }

            // Replace any previous custom font file atomically
            fontsDir.listFiles()?.forEach { existing ->
                if (existing != tempFile && existing.name.startsWith("user_custom_font")) {
                    existing.delete()
                }
            }
            val finalFile = File(fontsDir, "user_custom_font_${System.currentTimeMillis()}.$ext")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            // Warm cache immediately
            val composeFamily = FontFamily(validatedTypeface)
            cachedPath = finalFile.absolutePath
            cachedLastModified = finalFile.lastModified()
            cachedFamily = composeFamily

            return CustomFontImportResult.Success(
                storedPath = finalFile.absolutePath,
                displayName = CustomFontValidator.cleanDisplayName(rawName),
            )
        } catch (_: SecurityException) {
            tempFile.delete()
            return CustomFontImportResult.Failure(CustomFontImportError.READ_FAILED)
        } catch (_: Exception) {
            tempFile.delete()
            return CustomFontImportResult.Failure(CustomFontImportError.CORRUPT_OR_INVALID_FONT)
        }
    }

    /**
     * Builds an Android [Typeface] from `.ttf`, `.otf`, `.ttc`, or `.otc` while preserving
     * Android's full `sans-serif` fallback chain for missing math symbols and icons.
     */
    private fun buildTypefaceWithSystemFallback(file: File): Typeface? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val isCollection = file.extension.lowercase(Locale.US) in setOf("ttc", "otc")
                val fontBuilder = Font.Builder(file)
                if (isCollection) {
                    fontBuilder.setTtcIndex(0)
                }
                val font = fontBuilder.build()
                val family = AndroidFontFamily.Builder(font).build()
                Typeface.CustomFallbackBuilder(family)
                    .setSystemFallback(SYSTEM_FALLBACK_FAMILY)
                    .build()
            } else {
                val isCollection = file.extension.lowercase(Locale.US) in setOf("ttc", "otc")
                val builder = Typeface.Builder(file)
                    .setFallback(SYSTEM_FALLBACK_FAMILY)
                if (isCollection) {
                    builder.setTtcIndex(0)
                }
                val tf = builder.build()
                // On API 26-28, Typeface.Builder returns null or DEFAULT on corrupt font
                if (tf == null || tf == Typeface.DEFAULT) null else tf
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to path segment fallback
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
