package com.flow115.app

import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.download.VideoDownloadManager
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.LibraryViewMode
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.data.model.SortOption
import com.flow115.app.data.model.VideoInfoResponse
import com.flow115.app.data.model.sortFileItems
import com.flow115.app.data.update.UpdateManifest
import com.flow115.app.data.update.formatFileBytes
import com.flow115.app.data.update.formatTransferSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoModelTest {

    @Test
    fun fileItemIdentifiesFolderAndPlayableVideo() {
        val folder = FileItem(categoryId = "100", fileId = "", name = "电影")
        assertTrue(folder.isFolder)
        assertFalse(folder.isPlayableVideo)

        val video = FileItem(
            fileId = "999",
            pickCode = "pc12345",
            name = "demo.mkv",
            rawIsVideo = 1,
            rawStar = 1,
            rawSize = (1024L * 1024L * 512L).toString(),
            playLongSeconds = 3665.0,
            watchedSeconds = 1832
        )
        assertFalse(video.isFolder)
        assertTrue(video.isPlayableVideo)
        assertTrue(video.isStarred)
        assertEquals("1:01:05", video.formattedDuration())
        assertEquals("512.0 MB", video.formattedSize())
        assertTrue(video.progressFraction in 0.49f..0.51f)
    }

    @Test
    fun videoInfoPrioritizesM3u8AndOriginalUrls() {
        val info = VideoInfoResponse(
            videoUrl = "https://v.anxia.com/stream.m3u8",
            originFileUrl = "https://cdn.115.com/origin.mp4"
        )
        assertEquals("https://v.anxia.com/stream.m3u8", info.bestM3u8OrPlayableUrl())
        assertEquals("https://cdn.115.com/origin.mp4", info.bestOriginalUrl())
    }

    @Test
    fun sortItemsHandlesAllFiveSortOptionsCorrectly() {
        val a = FileItem(fileId = "1", name = "Beta.mp4", rawSize = "200", createTime = "1000", modifiedTime = "3000", playLongSeconds = 60.0)
        val b = FileItem(fileId = "2", name = "alpha.mp4", rawSize = "500", createTime = "2000", modifiedTime = "1000", playLongSeconds = 300.0)
        val c = FileItem(fileId = "3", name = "Gamma.mp4", rawSize = "100", createTime = "1500", modifiedTime = "2000", playLongSeconds = 0.0)
        val input = listOf(a, b, c)

        assertEquals(listOf("2", "3", "1"), sortFileItems(input, SortOption.NEWEST).map { it.fileId })
        assertEquals(listOf("1", "3", "2"), sortFileItems(input, SortOption.MODIFIED).map { it.fileId })
        assertEquals(listOf("2", "1", "3"), sortFileItems(input, SortOption.NAME_ASC).map { it.fileId })
        assertEquals(listOf("2", "1", "3"), sortFileItems(input, SortOption.SIZE_DESC).map { it.fileId })
        assertEquals(listOf("2", "1", "3"), sortFileItems(input, SortOption.DURATION_DESC).map { it.fileId })
    }

    @Test
    fun updateManifestDetectsNewerVersionAndFormatsTransferMetrics() {
        val manifest = UpdateManifest(
            versionCode = 6,
            versionName = "1.0.5",
            apkUrl = "https://drive.usercontent.google.com/download?id=abc&export=download&confirm=t",
            sizeBytes = 2_621_440L
        )
        assertTrue(manifest.isNewerThan(5))
        assertFalse(manifest.isNewerThan(6))
        assertFalse(manifest.copy(apkUrl = "").isNewerThan(1))
        assertEquals("2.50 MB", formatFileBytes(2_621_440L))
        assertEquals("1.5 MB/s", formatTransferSpeed(1_572_864L))
    }

    @Test
    fun fileItemRecognizesImagesAndGuessesMimeTypes() {
        val photo = FileItem(fileId = "10", name = "cover.jpg", ext = "jpg")
        val mkv = FileItem(fileId = "11", name = "movie.mkv", ext = "mkv", rawIsVideo = 1)
        val zip = FileItem(fileId = "12", name = "archive.zip", ext = "zip")

        assertTrue(photo.isImage)
        assertFalse(photo.isVideo)
        assertEquals("image/jpeg", photo.guessMimeType())
        assertEquals("video/x-matroska", mkv.guessMimeType())
        assertEquals("application/zip", zip.guessMimeType())
    }

    @Test
    fun loginClientChannelDetectsIndependentAndLegacySessionsFromCookie() {
        assertEquals(LoginClientChannel.TV, LoginClientChannel.detectFromCookie("UID=123456_I1_1710000000; CID=abc; SEID=xyz"))
        assertEquals(LoginClientChannel.IPAD, LoginClientChannel.detectFromCookie("CID=abc; UID=123456_H1_1710000000"))
        assertEquals(LoginClientChannel.ALIPAY_MINI, LoginClientChannel.detectFromCookie("UID=123456_R2_1710000000"))
        assertEquals(LoginClientChannel.WECHAT_MINI, LoginClientChannel.detectFromCookie("UID=123456_R1_1710000000"))
        assertEquals(LoginClientChannel.QANDROID, LoginClientChannel.detectFromCookie("UID=123456_M1_1710000000"))
        assertEquals(LoginClientChannel.WEB, LoginClientChannel.detectFromCookie("UID=123456_A1_1710000000"))

        assertFalse(LoginClientChannel.TV.conflictsWithPc)
        assertFalse(LoginClientChannel.ALIPAY_MINI.conflictsWithPc)
        assertTrue(LoginClientChannel.WEB.conflictsWithPc)
        assertEquals(LoginClientChannel.TV, LoginClientChannel.fromAppOrDefault("unknown_app"))
    }

    @Test
    fun downloadQueueStateAndFileNameSanitizerBehaveSafely() {
        assertTrue(MediaDownloadState.Queued.isActive)
        assertTrue(MediaDownloadState.Resolving.isActive)
        assertTrue(MediaDownloadState.Downloading(50L, 100L, 10L).isActive)
        assertFalse(MediaDownloadState.Completed("相册 Movies/Flow115").isActive)
        assertFalse(MediaDownloadState.Failed("timeout").isActive)
        assertEquals(50, MediaDownloadState.Downloading(50L, 100L, 10L).percent)

        assertEquals("a_b_c.mp4", VideoDownloadManager.sanitizeFileName("a/b:c.mp4"))
        assertEquals(listOf(LibraryViewMode.GRID, LibraryViewMode.LIST), LibraryViewMode.entries)
    }
}
