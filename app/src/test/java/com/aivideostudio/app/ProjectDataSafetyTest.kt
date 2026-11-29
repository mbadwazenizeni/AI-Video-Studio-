package com.aivideostudio.app

import com.aivideostudio.app.core.model.CURRENT_PROJECT_SCHEMA_VERSION
import com.aivideostudio.app.core.model.JobCancellation
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.ProjectJobSnapshot
import com.aivideostudio.app.core.model.ProjectMigrations
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.data.AutosaveScheduler
import com.aivideostudio.app.data.ProjectStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * JVM tests for the P0 data-safety batch: schema migration, corrupt-store recovery,
 * export snapshot isolation, cancel-target rule, and autosave flush.
 */

class ProjectMigrationsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test fun legacyProjectWithoutVersionIsStampedCurrent() {
        val element = json.parseToJsonElement("""{"id":"p1","name":"Legacy"}""")
        val migrated = ProjectMigrations.migrate(element).jsonObject
        assertEquals(CURRENT_PROJECT_SCHEMA_VERSION, migrated["schemaVersion"]?.jsonPrimitive?.int)
        assertEquals("Legacy", migrated["name"]?.jsonPrimitive?.content)
    }

    @Test fun currentVersionRoundTrips() {
        val project = Project(id = "p1", name = "N")
        val element = json.encodeToJsonElement(Project.serializer(), project)
        val back = json.decodeFromJsonElement(Project.serializer(), ProjectMigrations.migrate(element))
        assertEquals(project.id, back.id)
        assertEquals(CURRENT_PROJECT_SCHEMA_VERSION, back.schemaVersion)
    }

    @Test fun futureVersionIsRejected() {
        val element = json.parseToJsonElement("""{"id":"p1","schemaVersion":99}""")
        assertThrows(ProjectMigrations.UnsupportedVersionException::class.java) {
            ProjectMigrations.migrate(element)
        }
    }
}

class ProjectStoreTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test fun saveAndReloadRoundTrip() = runBlocking {
        val file = File(tmp.root, "projects.json")
        val store = ProjectStore(file)
        store.save(
            Project(id = "p1", name = "My Project", clips = listOf(TimelineClip(id = "c1", path = "/a.mp4", durationSec = 10.0)))
        )
        val reloaded = ProjectStore(file)
        assertNull(reloaded.loadError.value)
        assertEquals("My Project", reloaded.byId("p1")?.name)
        assertEquals(1, reloaded.byId("p1")?.clips?.size)
    }

    @Test fun corruptFileIsBackedUpAndStartsEmpty() = runBlocking {
        val file = File(tmp.root, "projects.json")
        val garbage = "{ this is not valid json ]["
        file.writeText(garbage)
        val store = ProjectStore(file)
        assertTrue(store.projects.value.isEmpty())
        assertNotNull(store.loadError.value)
        val backups = tmp.root.listFiles { f -> f.name.startsWith("projects.json.corrupt-") }
        assertEquals(1, backups?.size)
        assertEquals(garbage, backups!!.first().readText())
        // A later save writes a fresh live file and must never touch the backup.
        store.save(Project(id = "p2", name = "Fresh"))
        assertEquals(garbage, backups.first().readText())
        assertEquals("Fresh", ProjectStore(file).byId("p2")?.name)
    }

    @Test fun futureVersionIsRejectedAndWritesAreBlocked() = runBlocking {
        val file = File(tmp.root, "projects.json")
        file.writeText("""[{"id":"p1","name":"Future","schemaVersion":99}]""")
        val store = ProjectStore(file)
        assertNotNull(store.loadError.value)
        assertTrue(store.projects.value.isEmpty())
        val result = runCatching { store.save(Project(id = "p2", name = "New")) }
        assertTrue(result.isFailure)
        // The newer file is left untouched so an updated app can still read it.
        assertTrue(file.readText().contains("99"))
    }

    @Test fun legacyProjectWithoutVersionLoads() = runBlocking {
        val file = File(tmp.root, "projects.json")
        file.writeText("""[{"id":"p1","name":"Legacy"}]""")
        val store = ProjectStore(file)
        assertNull(store.loadError.value)
        assertEquals("Legacy", store.byId("p1")?.name)
        assertEquals(CURRENT_PROJECT_SCHEMA_VERSION, store.byId("p1")?.schemaVersion)
    }

    @Test fun deleteAndDuplicate() = runBlocking {
        val file = File(tmp.root, "projects.json")
        val store = ProjectStore(file)
        store.save(Project(id = "p1", name = "A"))
        val copy = store.duplicate("p1")
        assertNotNull(copy)
        assertEquals("A copy", copy?.name)
        assertEquals(2, store.projects.value.size)
        store.delete("p1")
        assertNull(store.byId("p1"))
        assertEquals(1, store.projects.value.size)
    }
}

