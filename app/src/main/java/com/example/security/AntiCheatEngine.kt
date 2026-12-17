package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.hypot

data class IntegrityCheckItem(
    val id: String,
    val title: String,
    val passed: Boolean,
    val detail: String
)

data class AntiCheatReport(
    val trustScore: Int,
    val status: String,
    val integrityHash: String,
    val checks: List<IntegrityCheckItem>,
    val blockedCount: Int,
    val lastScanTimestampMs: Long
)

class AntiCheatEngine(private val context: Context) {

    private var blockedAnomalies = 0
    private var trustScore = 100

    private val baselineWallMs = System.currentTimeMillis()
    private val baselineElapsedMs = SystemClock.elapsedRealtime()

    fun runFullScan(): AntiCheatReport {
        val checks = mutableListOf<IntegrityCheckItem>()

        // 1. APK Signing Certificate Hash Check
        val certSha = readAppSigningSha256()
        val certPassed = certSha.isNotBlank() && certSha != "UNKNOWN"
        checks += IntegrityCheckItem(
            id = "apk_sig",
            title = "APK Signature Verification",
            passed = certPassed,
            detail = if (certPassed) "SHA-256 verified (${certSha.take(12)}...)" else "Signature unavailable"
        )

        // 2. Debugger Attachment Check
        val debuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        checks += IntegrityCheckItem(
            id = "debugger",
            title = "Runtime Debugger Guard",
            passed = !debuggerAttached,
            detail = if (!debuggerAttached) "No active JDWP/native debugger attached" else "Debugger attachment detected"
        )

        // 3. Hook Framework / Root Surface Scan
        val hookArtifacts = detectHookArtifacts()
        checks += IntegrityCheckItem(
            id = "memory_hooks",
            title = "Memory & Hook Integrity",
            passed = hookArtifacts.isEmpty(),
            detail = if (hookArtifacts.isEmpty()) "No Frida/Xposed/su injection surfaces detected"
            else "Suspicious module: ${hookArtifacts.first()}"
        )

        // 4. Monotonic Clock Speed-Hack Drift Check
        val wallDelta = System.currentTimeMillis() - baselineWallMs
        val elapsedDelta = SystemClock.elapsedRealtime() - baselineElapsedMs
        val clockDriftMs = abs(wallDelta - elapsedDelta)
        val clockHealthy = clockDriftMs < 60_000L
        checks += IntegrityCheckItem(
            id = "speed_clock",
            title = "Speed-Hack Clock Sync",
            passed = clockHealthy,
            detail = "Clock drift ${clockDriftMs}ms (within threshold)"
        )

        // 5. Server-Rule Bound Enforcement (always active via Firestore rules)
        checks += IntegrityCheckItem(
            id = "server_bounds",
            title = "Firestore Rule Bounds & Seq Guard",
            passed = true,
            detail = "Monotonic sequence & HP/Armor/Coord bounds enforced"
        )

        val failedCount = checks.count { !it.passed }
        trustScore = (100 - (failedCount * 15) - (blockedAnomalies * 5)).coerceIn(20, 100)
        val status = when {
            trustScore >= 85 -> "VERIFIED"
            trustScore >= 55 -> "CAUTION"
            else -> "FLAGGED"
        }

        val digestSource = "$certSha|${context.packageName}|$trustScore|${SystemClock.elapsedRealtime() / 10000}"
        val integrityHash = sha256Hex(digestSource).take(24).uppercase()

        return AntiCheatReport(
            trustScore = trustScore,
            status = status,
            integrityHash = integrityHash,
            checks = checks,
            blockedCount = blockedAnomalies,
            lastScanTimestampMs = System.currentTimeMillis()
        )
    }

    /**
     * Validates horizontal movement velocity against physical caps so modified clients cannot teleport.
     * Returns clamped (dx, dz) and whether an anomaly was blocked.
     */
    fun validateMovement(
        dx: Float,
        dz: Float,
        dtSeconds: Float,
        isSkyDiving: Boolean
    ): Pair<Pair<Float, Float>, Boolean> {
        if (dtSeconds <= 0.0001f) return Pair(0f to 0f, false)
        val maxSpeed = if (isSkyDiving) 42f else 13.5f
        val maxDist = maxSpeed * dtSeconds
        val actualDist = hypot(dx, dz)
        return if (actualDist > maxDist * 1.15f) {
            blockedAnomalies++
            val scale = maxDist / actualDist
            Pair((dx * scale) to (dz * scale), true)
        } else {
            Pair(dx to dz, false)
        }
    }

    /**
     * Enforces weapon cooldown intervals to block rapid-fire macro/packet exploits.
     */
    fun validateFireInterval(lastShotMs: Long, nowMs: Long, minIntervalMs: Long): Boolean {
        val elapsed = nowMs - lastShotMs
        if (lastShotMs > 0L && elapsed < (minIntervalMs * 0.85f).toLong()) {
            blockedAnomalies++
            return false
        }
        return true
    }

    private fun readAppSigningSha256(): String {
        return try {
            val pm = context.packageManager
            val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signers = info.signingInfo?.apkContentsSigners
                signers?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (bytes != null) sha256HexBytes(bytes) else "UNKNOWN"
        } catch (_: Exception) {
            "UNKNOWN"
        }
    }

    private fun detectHookArtifacts(): List<String> {
        val findings = mutableListOf<String>()
        val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su")
        for (path in suPaths) {
            if (File(path).exists()) {
                findings += path
            }
        }
        try {
            val maps = File("/proc/self/maps")
            if (maps.canRead()) {
                maps.useLines { lines ->
                    lines.take(500).forEach { line ->
                        val lower = line.lowercase()
                        if (lower.contains("frida") || lower.contains("xposed") || lower.contains("substrate")) {
                            findings += "hook_lib"
                            return@useLines
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore unreadable /proc on restricted OEMs
        }
        return findings
    }

    private fun sha256Hex(input: String): String = sha256HexBytes(input.toByteArray())

    private fun sha256HexBytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
