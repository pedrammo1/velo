package dev.velo.downloader

import dev.velo.downloader.engine.FileActionHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class FileActionHelperTest {

    @Test
    fun resolvesExactMimeTypesFromFileExtensionOverGenericOctetStream() {
        assertEquals(
            "video/mp4",
            FileActionHelper.resolveMimeType("movie.mp4", "application/octet-stream")
        )
        assertEquals(
            "video/x-matroska",
            FileActionHelper.resolveMimeType("episode.MKV", null)
        )
        assertEquals(
            "audio/mpeg",
            FileActionHelper.resolveMimeType("song.mp3", "application/octet-stream")
        )
        assertEquals(
            "application/pdf",
            FileActionHelper.resolveMimeType("document.pdf", null)
        )
        assertEquals(
            "application/vnd.android.package-archive",
            FileActionHelper.resolveMimeType("velo.apk", "application/octet-stream")
        )
        assertEquals(
            "application/zip",
            FileActionHelper.resolveMimeType("bundle.zip", null)
        )
    }

    @Test
    fun fallsBackToStoredSpecificMimeOrWildcardWhenUnknownExtension() {
        assertEquals(
            "text/plain",
            FileActionHelper.resolveMimeType("README", "text/plain; charset=utf-8")
        )
        assertEquals(
            "*/*",
            FileActionHelper.resolveMimeType("archive.unknownext", "application/octet-stream")
        )
    }
}
