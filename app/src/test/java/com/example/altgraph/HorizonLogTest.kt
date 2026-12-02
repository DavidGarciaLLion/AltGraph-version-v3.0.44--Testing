package com.example.altgraph

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class HorizonLogTest {
    @Test fun writesOneLineAndRotatesWithinLimit() {
        val directory = Files.createTempDirectory("horizon-log-test").toFile()
        try {
            val file = java.io.File(directory, "horizon_log.txt")
            val log = HorizonLog(file, 220)
            log.append(1.0, 2.0, 301.0, 120.0, "junction", 30.0, "some\nerror", true)
            val first = file.readText()
            assertEquals(1, first.lines().count { it.isNotEmpty() })
            assertTrue(first.contains("stop=junction"))
            assertTrue(first.contains("fail=some error"))
            log.append(1.0, 2.0, 301.0, null, "superseded", null, "", false)
            assertTrue(file.length() <= 220)
            assertTrue(java.io.File(directory, "horizon_log.txt.previous").isFile)
        } finally {
            directory.deleteRecursively()
        }
    }
}
