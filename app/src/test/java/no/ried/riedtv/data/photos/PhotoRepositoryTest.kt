package no.ried.riedtv.data.photos

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhotoRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val photo = Photo("https://x/a.jpg", "A · CC BY 4.0")

    @Test fun offlineBootWithEmptyCacheRecoversWhenNetworkComes() = runTest {
        var calls = 0
        val repo = PhotoRepository(File(tmp.root, "c.json"), FolderSource(tmp.newFolder("own")),
            fetchCommons = { calls++; if (calls < 3) null else listOf(photo) }, retryMs = 10)
        val emitted = repo.photos(setOf(BgSource.COMMONS)).take(2).toList()
        assertEquals(listOf(emptyList(), listOf(photo)), emitted)
        assertEquals(3, calls)
    }

    @Test fun cachedListIsEmittedFirstWhenFresh() = runTest {
        val cache = File(tmp.root, "c.json")
        val first = PhotoRepository(cache, FolderSource(tmp.newFolder("a")), fetchCommons = { listOf(photo) }, retryMs = 10)
        first.photos(setOf(BgSource.COMMONS)).take(2).toList()
        val second = PhotoRepository(cache, FolderSource(tmp.newFolder("b")), fetchCommons = { error("must not refetch a fresh cache") }, retryMs = 10)
        assertEquals(listOf(photo), second.photos(setOf(BgSource.COMMONS)).first())
    }
}
private typealias File = java.io.File