class ProjectJobSnapshotTest {

    @Test fun snapshotIsolatesRenderFromLiveEdits() {
        val original = Project(
            id = "p1", name = "Original",
            clips = listOf(TimelineClip(id = "c1", path = "/a.mp4", durationSec = 10.0)),
        )
        val snapshot = ProjectJobSnapshot.encode(original)
        val editedLive = original.copy(name = "Edited", clips = emptyList())
        val resolved = ProjectJobSnapshot.resolve(snapshot, editedLive)
        assertEquals("Original", resolved?.name)
        assertEquals(1, resolved?.clips?.size)
    }

    @Test fun nullSnapshotFallsBackToLive() {
        val live = Project(id = "p1", name = "Live")
        assertEquals("Live", ProjectJobSnapshot.resolve(null, live)?.name)
    }

    @Test fun corruptSnapshotFallsBackToLive() {
        val live = Project(id = "p1", name = "Live")
        assertEquals("Live", ProjectJobSnapshot.resolve("{not json", live)?.name)
    }

    @Test fun bothNullReturnsNull() {
        assertNull(ProjectJobSnapshot.resolve(null, null))
    }

    @Test fun roundTripPreservesSchemaVersion() {
        val project = Project(id = "p1", name = "N")
        val resolved = ProjectJobSnapshot.resolve(ProjectJobSnapshot.encode(project), null)
        assertEquals(CURRENT_PROJECT_SCHEMA_VERSION, resolved?.schemaVersion)
    }
}

class JobCancellationTest {

    @Test fun queuedJobDoesNotCancelActiveSession() {
        assertFalse(JobCancellation.shouldCancelActiveSession("queued", "running", JobStatus.QUEUED))
    }

    @Test fun runningJobCancelsActiveSession() {
        assertTrue(JobCancellation.shouldCancelActiveSession("running", "running", JobStatus.RUNNING))
    }

    @Test fun terminalJobNeverCancels() {
        assertFalse(JobCancellation.shouldCancelActiveSession("running", "running", JobStatus.SUCCEEDED))
        assertFalse(JobCancellation.shouldCancelActiveSession("running", "running", JobStatus.CANCELLED))
    }

    @Test fun noActiveSessionMeansNoCancel() {
        assertFalse(JobCancellation.shouldCancelActiveSession("x", null, JobStatus.RUNNING))
    }
}

class AutosaveSchedulerTest {

    @Test fun flushPersistsLatestBeforeDebounce() = runTest {
        val saved = mutableListOf<String>()
        val scheduler = AutosaveScheduler<String>(this, 350, { saved.add(it) })
        scheduler.schedule("a")
        scheduler.schedule("b")
        scheduler.flush()
        assertEquals(listOf("b"), saved)
    }

    @Test fun debounceCoalescesRapidEdits() = runTest {
        val saved = mutableListOf<String>()
        val scheduler = AutosaveScheduler<String>(this, 350, { saved.add(it) })
        scheduler.schedule("a")
        advanceUntilIdle()
        scheduler.schedule("b")
        scheduler.schedule("c")
        advanceUntilIdle()
        assertEquals(listOf("a", "c"), saved)
    }

    @Test fun flushAfterDebounceDoesNotDoubleSave() = runTest {
        val saved = mutableListOf<String>()
        val scheduler = AutosaveScheduler<String>(this, 350, { saved.add(it) })
        scheduler.schedule("a")
        advanceUntilIdle()
        scheduler.flush()
        assertEquals(listOf("a"), saved)
    }

    @Test fun emptyFlushSavesNothing() = runTest {
        val saved = mutableListOf<String>()
        val scheduler = AutosaveScheduler<String>(this, 350, { saved.add(it) })
        scheduler.flush()
        assertTrue(saved.isEmpty())
    }

    @Test fun scheduleAfterFlushSavesNewValue() = runTest {
        val saved = mutableListOf<String>()
        val scheduler = AutosaveScheduler<String>(this, 350, { saved.add(it) })
        scheduler.schedule("a")
        scheduler.flush()
        scheduler.schedule("b")
        scheduler.flush()
        assertEquals(listOf("a", "b"), saved)
    }

    @Test fun saveErrorIsReportedNotThrown() = runTest {
        var error: Throwable? = null
        val scheduler = AutosaveScheduler<String>(
            this, 350,
            { throw IllegalStateException("disk full") },
            { error = it },
        )
        scheduler.schedule("a")
        scheduler.flush()
        assertNotNull(error)
        assertEquals("disk full", error?.message)
    }
}
