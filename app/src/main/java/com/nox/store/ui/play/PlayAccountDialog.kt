package com.nox.store.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Google Play style account card that opens from the avatar. */
@Composable
fun PlayAccountDialog(
    name: String,
    subtitle: String,
    avatarLetter: String,
    updatesCount: Int,
    isOwner: Boolean = false,
    onDismiss: () -> Unit,
    onManageApps: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    onDeveloperStudio: () -> Unit = {},
    onAdminPanel: () -> Unit = {},
    onAbout: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(cs.surfaceContainerHigh)
                .padding(vertical = 8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = cs.onSurface)
                }
                Text(
                    text = "Nox Store",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(cs.surfaceContainerLowest)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayAvatar(letter = avatarLetter, onClick = {}, size = 40)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
                        Text(subtitle, fontSize = 13.sp, color = cs.onSurfaceVariant)
                    }
                }
                AccountItem(
                    Icons.Rounded.SystemUpdate,
                    "Manage apps & device",
                    if (updatesCount > 0) "$updatesCount update(s) available" else "All apps up to date",
                    onManageApps
                )
                AccountItem(Icons.Rounded.Download, "Downloads", "Active and finished downloads", onDownloads)
                if (isOwner) {
                    AccountItem(Icons.Rounded.Code, "Admin Panel", "Build AAB, Approvals & Moderation", onAdminPanel)
                    AccountItem(Icons.Rounded.Code, "Developer Studio", "Manage your studio apps", onDeveloperStudio)
                } else {
                    AccountItem(
                        Icons.Rounded.Code,
                        if (subtitle.contains("Official")) "Sign in with GitHub" else "GitHub Account",
                        "Sign in with your GitHub account",
                        onDeveloperStudio
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(6.dp))
            AccountItem(Icons.Rounded.Settings, "Settings", null, onSettings)
            AccountItem(Icons.Rounded.Info, "About Nox Store", null, onAbout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text("Made in Bangladesh", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AccountItem(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(20.dp))
        Column {
            Text(title, fontSize = 15.sp, color = cs.onSurface)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        }
    }
}
