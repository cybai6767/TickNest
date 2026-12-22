package com.studytimer.app.update

import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.io.File

class UpdatePolicyTest {
    @Test fun verifyDownloadedBytesAndRejectTruncationOrChanges() {
        val data = File.createTempFile("ticknest-test", ".bin")
        try {
            val asset = ApkAsset("unused", 3,
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
            data.writeText("abc")
            assertTrue(asset.matches(data))
            data.writeText("ab")
            assertFalse(asset.matches(data))
            data.writeText("abd")
            assertFalse(asset.matches(data))
        } finally {
            data.delete()
        }
    }

    @Test fun versionsCompareNumericallyAndSkipReinstalls() {
        assertEquals("0.0.10", newerVersion("v0.0.10", "0.0.3"))
        assertEquals("1.0.0", newerVersion("1.0.0", "0.9.9"))
        assertNull(newerVersion("v0.0.2", "0.0.3"))
        assertNull(newerVersion("v0.0.3", "0.0.3"))
        assertThrows(IllegalArgumentException::class.java) { newerVersion("v0.0.4-beta", "0.0.3") }
    }

    @Test fun onlyAcceptMatchingReleaseAssetAndDigest() {
        val name = "TickNest-0.0.4.apk"
        val url = "$RELEASES/download/v0.0.4/$name"
        val digest = "sha256:" + "ab".repeat(32)
        fun asset(link: String = url, size: Long = 1024L, hash: String = digest) =
            checkedAsset("v0.0.4", name, link, size, hash)
        assertNotNull(asset())
        assertNull(asset(url.replace("v0.0.4", "v0.0.2")))
        assertNull(asset(url.replace("github.com", "example.com")))
        assertNull(asset(size = 0))
        assertNull(asset(size = Long.MAX_VALUE))
        assertNull(asset(hash = ""))
    }

    @Test fun restrictRedirectsToHttpsGithubHosts() {
        assertTrue(trustedEndpoint(URI("https://release-assets.githubusercontent.com/asset")))
        assertFalse(trustedEndpoint(URI("http://github.com/")))
        assertFalse(trustedEndpoint(URI("https://github.com.example.org/")))
        assertFalse(trustedEndpoint(URI("https://github.com@other.org/")))
    }

    @Test fun onlyAcceptNewerReleaseSignedByInstalledKey() {
        val installed = PackageIdentity("app", "0.0.2", 2, setOf("key"), false)
        val next = installed.copy(version = "0.0.3", code = 3)
        fun accepts(candidate: PackageIdentity) = installed.accepts(candidate, "0.0.3")
        assertTrue(accepts(next))
        assertFalse(accepts(next.copy(version = "0.0.4")))
        assertFalse(accepts(next.copy(code = 2)))
        assertFalse(accepts(next.copy(id = "app.debug")))
        assertFalse(accepts(next.copy(debuggable = true)))
        assertFalse(accepts(next.copy(signers = setOf("another"))))
        assertFalse(accepts(next.copy(signers = emptySet())))
        assertFalse(installed.copy(debuggable = true).accepts(next, "0.0.3"))
    }
}
