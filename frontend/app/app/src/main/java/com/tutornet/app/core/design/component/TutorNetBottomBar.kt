package com.tutornet.app.core.design.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tutornet.app.core.design.theme.TutorNETTheme

data class BottomNavItem(
    val title: String,
    val iconText: String,
    val badgeCount: Int = 0
)

@Composable
fun TutorNetBottomBar(
    items: List<BottomNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            NavigationBarItem(
                selected = isSelected,
                onClick = { onItemSelected(index) },
                icon = {
                    Box {
                        Text(
                            text = item.iconText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.badgeCount > 0) {
                            TutorNetCountBadge(
                                count = item.badgeCount,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}

@Preview(showBackground = true, name = "Bottom Navigation Bar Preview")
@Composable
fun TutorNetBottomBarPreview() {
    TutorNETTheme {
        var selectedIndex by remember { mutableIntStateOf(0) }
        val sampleItems = listOf(
            BottomNavItem("Trang chủ", "🏠"),
            BottomNavItem("Tìm kiếm", "🔍"),
            BottomNavItem("Tin nhắn", "💬", badgeCount = 2),
            BottomNavItem("Thông báo", "🔔", badgeCount = 5),
            BottomNavItem("Cá nhân", "👤")
        )

        TutorNetBottomBar(
            items = sampleItems,
            selectedIndex = selectedIndex,
            onItemSelected = { selectedIndex = it }
        )
    }
}
