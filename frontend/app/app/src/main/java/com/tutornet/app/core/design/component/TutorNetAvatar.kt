package com.tutornet.app.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tutornet.app.core.design.theme.SuccessGreen
import com.tutornet.app.core.design.theme.TutorNETTheme

enum class TutorNetAvatarSize(val sizeDp: Dp, val textStyleSize: Float) {
    Small(32.dp, 12f),
    Medium(48.dp, 16f),
    Large(64.dp, 22f)
}

@Composable
fun TutorNetAvatar(
    name: String,
    modifier: Modifier = Modifier,
    avatarSize: TutorNetAvatarSize = TutorNetAvatarSize.Medium,
    isOnline: Boolean = false
) {
    val initials = extractInitials(name)
    val dotSize = when (avatarSize) {
        TutorNetAvatarSize.Small -> 8.dp
        TutorNetAvatarSize.Medium -> 12.dp
        TutorNetAvatarSize.Large -> 16.dp
    }

    Box(modifier = modifier, contentAlignment = Alignment.BottomEnd) {
        Box(
            modifier = Modifier
                .size(avatarSize.sizeDp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        if (isOnline) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(SuccessGreen)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

private fun extractInitials(name: String): String {
    val parts = name.trim().split("\\s+".toRegex())
    return when {
        parts.isEmpty() || parts[0].isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts.last().first()}".uppercase()
    }
}

@Preview(showBackground = true, name = "Avatar Sizes & Status")
@Composable
fun TutorNetAvatarPreview() {
    TutorNETTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TutorNetAvatar(name = "Minh Anh Nguyễn", avatarSize = TutorNetAvatarSize.Small, isOnline = true)
            TutorNetAvatar(
                name = "Gia Hân Trịnh",
                avatarSize = TutorNetAvatarSize.Medium,
                isOnline = true,
                modifier = Modifier.padding(start = 12.dp)
            )
            TutorNetAvatar(
                name = "TutorNET",
                avatarSize = TutorNetAvatarSize.Large,
                isOnline = false,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}
