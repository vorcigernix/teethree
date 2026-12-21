package com.example.teethree.ui

import com.example.teethree.data.ThreadFindGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadSearchScreenTest {
    @Test
    fun nearbyMessagesNameTheirTurnAndAuthorWhenTheLoadedHistoryKnowsThem() {
        val one = ThreadFindGroup("m", "run", startIndex = 4, count = 1)
        assertEquals("Turn 10 · Agent", findMatchHead(one, 10, "assistant"))
        assertEquals("Turn 7 · You", findMatchHead(one, 7, "user"))
        assertEquals("Plan", findMatchHead(one, null, "plan"))
        assertEquals("Turn 3", findMatchHead(one, 3, "checkpoint"))
        val several = one.copy(count = 3)
        assertEquals("Turn 4 · Agent · 3 matches", findMatchHead(several, 4, "assistant"))
    }

    @Test
    fun messagesFromBeforeTheLoadedPageKeepTheirPlaceInTheCount() {
        assertEquals("Match 5", findMatchHead(ThreadFindGroup("m", null, 4, 1), null, null))
        assertEquals("Matches 5–7", findMatchHead(ThreadFindGroup("m", null, 4, 3), null, null))
    }
}
