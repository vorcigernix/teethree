package com.example.teethree.awareness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostedLinksTest {
    @Test
    fun copiedThreadLinksOpenTheThreadWithEscapedIds() {
        assertEquals(
            AwarenessRoute.Thread("env 1", "thread+one"),
            parseAwarenessRoute("https://app.t3.codes/threads/env%201/thread%2Bone"),
        )
        assertEquals(
            AwarenessRoute.Thread("env", "thread"),
            parseAwarenessRoute("https://APP.T3.CODES:443/threads/env/thread/"),
        )
    }

    @Test
    fun aPromptIsReadFromTheQueryAsAFormWouldBe() {
        assertEquals(
            AwarenessRoute.Thread("env", "thread", "Fix the bug!"),
            parseAwarenessRoute("https://app.t3.codes/threads/env/thread?ref=x&prompt=Fix+the+bug%21&prompt=second"),
        )
        // Only the query counts: a fragment never reaches the composer.
        assertEquals(
            AwarenessRoute.Thread("env", "thread"),
            parseAwarenessRoute("https://app.t3.codes/threads/env/thread#prompt=hidden"),
        )
    }

    @Test
    fun aThreadsOwnPagesOpenTheThread() {
        assertEquals(
            AwarenessRoute.Thread("env", "thread"),
            parseAwarenessRoute("https://app.t3.codes/threads/env/thread/browser?tabId=tab-2"),
        )
        assertEquals(
            AwarenessRoute.Thread("env", "thread"),
            parseAwarenessRoute("https://app.t3.codes/threads/env/thread/files/src/app%20main.ts"),
        )
    }

    @Test
    fun otherAddressesAreNotThreadLinks() {
        for (value in
            listOf(
                "http://app.t3.codes/threads/env/thread",
                "https://app.t3.codes:8443/threads/env/thread",
                "https://someone@app.t3.codes/threads/env/thread",
                "https://evil.example/threads/env/thread",
                "https://app.t3.codes.evil.example/threads/env/thread",
                "https://app.t3.codes/threads/env",
                "https://app.t3.codes/threads//thread",
                "https://app.t3.codes/threads/env/%00",
                "https://app.t3.codes/new?prompt=Fix",
                "https://app.t3.codes/",
            )) assertNull(value, parseAwarenessRoute(value))
    }

    @Test
    fun sharedTextIsALinkOnlyWhenItIsNothingElse() {
        assertEquals(
            AwarenessRoute.Thread("env", "thread"),
            hostedThreadLink("  https://app.t3.codes/threads/env/thread\n"),
        )
        assertNull(hostedThreadLink("Look at https://app.t3.codes/threads/env/thread"))
        assertNull(hostedThreadLink("teethree://threads/env/thread"))
    }
}
