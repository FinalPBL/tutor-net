package com.tutornet.app

import com.tutornet.app.core.design.component.AppTab
import com.tutornet.app.core.design.component.getDefaultAppTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AppNavigationTest {

    @Test
    fun getDefaultAppTabs_returnsFiveTabsMatchingFigmaSpec() {
        val tabs = getDefaultAppTabs()

        assertEquals(5, tabs.size)
        assertEquals("Home", tabs[0].title)
        assertEquals("My Network", tabs[1].title)
        assertEquals("Find Requests", tabs[2].title)
        assertEquals("Messaging", tabs[3].title)
        assertEquals("Me", tabs[4].title)

        assertEquals("home", tabs[0].route)
        assertEquals("network", tabs[1].route)
        assertEquals("requests", tabs[2].route)
        assertEquals("messaging", tabs[3].route)
        assertEquals("me", tabs[4].route)
    }

    @Test
    fun appTabsEnum_containsExactFigmaMapping() {
        val enumTabs = AppTab.entries

        assertEquals(5, enumTabs.size)
        assertEquals(AppTab.HOME, enumTabs[0])
        assertEquals(AppTab.NETWORK, enumTabs[1])
        assertEquals(AppTab.REQUESTS, enumTabs[2])
        assertEquals(AppTab.MESSAGING, enumTabs[3])
        assertEquals(AppTab.ME, enumTabs[4])

        enumTabs.forEach { tab ->
            assertNotNull(tab.title)
            assertNotNull(tab.route)
            assertNotNull(tab.selectedIcon)
            assertNotNull(tab.unselectedIcon)
        }
    }
}
