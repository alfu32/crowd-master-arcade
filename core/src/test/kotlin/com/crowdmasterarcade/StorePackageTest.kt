package com.crowdmasterarcade

import com.crowdmasterarcade.store.StorePackage
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorePackageTest {
    private val installed = listOf("C:\\Program Files\\WindowsApps\\Alfu32.CrowdMasterArcade_2.3.1.0_x64__abc123\\CrowdMasterArcade.exe")

    @Test
    fun aPackageUnderWindowsAppsIsRecognised() {
        assertTrue(StorePackage.detect(null, "Windows 11", installed))
    }

    @Test
    fun otherInstallsAndPlatformsAreNot() {
        assertFalse(StorePackage.detect(null, "Windows 11", listOf("C:\\Program Files\\CrowdMasterArcade\\CrowdMasterArcade.exe")))
        assertFalse(StorePackage.detect(null, "Linux", listOf("/opt/windowsapps/game")))
        assertFalse(StorePackage.detect(null, "Mac OS X", installed))
    }

    @Test
    fun theOverrideDecides() {
        assertTrue(StorePackage.detect("true", "Linux", emptyList()))
        assertFalse(StorePackage.detect("false", "Windows 11", installed))
    }
}
