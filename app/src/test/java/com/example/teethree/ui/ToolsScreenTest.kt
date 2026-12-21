package com.example.teethree.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolsScreenTest {
    @Test
    fun folderCountsReadAsWords() {
        assertEquals("0 items", folderItemCount(0, truncated = false))
        assertEquals("1 item", folderItemCount(1, truncated = false))
        assertEquals("8 items", folderItemCount(8, truncated = false))
    }

    @Test
    fun aListingTheServerCutShortSaysThereAreMore() {
        assertEquals("500+ items", folderItemCount(500, truncated = true))
        assertEquals("1+ items", folderItemCount(1, truncated = true))
    }

    @Test
    fun foldersInAHomeDirectoryStartWithATilde() {
        assertEquals("~/Dev/betterpipes", homeRelativePath("/Users/dev/Dev/betterpipes"))
        assertEquals("~", homeRelativePath("/home/dev"))
        assertEquals("~\\code", homeRelativePath("C:\\Users\\dev\\code"))
        assertEquals("/Users/Shared/app", homeRelativePath("/Users/Shared/app"))
        assertEquals("/Users", homeRelativePath("/Users"))
        assertEquals("/srv/app", homeRelativePath("/srv/app"))
    }
}
