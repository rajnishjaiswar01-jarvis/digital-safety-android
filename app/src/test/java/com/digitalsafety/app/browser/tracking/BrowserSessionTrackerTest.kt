package com.digitalsafety.app.browser.tracking

import com.digitalsafety.app.core.database.dao.BrowserVisitDao
import com.digitalsafety.app.core.database.dao.DomainUsageAggregate
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSessionTrackerTest {

    @Test
    fun tracker_emitsDomainOnlySessionAfterMinimumDuration() {
        var currentTime = 1_000L
        val completed = mutableListOf<CompletedSession>()
        val tracker = BrowserSessionTracker(
            now = { currentTime },
            onSessionCompleted = { completed.add(it) }
        )

        tracker.onDomainDetected("example.com", "com.android.chrome")
        currentTime = 5_000L
        tracker.onNullUrlEvent("com.android.chrome")
        val result = tracker.onBrowserLostFocus()

        assertEquals("example.com", result?.domain)
        assertEquals(4_000L, result?.durationMs)
        assertEquals(1, completed.size)
        assertFalse(tracker.hasActiveSession())
    }

    @Test
    fun tracker_resetDiscardsActiveAndPendingSessionsWithoutEmitting() {
        var currentTime = 1_000L
        val completed = mutableListOf<CompletedSession>()
        val tracker = BrowserSessionTracker(
            now = { currentTime },
            onSessionCompleted = { completed.add(it) }
        )

        tracker.onDomainDetected("example.com", "com.android.chrome")
        currentTime = 6_000L
        tracker.onDomainDetected("other.org", "com.android.chrome") // pending transition
        assertTrue(tracker.hasActiveSession())
        assertTrue(tracker.hasPendingDomain())

        tracker.reset()

        assertFalse(tracker.hasActiveSession())
        assertFalse(tracker.hasPendingDomain())
        assertTrue(completed.isEmpty())
        assertNull(tracker.onBrowserLostFocus())
    }

    @Test
    fun tracker_ignoresBlankDomainAndShortSessions() {
        var currentTime = 1_000L
        val completed = mutableListOf<CompletedSession>()
        val tracker = BrowserSessionTracker(
            now = { currentTime },
            onSessionCompleted = { completed.add(it) }
        )

        tracker.onDomainDetected("   ", "com.android.chrome")
        assertFalse(tracker.hasActiveSession())

        tracker.onDomainDetected("example.com", "com.android.chrome")
        currentTime = 2_000L // 1s < 2s minimum
        assertNull(tracker.onBrowserLostFocus())
        assertTrue(completed.isEmpty())
    }

    @Test
    fun repository_discardsStaleSessionWriteAfterClearAllHistory() = runBlocking {
        val fakeDao = FakeBrowserVisitDao()
        val repo = BrowserHistoryRepository(fakeDao)

        val staleSession = CompletedSession(
            domain = "example.com",
            browserPackage = "com.android.chrome",
            startTimeMs = 1_000L,
            endTimeMs = 5_000L,
            durationMs = 4_000L,
            date = "2026-12-31"
        )
        val staleGen = repo.currentGeneration()

        // User clears history before the queued write executes.
        repo.clearAllBrowserHistory()

        val savedStale = repo.saveSession(staleSession, expectedGeneration = staleGen)
        assertFalse(savedStale)
        assertTrue(fakeDao.visits.isEmpty())

        // A fresh session captured after clear succeeds.
        val freshGen = repo.currentGeneration()
        val savedFresh = repo.saveSession(staleSession, expectedGeneration = freshGen)
        assertTrue(savedFresh)
        assertEquals(1, fakeDao.visits.size)
        assertEquals("example.com", fakeDao.visits.first().domain)
    }

    @Test
    fun repository_rejectsStaleWriteAfterInvalidatePendingSessions() = runBlocking {
        val fakeDao = FakeBrowserVisitDao()
        val repo = BrowserHistoryRepository(fakeDao)

        val session = CompletedSession(
            domain = "example.com",
            browserPackage = "com.android.chrome",
            startTimeMs = 1_000L,
            endTimeMs = 5_000L,
            durationMs = 4_000L,
            date = "2026-12-31"
        )
        val genBeforePause = repo.currentGeneration()

        // Tracking pause invalidates pending writes.
        repo.invalidatePendingSessions()

        val saved = repo.saveSession(session, expectedGeneration = genBeforePause)
        assertFalse(saved)
        assertTrue(fakeDao.visits.isEmpty())
    }

    @Test
    fun repository_rejectsPendingSaveWhenTrackingPausedBeforeLock() = runBlocking {
        val fakeDao = FakeBrowserVisitDao()
        val repo = BrowserHistoryRepository(fakeDao)

        val session = CompletedSession(
            domain = "example.com",
            browserPackage = "com.android.chrome",
            startTimeMs = 1_000L,
            endTimeMs = 5_000L,
            durationMs = 4_000L,
            date = "2026-12-31"
        )
        var trackingEnabled = true
        val gen = repo.currentGeneration()

        // Pause happens before saveSession checks consent inside the mutex.
        trackingEnabled = false

        val saved = repo.saveSession(
            session = session,
            expectedGeneration = gen,
            isTrackingStillEnabled = { trackingEnabled }
        )
        assertFalse(saved)
        assertTrue(fakeDao.visits.isEmpty())
    }

    @Test
    fun repository_clearRacingWithActiveSaveLeavesHistoryEmpty() = runBlocking {
        val firstInsertStarted = CompletableDeferred<Unit>()
        val releaseFirstInsert = CompletableDeferred<Unit>()
        val fakeDao = FakeBrowserVisitDao(
            onInsert = {
                firstInsertStarted.complete(Unit)
                releaseFirstInsert.await()
            }
        )
        val repo = BrowserHistoryRepository(fakeDao)

        val session = CompletedSession(
            domain = "example.com",
            browserPackage = "com.android.chrome",
            startTimeMs = 1_000L,
            endTimeMs = 5_000L,
            durationMs = 4_000L,
            date = "2026-12-31"
        )
        val gen = repo.currentGeneration()

        // Start a save that holds the mutex during insert.
        val saveDeferred = async { repo.saveSession(session, expectedGeneration = gen) }
        firstInsertStarted.await()

        // User clears history while insert is in progress.
        val clearDeferred = async { repo.clearAllBrowserHistory() }

        // Allow insert to finish; clear must then run and remove the row.
        releaseFirstInsert.complete(Unit)
        saveDeferred.await()
        clearDeferred.await()

        assertTrue(fakeDao.visits.isEmpty())
        // A late retry from the pre-clear generation is rejected.
        assertFalse(repo.saveSession(session, expectedGeneration = gen))
        assertTrue(fakeDao.visits.isEmpty())
    }

    private class FakeBrowserVisitDao(
        private val onInsert: (suspend () -> Unit)? = null
    ) : BrowserVisitDao {
        val visits = mutableListOf<BrowserVisitEntity>()

        override suspend fun insertVisit(visit: BrowserVisitEntity): Long {
            onInsert?.invoke()
            visits.add(visit)
            return visits.size.toLong()
        }

        override fun getVisitsForDate(dateKey: String): Flow<List<BrowserVisitEntity>> = flowOf(emptyList())
        override fun getVisitsBetween(startTime: Long, endTime: Long): Flow<List<BrowserVisitEntity>> = flowOf(emptyList())
        override fun getVisitsForDateRange(startDate: String, endDate: String): Flow<List<BrowserVisitEntity>> = flowOf(emptyList())
        override fun getAggregatedDomainUsage(startDate: String, endDate: String): Flow<List<DomainUsageAggregate>> = flowOf(emptyList())
        override fun getVisitsForDomain(domain: String, startDate: String, endDate: String): Flow<List<BrowserVisitEntity>> = flowOf(emptyList())
        override suspend fun deleteVisitsForDate(dateKey: String) {}
        override suspend fun deleteVisit(id: Long) {}
        override suspend fun clearAllBrowserHistory() {
            visits.clear()
        }
        override suspend fun deleteOldVisits(beforeDate: String) {}
        override suspend fun getTotalVisitCount(): Int = visits.size
    }
}
