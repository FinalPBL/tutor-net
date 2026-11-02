package com.tutornet.app

import org.junit.Test
import org.junit.Assert.*

class ExampleUnitTest {
    @Test
    fun foundation_packageCheck() {
        val packageName = TutorNetApplication::class.java.packageName
        assertEquals("com.tutornet.app", packageName)
    }
}
