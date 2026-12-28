package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Displays a shop's uploaded logo/profile image if available,
 * otherwise a clean rounded brand monogram or print icon.
 */
@Composable
fun ShopLogoAvatar(
    shopName: String,
    logoBase64: String,
    size: Dp = 52.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val bitmap = remember(logoBase64) { decodeLogoBitmap(logoBase64) }
    val shape = RoundedCornerShape(cornerRadius)
    val initial = remember(shopName) {
        shopName.trim().firstOrNull()?.uppercaseChar()?.toString()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(cs.primaryContainer)
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "$shopName logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!initial.isNullOrBlank()) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = cs.onPrimaryContainer,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Print,
                contentDescription = null,
                tint = cs.onPrimaryContainer,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}

/**
 * Zero-permission Android Photo Picker control for shop owners to upload
 * a small compressed logo/profile image (stored safely under 45 KB base64).
 */
@Composable
fun ShopLogoPickerRow(
    shopName: String,
    logoBase64: String,
    onLogoChanged: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeLogoFromUri(context, uri) }
                if (encoded != null) {
                    onLogoChanged(encoded)
                    onMessage("Shop logo added.")
                } else {
                    onMessage("Could not load that image. Please try another photo.")
                }
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ShopLogoAvatar(
            shopName = shopName,
            logoBase64 = logoBase64,
            size = 64.dp,
            cornerRadius = 18.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Shop Logo or Photo (Optional)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pick_shop_logo_button"),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (logoBase64.isBlank()) "Add Logo" else "Change")
                }
                if (logoBase64.isNotBlank()) {
                    TextButton(
                        onClick = { onLogoChanged("") },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove logo", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun decodeLogoBitmap(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

private fun encodeLogoFromUri(context: Context, uri: Uri): String? = runCatching {
    val raw: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = 256
            val w = info.size.width
            val h = info.size.height
            if (maxOf(w, h) > maxDim) {
                val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            }
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    }
    val targetSize = 160
    val scale = minOf(targetSize.toFloat() / raw.width.toFloat(), targetSize.toFloat() / raw.height.toFloat()).coerceAtMost(1f)
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
    } else {
        raw
    }
    var quality = 78
    var outBytes: ByteArray
    do {
        val bos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        outBytes = bos.toByteArray()
        quality -= 12
    } while (Base64.encodeToString(outBytes, Base64.NO_WRAP).length > 42000 && quality >= 30)
    Base64.encodeToString(outBytes, Base64.NO_WRAP).takeIf { it.length <= 44000 }
}.getOrNull()
