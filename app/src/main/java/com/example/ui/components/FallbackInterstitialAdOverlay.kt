package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay

private const val FALLBACK_COUNTDOWN_SECONDS = 3
private const val FALLBACK_AUTO_CLOSE_SECONDS = 15

private data class HousePromoCard(
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector
)

@Composable
fun FallbackInterstitialAdOverlay(
    visible: Boolean,
    adErrorDetail: String? = null,
    onDismiss: () -> Unit,
    onRemoveAdsClick: (() -> Unit)? = null
) {
    var secondsRemaining by remember(visible) { mutableIntStateOf(FALLBACK_COUNTDOWN_SECONDS) }
    var autoCloseSecondsRemaining by remember(visible) { mutableIntStateOf(FALLBACK_AUTO_CLOSE_SECONDS) }
    var promoSeed by remember { mutableIntStateOf(0) }

    val promos = remember {
        listOf(
            HousePromoCard(
                badge = "Espacio patrocinado · KitsuneStream",
                title = "Respaldo y sincronización en la nube",
                subtitle = "Conecta tu cuenta de Google en Ajustes para guardar Mi Lista y tu historial de episodios en cualquier dispositivo.",
                icon = Icons.Rounded.CloudDone
            ),
            HousePromoCard(
                badge = "Espacio patrocinado · KitsuneStream",
                title = "Widget en tu pantalla de inicio",
                subtitle = "Agrega el widget de KitsuneStream para ver tus últimos estrenos y retomar tu último episodio con un toque.",
                icon = Icons.Rounded.Widgets
            ),
            HousePromoCard(
                badge = "Espacio patrocinado · KitsuneStream",
                title = "Optimizado para móvil, tablet y Smart TV",
                subtitle = "Disfruta controles táctiles, Picture-in-Picture, gestos de brillo y volumen o atajos completos con control remoto.",
                icon = Icons.Rounded.Tv
            )
        )
    }

    LaunchedEffect(visible) {
        if (visible) {
            promoSeed++
            secondsRemaining = FALLBACK_COUNTDOWN_SECONDS
            autoCloseSecondsRemaining = FALLBACK_AUTO_CLOSE_SECONDS
            while (autoCloseSecondsRemaining > 0) {
                delay(1_000L)
                if (secondsRemaining > 0) {
                    secondsRemaining--
                }
                autoCloseSecondsRemaining--
            }
            onDismiss()
        }
    }

    BackHandler(enabled = visible) {
        if (secondsRemaining <= 0) {
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
        modifier = Modifier
            .fillMaxSize()
            .testTag("fallback_interstitial_overlay")
    ) {
        val activePromo = promos[promoSeed % promos.size]
        val canClose = secondsRemaining <= 0

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFA070910),
                            Color(0xFA0E1322),
                            Color(0xFA06080E)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar pinned cleanly above scrollable content so X / Saltar is never clipped in landscape
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.fallback_ad_badge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                if (canClose) {
                    Button(
                        onClick = onDismiss,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fallback_ad_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.fallback_ad_continue),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.fallback_ad_continue),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fallback_ad_countdown")
                    ) {
                        Text(
                            text = stringResource(R.string.fallback_ad_countdown, secondsRemaining),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Scrollable promotional card so landscape phones and large fonts never hide actions
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = activePromo.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Text(
                            text = activePromo.badge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )

                        Text(
                            text = activePromo.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = activePromo.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        LinearProgressIndicator(
                            progress = {
                                (FALLBACK_COUNTDOWN_SECONDS - secondsRemaining)
                                    .coerceIn(0, FALLBACK_COUNTDOWN_SECONDS) /
                                    FALLBACK_COUNTDOWN_SECONDS.toFloat()
                            },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )

                        Text(
                            text = adErrorDetail ?: stringResource(R.string.fallback_ad_reason_default),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )

                        Button(
                            onClick = onDismiss,
                            enabled = canClose,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("fallback_ad_primary_continue")
                        ) {
                            Text(
                                text = if (canClose) {
                                    "${stringResource(R.string.fallback_ad_continue_episode)} (${autoCloseSecondsRemaining}s)"
                                } else {
                                    stringResource(R.string.fallback_ad_countdown, secondsRemaining)
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (onRemoveAdsClick != null) {
                            OutlinedButton(
                                onClick = onRemoveAdsClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("fallback_ad_remove_ads_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = stringResource(R.string.ad_free_overlay_cta),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
