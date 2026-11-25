package com.tutornet.app.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.tutornet.app.core.design.theme.ErrorContainer
import com.tutornet.app.core.design.theme.ErrorRed
import com.tutornet.app.core.design.theme.SuccessContainer
import com.tutornet.app.core.design.theme.SuccessGreen
import com.tutornet.app.core.design.theme.TutorNETTheme

enum class TutorNetBadgeVariant {
    Primary,
    Success,
    Warning,
    Error
}

@Composable
fun TutorNetBadge(
    text: String,
    modifier: Modifier = Modifier,
    variant: TutorNetBadgeVariant = TutorNetBadgeVariant.Primary
) {
    val (backgroundColor, textColor) = when (variant) {
        TutorNetBadgeVariant.Primary -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        TutorNetBadgeVariant.Success -> Pair(
            SuccessContainer,
            SuccessGreen
        )
        TutorNetBadgeVariant.Warning -> Pair(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        TutorNetBadgeVariant.Error -> Pair(
            ErrorContainer,
            ErrorRed
        )
    }

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
fun TutorNetCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    badgeColor: Color = ErrorRed,
    textColor: Color = Color.White
) {
    if (count <= 0) return

    val text = if (count > 99) "99+" else count.toString()

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(badgeColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Preview(showBackground = true, name = "Badge Variants")
@Composable
fun TutorNetBadgePreview() {
    TutorNETTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TutorNetBadge(text = "Học viên", variant = TutorNetBadgeVariant.Primary)
            TutorNetBadge(
                text = "Gia sư",
                variant = TutorNetBadgeVariant.Success,
                modifier = Modifier.padding(start = 8.dp)
            )
            TutorNetBadge(
                text = "Tạm dừng",
                variant = TutorNetBadgeVariant.Warning,
                modifier = Modifier.padding(start = 8.dp)
            )
            TutorNetCountBadge(count = 5, modifier = Modifier.padding(start = 12.dp))
            TutorNetCountBadge(count = 120, modifier = Modifier.padding(start = 8.dp))
        }
    }
}
