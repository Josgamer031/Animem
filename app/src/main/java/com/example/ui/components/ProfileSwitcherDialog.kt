package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.ProfilePinUpdate
import com.example.model.UserProfile

data class AvatarChoice(
    val key: String,
    val label: String,
    @DrawableRes val drawableRes: Int
)

val PROFILE_AVATAR_CHOICES = listOf(
    AvatarChoice("kitsune", "Kitsune", R.drawable.img_kitsune_avatar_1795551386599),
    AvatarChoice("shinobi", "Shinobi", R.drawable.img_avatar_shinobi_1795617159383),
    AvatarChoice("mage", "Maga", R.drawable.img_avatar_mage_1795617159631),
    AvatarChoice("samurai", "Samurái", R.drawable.img_avatar_samurai_1795617159154),
    AvatarChoice("mecha", "Mecha", R.drawable.img_avatar_mecha_1795617161519),
    AvatarChoice("neko", "Neko", R.drawable.img_avatar_neko_1795617160290)
)

@DrawableRes
fun profileAvatarDrawable(avatarKey: String): Int =
    PROFILE_AVATAR_CHOICES.firstOrNull { it.key == avatarKey }?.drawableRes
        ?: R.drawable.img_kitsune_avatar_1795551386599

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSwitcherDialog(
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (name: String, avatarKey: String, customAvatarPath: String, pin: String) -> Unit,
    onUpdateProfile: (
        profileId: String,
        name: String,
        avatarKey: String,
        customAvatarPath: String,
        pinUpdate: ProfilePinUpdate
    ) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onOpenCloudflareConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    var editingTarget by remember { mutableStateOf<UserProfile?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var isManaging by remember { mutableStateOf(false) }
    var pinChallenge by remember { mutableStateOf<Pair<UserProfile, ProfilePinActionPurpose>?>(null) }
    val wallpaperConfig = LocalAppWallpaperConfig.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = Color(0xFF070B14),
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.24f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                    )
                )
            ),
            tonalElevation = 10.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .testTag("profile_switcher_dialog")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 450.dp, max = 660.dp)
            ) {
                if (wallpaperConfig.isEnabled) {
                    AppWallpaperLayer(
                        config = wallpaperConfig.copy(
                            dimAlpha = wallpaperConfig.dimAlpha.coerceAtMost(0.45f)
                        ),
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    AnimeSakuraTwilightBackdrop(modifier = Modifier.matchParentSize())
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Subtle top utility controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenCloudflareConfig,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Configurar conexión",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar",
                                tint = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    // Minimalist centered question headline
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_picker_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        AnimatedVisibility(visible = isManaging) {
                            Text(
                                text = stringResource(R.string.launch_manage_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    // Centered circular avatars + black "+" tile
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            maxItemsInEachRow = 3
                        ) {
                            profiles.forEach { profile ->
                                val isActive = profile.id == activeProfile.id
                                ProfileSwitcherTile(
                                    profile = profile,
                                    isActive = isActive,
                                    isManaging = isManaging,
                                    canDelete = profiles.size > 1,
                                    onSelect = {
                                        if (isManaging) {
                                            if (profile.hasPin) {
                                                pinChallenge = profile to ProfilePinActionPurpose.EDIT
                                            } else {
                                                editingTarget = profile
                                                isCreating = false
                                            }
                                        } else if (profile.hasPin && !isActive) {
                                            pinChallenge = profile to ProfilePinActionPurpose.ENTER
                                        } else {
                                            onSelectProfile(profile.id)
                                            onDismiss()
                                        }
                                    },
                                    onDelete = {
                                        if (profile.hasPin) {
                                            pinChallenge = profile to ProfilePinActionPurpose.DELETE
                                        } else {
                                            onDeleteProfile(profile.id)
                                        }
                                    }
                                )
                            }

                            ProfileSwitcherAddTile(
                                onClick = {
                                    editingTarget = null
                                    isCreating = true
                                }
                            )
                        }
                    }

                    // Bottom centered "GESTIONAR PERFILES" / "LISTO"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { isManaging = !isManaging }
                                .padding(horizontal = 22.dp, vertical = 12.dp)
                                .testTag("switcher_manage_profiles_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isManaging) {
                                    stringResource(R.string.launch_done).uppercase()
                                } else {
                                    stringResource(R.string.launch_manage_profiles)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    letterSpacing = 1.1.sp
                                ),
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.94f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (isCreating || editingTarget != null) {
        ProfileEditorDialog(
            editingProfile = editingTarget,
            defaultAvatarIndex = profiles.size % PROFILE_AVATAR_CHOICES.size,
            onDismiss = {
                isCreating = false
                editingTarget = null
            },
            onSave = { name, avatarKey, customAvatarPath, pinUpdate ->
                val target = editingTarget
                if (target != null) {
                    onUpdateProfile(target.id, name, avatarKey, customAvatarPath, pinUpdate)
                } else {
                    val initialPin = (pinUpdate as? ProfilePinUpdate.Set)?.pin.orEmpty()
                    onCreateProfile(name, avatarKey, customAvatarPath, initialPin)
                }
                isCreating = false
                editingTarget = null
            }
        )
    }

    pinChallenge?.let { (targetProfile, purpose) ->
        ProfilePinPromptDialog(
            profile = targetProfile,
            purpose = purpose,
            onDismiss = { pinChallenge = null },
            onVerified = {
                pinChallenge = null
                when (purpose) {
                    ProfilePinActionPurpose.ENTER -> {
                        onSelectProfile(targetProfile.id)
                        onDismiss()
                    }
                    ProfilePinActionPurpose.EDIT -> {
                        editingTarget = targetProfile
                        isCreating = false
                    }
                    ProfilePinActionPurpose.DELETE -> {
                        onDeleteProfile(targetProfile.id)
                    }
                }
            }
        )
    }
}

@Composable
private fun ProfileSwitcherTile(
    profile: UserProfile,
    isActive: Boolean,
    isManaging: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp)
            .testTag("profile_card_${profile.id}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(96.dp)
        ) {
            ProfileAvatarImage(
                avatarKey = profile.avatarKey,
                customAvatarPath = profile.customAvatarPath,
                customAvatarData = profile.customAvatarData,
                contentDescription = profile.name,
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (isActive) 3.dp else 2.2.dp,
                        color = if (isActive) MaterialTheme.colorScheme.primary else Color.White,
                        shape = CircleShape
                    )
            )

            if (isManaging) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A000000))
                        .clickable(onClick = onSelect)
                        .testTag("switcher_edit_profile_${profile.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar ${profile.name}",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (canDelete) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE53935),
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDelete)
                            .testTag("switcher_delete_profile_${profile.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar ${profile.name}",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else if (profile.hasPin) {
                Surface(
                    color = Color(0xCC0B0E16),
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.profile_locked_badge),
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            } else if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Activo",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = profile.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ProfileSwitcherAddTile(onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("create_profile_button")
    ) {
        Box(
            modifier = Modifier.size(96.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color(0xEB04060A))
                    .border(
                        width = 2.2.dp,
                        color = Color.White,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.profile_add_new),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.profile_add_new),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Normal,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
