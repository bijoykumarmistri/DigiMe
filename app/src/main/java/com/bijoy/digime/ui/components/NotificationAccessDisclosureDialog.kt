package com.bijoy.digime.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * Prominent Disclosure & Consent dialog shown before directing the user to system
 * Notification Listener settings, as required by Google Play User Data policy.
 */
@Composable
fun NotificationAccessDisclosureDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = "Notification Access Disclosure")
        },
        text = {
            Text(
                text = "DigiMe needs Notification Access to read incoming message notifications " +
                    "only from the messaging apps you enable in Rules, and to send replies using " +
                    "the notification's built-in reply action.\n\n" +
                    "• All AI processing runs 100% locally on your device.\n" +
                    "• Your messages and replies are never uploaded to any external server.\n" +
                    "• Notifications from non-selected apps are ignored.\n\n" +
                    "You can revoke this permission or delete local logs at any time."
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Continue to Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
