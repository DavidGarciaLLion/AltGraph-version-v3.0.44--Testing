package com.example.altgraph

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant

internal class HorizonLog(private val file: File, private val maxBytes: Long = 1024L * 1024L) {
    @Synchronized fun append(
        lat: Double, lng: Double, heading: Double, length: Double?, reason: String,
        guess: Double?, failure: String, ring: Boolean
    ) {
        val safeFailure = failure.replace('\n', ' ').replace('\r', ' ').take(512)
        val line = "${Instant.now()} lat=$lat lng=$lng heading=$heading mode=fast length=${length ?: "-"} " +
            "stop=$reason guess=${guess ?: "-"} fail=$safeFailure ring=$ring\n"
        val bytes = line.toByteArray(Charsets.UTF_8)
        require(bytes.size.toLong() <= maxBytes) { "Horizon log entry exceeds file limit" }
        val parent = requireNotNull(file.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw java.io.IOException("Cannot create horizon log directory")
        if (file.exists() && file.length() + bytes.size > maxBytes) {
            Files.move(file.toPath(), File(parent, "${file.name}.previous").toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        file.appendBytes(bytes)
    }
}
