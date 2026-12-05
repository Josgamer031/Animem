package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.example.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.min

object ProfilePinHelper {
    private val pinRegex = Regex("""^\d{4}$""")
    private val sha256HexRegex = Regex("""^[a-f0-9]{64}$""")

    fun isValidPin(pin: String): Boolean = pinRegex.matches(pin.trim())

    fun isValidPinHash(hash: String): Boolean =
        hash.isBlank() || sha256HexRegex.matches(hash)

    fun hashPin(profileId: String, pin: String): String {
        val cleanPin = pin.trim()
        require(isValidPin(cleanPin)) { "El PIN debe tener exactamente 4 dígitos numéricos." }
        val cleanId = profileId.trim().ifBlank { ProfileStore.DEFAULT_PROFILE_ID }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("kitsune_profile_pin_v1:$cleanId:$cleanPin".toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    fun verifyPin(profile: UserProfile, candidatePin: String): Boolean {
        if (!profile.hasPin) return true
        val cleanCandidate = candidatePin.trim()
        if (!isValidPin(cleanCandidate)) return false
        val candidateHash = hashPin(profile.id, cleanCandidate)
        return MessageDigest.isEqual(
            profile.pinHash.lowercase().toByteArray(Charsets.UTF_8),
            candidateHash.toByteArray(Charsets.UTF_8)
        )
    }
}

object ProfileAvatarStorage {
    private const val AVATAR_DIR = "profile_avatars"
    private const val TARGET_SIZE_PX = 512
    private const val CLOUD_AVATAR_SIZE_PX = 160
    private const val CLOUD_AVATAR_MAX_BASE64_CHARS = 75_000
    const val CLOUD_AVATAR_RULE_MAX_CHARS = 90_000
    private val base64Regex = Regex("""^[A-Za-z0-9+/=]+$""")

    fun isValidCloudAvatarData(data: String): Boolean {
        val clean = data.trim()
        return clean.isEmpty() || (clean.length <= CLOUD_AVATAR_RULE_MAX_CHARS && base64Regex.matches(clean))
    }

    fun encodeExistingAvatarToCloudData(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isBlank()) return ""
        val file = File(cleanPath)
        if (!file.exists() || !file.isFile) return ""
        return runCatching {
            val decoded = BitmapFactory.decodeFile(cleanPath) ?: return@runCatching ""
            val smallSquare = cropAndScaleSquare(decoded, CLOUD_AVATAR_SIZE_PX)
            if (smallSquare !== decoded) {
                decoded.recycle()
            }
            val encoded = try {
                var best = ""
                for (quality in listOf(76, 62, 48, 35)) {
                    val baos = java.io.ByteArrayOutputStream()
                    smallSquare.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val candidate = android.util.Base64.encodeToString(
                        baos.toByteArray(),
                        android.util.Base64.NO_WRAP
                    )
                    if (candidate.length <= CLOUD_AVATAR_MAX_BASE64_CHARS) {
                        best = candidate
                        break
                    }
                }
                best
            } finally {
                smallSquare.recycle()
            }
            encoded
        }.getOrDefault("")
    }

    fun decodeCloudAvatarBytes(data: String): ByteArray? {
        val clean = data.trim()
        if (clean.isBlank() || !isValidCloudAvatarData(clean)) return null
        return runCatching {
            android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
                .takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun materializeCloudAvatar(
        context: Context,
        profileId: String,
        cloudData: String
    ): String {
        val bytes = decodeCloudAvatarBytes(cloudData) ?: return ""
        return runCatching {
            val dir = File(context.filesDir, AVATAR_DIR).apply { mkdirs() }
            val safeHint = profileId.replace(Regex("""[^a-zA-Z0-9_-]"""), "").take(16).ifBlank { "p" }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .take(6)
                .joinToString("") { "%02x".format(it) }
            val outFile = File(dir, "cloud_${safeHint}_${hash}.jpg")
            if (!outFile.exists() || outFile.length() == 0L) {
                FileOutputStream(outFile).use { stream ->
                    stream.write(bytes)
                }
            }
            outFile.absolutePath
        }.getOrDefault("")
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        profileHint: String = "custom"
    ): String? = withContext(Dispatchers.IO) {
        try {
            val rawBitmap = decodeScaledBitmap(context, uri) ?: return@withContext null
            val squareBitmap = cropAndScaleSquare(rawBitmap, TARGET_SIZE_PX)
            if (squareBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }

            val dir = File(context.filesDir, AVATAR_DIR).apply { mkdirs() }
            val safeHint = profileHint.replace(Regex("""[^a-zA-Z0-9_-]"""), "").take(16).ifBlank { "p" }
            val outFile = File(dir, "avatar_${safeHint}_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { stream ->
                squareBitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            }
            squareBitmap.recycle()
            outFile.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun isManagedAvatarFile(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        val dir = File(context.filesDir, AVATAR_DIR)
        return runCatching {
            File(path).canonicalPath.startsWith(dir.canonicalPath + File.separator)
        }.getOrDefault(false)
    }

    fun deleteLocalAvatar(context: Context, path: String) {
        if (!isManagedAvatarFile(context, path)) return
        runCatching {
            val file = File(path)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val minDim = min(info.size.width, info.size.height).coerceAtLeast(1)
                if (minDim > TARGET_SIZE_PX) {
                    val scale = TARGET_SIZE_PX.toFloat() / minDim.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val minDim = min(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        if (minDim > TARGET_SIZE_PX) {
            while (minDim / (sampleSize * 2) >= TARGET_SIZE_PX) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun cropAndScaleSquare(source: Bitmap, targetSize: Int): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val xOffset = ((source.width - side) / 2).coerceAtLeast(0)
        val yOffset = ((source.height - side) / 2).coerceAtLeast(0)
        val cropped = if (source.width == side && source.height == side) {
            source
        } else {
            Bitmap.createBitmap(source, xOffset, yOffset, side, side)
        }
        if (side <= targetSize) return cropped
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        if (cropped !== source && cropped !== scaled) {
            cropped.recycle()
        }
        return scaled
    }
}

object AppWallpaperStorage {
    private const val WALLPAPER_DIR = "app_wallpapers"
    private const val TARGET_MAX_DIM_PX = 1920
    const val PRESET_SAKURA_SKY = "preset:sakura_sky"
    const val PRESET_CINEMA_SHRINE = "preset:cinema_shrine"

    fun isPreset(source: String): Boolean = source.startsWith("preset:")

    fun isCustomFile(source: String): Boolean = source.isNotBlank() && !isPreset(source)

    fun isAnimatedWallpaperFile(path: String): Boolean {
        if (path.isBlank() || isPreset(path)) return false
        val lower = path.lowercase()
        if (lower.endsWith(".gif")) return true
        val file = File(path)
        if (!file.exists() || !file.isFile) return false
        return runCatching {
            file.inputStream().use { inp ->
                val header = ByteArray(16)
                val read = inp.read(header)
                if (read >= 6) {
                    val sig = String(header, 0, 6, Charsets.US_ASCII)
                    if (sig == "GIF87a" || sig == "GIF89a") return@use true
                }
                if (lower.endsWith(".webp") && read >= 12) {
                    val riff = String(header, 0, 4, Charsets.US_ASCII)
                    val webp = String(header, 8, 4, Charsets.US_ASCII)
                    if (riff == "RIFF" && webp == "WEBP") return@use true
                }
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Estimates perceptual brightness (0.0 = pure black, 1.0 = pure white)
     * from a tiny downsampled frame so app typography adapts automatically.
     */
    suspend fun estimateLuminance(context: Context, source: String): Float = withContext(Dispatchers.IO) {
        if (source.isBlank()) return@withContext 0.08f
        if (source == PRESET_SAKURA_SKY) return@withContext 0.14f
        if (source == PRESET_CINEMA_SHRINE) return@withContext 0.18f
        val file = File(source)
        if (!file.exists() || !file.isFile) return@withContext 0.12f
        runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 16 }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching 0.12f
            val tiny = Bitmap.createScaledBitmap(raw, 24, 24, true)
            if (tiny !== raw) raw.recycle()
            var lumSum = 0.0
            val total = tiny.width * tiny.height
            val pixels = IntArray(total)
            tiny.getPixels(pixels, 0, tiny.width, 0, 0, tiny.width, tiny.height)
            tiny.recycle()
            for (px in pixels) {
                val r = ((px shr 16) and 0xFF) / 255.0
                val g = ((px shr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0
                lumSum += (0.299 * r + 0.587 * g + 0.114 * b)
            }
            (lumSum / total.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
        }.getOrDefault(0.12f)
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri
    ): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, WALLPAPER_DIR).apply { mkdirs() }
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            val headerBytes = context.contentResolver.openInputStream(uri)?.use { inp ->
                val buf = ByteArray(64)
                val n = inp.read(buf)
                if (n > 0) buf.copyOf(n) else ByteArray(0)
            } ?: ByteArray(0)

            val isGif = mime == "image/gif" ||
                (headerBytes.size >= 6 && String(headerBytes, 0, 6, Charsets.US_ASCII).let { it == "GIF87a" || it == "GIF89a" })
            val isWebp = mime == "image/webp" ||
                (headerBytes.size >= 12 &&
                    String(headerBytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(headerBytes, 8, 4, Charsets.US_ASCII) == "WEBP")
            val hasWebpAnim = isWebp && String(headerBytes, Charsets.ISO_8859_1).contains("ANIM")

            if (isGif || hasWebpAnim) {
                val ext = if (isGif) "gif" else "webp"
                val outFile = File(dir, "wallpaper_${UUID.randomUUID().toString().take(8)}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                } ?: return@withContext null
                return@withContext outFile.absolutePath
            }

            val bitmap = decodeScaledWallpaperBitmap(context, uri) ?: return@withContext null
            val outFile = File(dir, "wallpaper_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            }
            bitmap.recycle()
            outFile.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun isManagedWallpaperFile(context: Context, path: String): Boolean {
        if (path.isBlank() || isPreset(path)) return false
        val dir = File(context.filesDir, WALLPAPER_DIR)
        return runCatching {
            File(path).canonicalPath.startsWith(dir.canonicalPath + File.separator)
        }.getOrDefault(false)
    }

    fun deleteLocalWallpaper(context: Context, path: String) {
        if (!isManagedWallpaperFile(context, path)) return
        runCatching {
            val file = File(path)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun decodeScaledWallpaperBitmap(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxDim = maxOf(info.size.width, info.size.height).coerceAtLeast(1)
                if (maxDim > TARGET_MAX_DIM_PX) {
                    val scale = TARGET_MAX_DIM_PX.toFloat() / maxDim.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        if (maxDim > TARGET_MAX_DIM_PX) {
            while (maxDim / (sampleSize * 2) >= TARGET_MAX_DIM_PX) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val decodedMax = maxOf(decoded.width, decoded.height)
        if (decodedMax <= TARGET_MAX_DIM_PX) return decoded
        val scale = TARGET_MAX_DIM_PX.toFloat() / decodedMax.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return scaled
    }
}
