package io.github.kry4onok.mediahub.client.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ServerAddressTest {
    @Test
    fun canonicalOriginRetainsPortAndDropsTrailingSlash() {
        assertEquals("http://localhost:8080", ServerAddress.parse(" http://LOCALHOST:8080/ ").origin)
        assertEquals("https://example.com", ServerAddress.parse("https://example.com:443").origin)
    }

    @Test
    fun rejectsCredentialsPathsAndNonHttpSchemes() {
        for (invalid in listOf(
            "",
            "localhost:8080",
            "file:///tmp/api",
            "http://user:pass@localhost:8080",
            "http://localhost:8080/api",
            "https://example.com?token=secret",
        )) {
            assertFailsWith<IllegalArgumentException>(invalid) { ServerAddress.parse(invalid) }
        }
    }

    @Test fun ipv6OriginsRemainCanonicalAfterSavingAndRestoring() {
        for (origin in listOf("http://[::1]:8080", "https://[2001:db8::1]", "http://[::ffff:192.168.1.1]:8080")) {
            assertEquals(origin, ServerAddress.parse(origin).origin)
            assertEquals(origin, ServerAddress.parse(ServerAddress.parse(origin).origin).origin)
        }
    }

    @Test fun rejectsMalformedAuthorityInsteadOfSavingUnusableOrigin() {
        for (origin in listOf(
            "http://",
            "http:///",
            "http://a%",
            "http://a%20b",
            "http://[::1",
            "http://[[::1]]",
            "http://[:::1]",
            "http://a:abc",
            "http://a:65536",
            "http://a:",
            "http://-bad",
            "http://bad..host",
            "http://256.1.1.1",
        )) {
            assertFailsWith<IllegalArgumentException>(origin) { ServerAddress.parse(origin) }
        }
    }
}
