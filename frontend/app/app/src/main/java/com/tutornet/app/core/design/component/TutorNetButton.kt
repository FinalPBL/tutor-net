package com.tutornet.app.core.design.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tutornet.app.core.design.theme.FacebookBlue
import com.tutornet.app.core.design.theme.GoogleRed
import com.tutornet.app.core.design.theme.TutorNETTheme

enum class TutorNetButtonVariant {
    Primary,
    Secondary,
    Outlined,
    SocialGoogle,
    SocialFacebook
}

@Composable
fun TutorNetButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TutorNetButtonVariant = TutorNetButtonVariant.Primary,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val buttonHeight = 48.dp
    val isInteractive = enabled && !isLoading

    when (variant) {
        TutorNetButtonVariant.Primary -> {
            Button(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                enabled = isInteractive,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                ButtonContent(text = text, isLoading = isLoading, leadingIcon = leadingIcon)
            }
        }

        TutorNetButtonVariant.Secondary -> {
            Button(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                enabled = isInteractive,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            ) {
                ButtonContent(text = text, isLoading = isLoading, leadingIcon = leadingIcon)
            }
        }

        TutorNetButtonVariant.Outlined -> {
            OutlinedButton(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                enabled = isInteractive,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isInteractive) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                ButtonContent(text = text, isLoading = isLoading, leadingIcon = leadingIcon)
            }
        }

        TutorNetButtonVariant.SocialGoogle -> {
            OutlinedButton(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                enabled = isInteractive,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                ButtonContent(
                    text = text,
                    isLoading = isLoading,
                    leadingIcon = leadingIcon ?: {
                        Text(
                            text = "G",
                            fontWeight = FontWeight.Bold,
                            color = GoogleRed
                        )
                    }
                )
            }
        }

        TutorNetButtonVariant.SocialFacebook -> {
            Button(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .height(buttonHeight),
                enabled = isInteractive,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FacebookBlue,
                    contentColor = Color.White
                )
            ) {
                ButtonContent(
                    text = text,
                    isLoading = isLoading,
                    leadingIcon = leadingIcon ?: {
                        Text(
                            text = "f",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ButtonContent(
    text: String,
    isLoading: Boolean,
    leadingIcon: (@Composable () -> Unit)?
) {
    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp
        )
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Preview(showBackground = true, name = "Button Variants & States")
@Composable
fun TutorNetButtonPreview() {
    TutorNETTheme {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TutorNetButton(text = "Primary Button (Default)", onClick = {})
            TutorNetButton(text = "Primary Button (Loading)", onClick = {}, isLoading = true)
            TutorNetButton(text = "Primary Button (Disabled)", onClick = {}, enabled = false)
            TutorNetButton(text = "Secondary Button", onClick = {}, variant = TutorNetButtonVariant.Secondary)
            TutorNetButton(text = "Outlined Button", onClick = {}, variant = TutorNetButtonVariant.Outlined)
            TutorNetButton(text = "Tiếp tục với Google", onClick = {}, variant = TutorNetButtonVariant.SocialGoogle)
            TutorNetButton(text = "Tiếp tục với Facebook", onClick = {}, variant = TutorNetButtonVariant.SocialFacebook)
        }
    }
}
