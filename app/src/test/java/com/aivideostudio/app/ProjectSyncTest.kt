package com.aivideostudio.app

import com.aivideostudio.app.core.model.ProjectSync
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P3.6 opt-in cloud-sync decision rules. */
class ProjectSyncTest {

    @Test fun syncRequiresAllThreeConditions() {
        assertTrue(ProjectSync.shouldSync(enabled = true, signedIn = true, backendConfigured = true))
        assertFalse(ProjectSync.shouldSync(enabled = false, signedIn = true, backendConfigured = true))
        assertFalse(ProjectSync.shouldSync(enabled = true, signedIn = false, backendConfigured = true))
        assertFalse(ProjectSync.shouldSync(enabled = true, signedIn = true, backendConfigured = false))
        assertFalse(ProjectSync.shouldSync(enabled = false, signedIn = false, backendConfigured = false))
    }

    @Test fun remoteWinsOnlyWhenStrictlyNewer() {
        assertTrue(ProjectSync.remoteIsNewer(localUpdatedAt = 100, remoteUpdatedAt = 200))
        assertFalse(ProjectSync.remoteIsNewer(localUpdatedAt = 200, remoteUpdatedAt = 100))
        assertFalse(ProjectSync.remoteIsNewer(localUpdatedAt = 100, remoteUpdatedAt = 100))
    }

    @Test fun projectIdMustBeUuid() {
        assertTrue(ProjectSync.isValidProjectId("bc4902e6-15c5-4f03-bf98-872000892b71"))
        assertTrue(ProjectSync.isValidProjectId("BC4902E6-15C5-4F03-BF98-872000892B71"))
        assertFalse(ProjectSync.isValidProjectId("not-a-uuid"))
        assertFalse(ProjectSync.isValidProjectId(""))
        assertFalse(ProjectSync.isValidProjectId("bc4902e6-15c5-4f03-bf98-872000892b7"))
    }
}
