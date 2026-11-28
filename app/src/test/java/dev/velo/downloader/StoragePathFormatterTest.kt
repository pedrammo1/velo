package dev.velo.downloader

import dev.velo.downloader.engine.StoragePathFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class StoragePathFormatterTest {

    @Test
    fun formatsPrimaryAndExternalVolumeDocumentIdsCleanly() {
        assertEquals(
            "Internal Storage / Download / Movies",
            StoragePathFormatter.formatTreeDocumentId("primary:Download/Movies")
        )
        assertEquals(
            "Internal Storage",
            StoragePathFormatter.formatTreeDocumentId("primary:")
        )
        assertEquals(
            "SD Card / Videos",
            StoragePathFormatter.formatTreeDocumentId("1A2B-3C4D:Videos")
        )
        assertEquals(
            "Custom Folder",
            StoragePathFormatter.formatTreeDocumentId(null)
        )
    }
}
