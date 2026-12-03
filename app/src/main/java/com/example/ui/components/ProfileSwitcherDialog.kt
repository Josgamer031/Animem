package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AnimeProvider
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
    var pinChallenge by remember { mutableStateOf<Pair<UserProfile, ProfilePinActionPurpose>?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                    )
                )
            ),
            tonalElevation = 8.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("profile_switcher_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.profile_picker_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_count_badge, profiles.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.profile_picker_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar"
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 144.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        val isActive = profile.id == activeProfile.id
                        ProfileSwitcherCard(
                            profile = profile,
                            isActive = isActive,
                            canDelete = profiles.size > 1,
                            onSelect = {
                                if (profile.hasPin && !isActive) {
                                    pinChallenge = profile to ProfilePinActionPurpose.ENTER
                                } else {
                                    onSelectProfile(profile.id)
                                    onDismiss()
                                }
                            },
                            onEdit = {
                                if (profile.hasPin) {
                                    pinChallenge = profile to ProfilePinActionPurpose.EDIT
                                } else {
                                    editingTarget = profile
                                    isCreating = false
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
                }

                OutlinedButton(
                    onClick = {
                        editingTarget = null
                        isCreating = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_add_new),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenCloudflareConfig,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Configurar conexión")
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Listo", fontWeight = FontWeight.Bold)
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
private fun ProfileSwitcherCard(
    profile: UserProfile,
    isActive: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val provider = remember(profile.preferredProviderId) {
        AnimeProvider.fromId(profile.preferredProviderId)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f)
        },
        border = BorderStroke(
            width = if (isActive) 1.75.dp else 1.dp,
            brush = if (isActive) {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )
                )
            } else {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                )
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect)
            .testTag("profile_card_${profile.id}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Top-right PIN / custom icon indicator pills
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (profile.hasCustomAvatar) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                        shape = CircleShape,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.profile_custom_icon_badge),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                if (profile.hasPin) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.profile_locked_badge),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ProfileAvatarImage(
                        avatarKey = profile.avatarKey,
                        customAvatarPath = profile.customAvatarPath,
                        customAvatarData = profile.customAvatarData,
                        contentDescription = profile.name,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (isActive) 2.5.dp else 1.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                ),
                                shape = CircleShape
                            )
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Activo",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    color = if (provider == AnimeProvider.LATANIME) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (provider == AnimeProvider.LATANIME) "LatAnime · LAT" else "JKAnime · SUB",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (provider == AnimeProvider.LATANIME) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("switcher_edit_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Editar ${profile.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("switcher_delete_profile_${profile.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar ${profile.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
