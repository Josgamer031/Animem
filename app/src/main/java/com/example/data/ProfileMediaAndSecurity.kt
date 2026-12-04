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

    suspend fun importFromUri(
        context: Context,
        uri: Uri
    ): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaledWallpaperBitmap(context, uri) ?: return@withContext null
            val dir = File(context.filesDir, WALLPAPER_DIR).apply { mkdirs() }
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
