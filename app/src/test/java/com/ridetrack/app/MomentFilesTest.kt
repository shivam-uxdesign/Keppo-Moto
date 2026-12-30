package com.ridetrack.app

import com.ridetrack.app.moments.MomentFiles
import com.ridetrack.app.moments.MomentFiles.OnDrive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MomentFilesTest {
    @Test
    fun aMomentsFilesAreAllNamedForTheBackup() {
        val s = MomentFiles.sidecars("video-1-abc.mp4")
        assertEquals(
            listOf(
                "video-1-abc.engine.m4a", "video-1-abc.talk.csv", "video-1-abc.pair.mp4", "video-1-abc.pair.jpg",
                "video-1-abc.pair.json", "video-1-abc.layout.json", "video-1-abc.mp4.lines.json", "video-1-abc.mp4.seen.json",
                "video-1-abc.mp4.sound.json",
            ),
            s,
        )
        // A laid-out file shares the engine sound and marks of the clip it came from.
        assertTrue("video-1-abc.engine.m4a" in MomentFiles.sidecars("video-1-abc.dual.mp4"))
        assertEquals(listOf("p.jpg", "p.thumb.jpg"), MomentFiles.all("p.jpg", "p.thumb.jpg").take(2))
    }

    @Test
    fun onDriveOnlyWhenEveryFileIsThereAtItsSize() {
        val local = mapOf("a.mp4" to 100L, "a.pair.mp4" to 50L)
        assertEquals(OnDrive.ALL, MomentFiles.onDrive(local, mapOf("a.mp4" to 100L, "a.pair.mp4" to 50L, "b.mp4" to 9L)))
        assertEquals(OnDrive.SOME, MomentFiles.onDrive(local, mapOf("a.mp4" to 100L)))
        // A file changed since (a new caption): not up to date.
        assertEquals(OnDrive.SOME, MomentFiles.onDrive(local, mapOf("a.mp4" to 100L, "a.pair.mp4" to 49L)))
        assertEquals(OnDrive.NONE, MomentFiles.onDrive(local, emptyMap()))
    }
}
