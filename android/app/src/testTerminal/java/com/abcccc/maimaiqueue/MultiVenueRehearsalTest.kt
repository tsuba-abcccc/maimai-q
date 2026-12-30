package com.abcccc.maimaiqueue

import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Run via deploy/rehearse_multi_venue.py --android. Only a disposable loopback fixture is accepted. */
class MultiVenueRehearsalTest {
    private val token = "m".repeat(32)
    private val queueId = UUID.randomUUID().toString()

    // Use the app's identity headers, snapshot builder and parsers. The transport here substitutes
    // for Android's device-specific identity storage and HTTPS connection to an installed server.
    private inner class Terminal(val root: String, val device: String, val venue: String) {
        val identity = TerminalRuntimeIdentity(device, UUID.randomUUID().toString(), 1)
        val admin = ManagementApi(root, token, venueId = venue)

        fun request(path: String, body: JSONObject? = null, expected: Int = 200): String {
            val connection = URL(root + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 3000
                connection.readTimeout = 5000
                connection.setRequestProperty("Authorization", "Bearer " + "s".repeat(32))
                connection.setTerminalIdentityHeaders(identity)
                connection.setQueueSchemaHeaders(CURRENT_SCHEMA_VERSION, venue)
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = connection.responseCode
                val stream = if (code < 400) connection.inputStream else connection.errorStream
                val result = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                assertEquals("$device $path $result", expected, code)
                return result
            } finally {
                connection.disconnect()
            }
        }

        fun register(instance: String) {
            val reply = request("/api/queue-terminal/installation", JSONObject().put("venue_id", venue))
            val installed = parseTerminalInstallationIdentity(JSONObject(reply))
            assertEquals(instance, installed.instanceId)
            assertEquals(venue, installed.venueId)
        }

        fun publish(revision: Long, profile: PlayerProfile, registered: Boolean = false, conflict: Boolean = false) {
            val now = System.currentTimeMillis()
            val waiting = if (registered) listOf(Registration(
                key = 1, displayId = profile.nickname, preference = PlayPreference.SOLO,
                isTemporary = false, playerProfileId = profile.id, createdAtMillis = now
            )) else emptyList()
            val state = PersistedQueueState(
                queueId = queueId, revision = revision,
                machineA = MachineQueue(waiting = waiting), machineB = MachineQueue(),
                machineAStatus = MachineStatus(), machineBStatus = MachineStatus(),
                registrationOpen = true, nextRegistrationKey = 2, savedAtMillis = now
            )
            val report = TerminalStatusReport(
                batteryPercent = 80, charging = true, appVersion = "1.7.1", appBuild = 100,
                deviceModel = "Test", androidVersion = "15", lastSyncError = null,
                sizeLevel = 1, sizeLevelCount = 7, terminalName = device, capturedAtMillis = now
            )
            val snapshot = buildQueueSyncSnapshot(
                state, device, now, venueId = venue, terminalName = device, playerProfiles = listOf(profile),
                displaySettings = QueuePublicDisplaySettings(
                    managementPolicySupported = true, managementAppBound = true, managementPolicyRevision = 1
                ),
                privateExtras = TerminalPrivateUploadExtras(terminalStatus = report.toJson())
            )
            val result = request("/api/queue-status", snapshot, if (conflict) 409 else 204)
            if (conflict) assertEquals("PLAYER_IN_OTHER_VENUE", JSONObject(result).getString("code"))
        }

        fun profiles() = parsePlayerProfileSyncPayload(request("/api/queue-terminal/profiles")).profiles
        fun commands() = parseRemoteTerminalCommands(request("/api/queue-terminal/commands"))
        fun receipt(id: String, expected: Int = 200) = request(
            "/api/queue-terminal/commands/$id/result",
            JSONObject().put("status", "APPLIED").put("detail", "模拟执行完成"), expected
        )
    }

    @Test fun twoTerminalsAndManagement() = runBlocking {
        val port = System.getenv("MAIMAI_Q_REHEARSAL_PORT")?.toIntOrNull()
        assumeTrue(port != null && port in 1..65535)
        val root = "http://127.0.0.1:$port"
        val admin = ManagementApi(root, token)
        val first = admin.readDirectory()
        val a = Terminal(root, "terminal-1", first.active.single().id)
        a.register(first.id)
        admin.call("POST", VENUES_API, JSONObject().put("request_id", UUID.randomUUID().toString()).put("name", "乙店"))
        val second = admin.readDirectory().venues.single { !it.active }
        val b = Terminal(root, "terminal-2", second.id)
        b.admin.call("POST", "$VENUES_API/${second.id}/enable")
        assertEquals(2, admin.readDirectory().active.size)
        b.register(first.id)

        val initial = PlayerProfile(
            id = UUID.randomUUID().toString(), nickname = "测试玩家", gender = PlayerGender.UNDISCLOSED,
            defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN, qqNumber = "12345678"
        )
        a.publish(1, initial)
        val baseline = a.profiles().single()
        b.publish(10, baseline)
        assertEquals(a.venue, a.admin.fetchOverview().venueId)
        assertEquals(b.venue, b.admin.fetchOverview().venueId)
        assertEquals(1L, a.admin.fetchOverview().queueRevision)
        assertEquals(10L, b.admin.fetchOverview().queueRevision)

        val check = b.admin.requestTerminalUpdateCheck()
        assertTrue(a.commands().isEmpty())
        assertEquals(check.commandId, (b.commands().single() as CheckForUpdateCommand).commandId)
        a.receipt(check.commandId, 404)
        b.receipt(check.commandId)
        assertEquals("APPLIED", b.admin.fetchCommand(check.commandId).status)

        // Prepare both offline edits from the same original profile, then reconnect B before A.
        fun edit(terminal: Terminal, changed: PlayerProfile): PlayerProfile =
            stampChangedPlayerProfileFields(baseline, changed.copy(
                revision = baseline.revision + 1, updatedAtMillis = baseline.updatedAtMillis + 1
            )) { PlayerProfileFieldClock(100, terminal.device, UUID.randomUUID().toString()) }
        val nickname = edit(a, baseline.copy(nickname = "甲改昵称"))
        val preference = edit(b, baseline.copy(defaultPreference = ProfilePlayPreference.SOLO))
        b.publish(11, preference)
        a.publish(2, nickname)
        val merged = reconcileClockedProfile(nickname, a.profiles().single())
        assertEquals("甲改昵称", merged.nickname)
        assertEquals(ProfilePlayPreference.SOLO, merged.defaultPreference)
        assertEquals(merged.nickname, b.profiles().single().nickname)
        assertEquals(merged.fieldClocks, b.profiles().single().fieldClocks)

        a.publish(3, merged, registered = true)
        b.publish(12, merged, registered = true, conflict = true)
        assertEquals(11L, b.admin.fetchOverview().queueRevision)
        a.request("/__fixture__/expire-first", JSONObject(), 204)
        assertFalse(a.admin.fetchOverview().terminalOnline)
        b.publish(13, merged, registered = true)
        a.publish(4, merged, registered = true, conflict = true)
        assertEquals(3L, a.admin.fetchOverview().queueRevision)
        a.publish(5, merged)
        assertTrue(a.admin.fetchOverview().terminalOnline)
        assertEquals(13L, b.admin.fetchOverview().queueRevision)

        // A deletion already claimed by A must yield to a new registration in B.
        b.publish(14, merged)
        val saved = a.admin.fetchOverview().profiles.single()
        val deletion = a.admin.deleteProfile(saved.id, saved.profileRevision, saved.updatedAtMillis)
        assertEquals(deletion.commandId, (a.commands().single() as PlayerProfileDeleteCommand).commandId)
        b.publish(15, merged, registered = true)
        assertTrue(isRefusedProfileDeletion(JSONObject(a.receipt(deletion.commandId))))
        assertEquals("REJECTED", a.admin.fetchCommand(deletion.commandId).status)
        assertEquals(merged.id, a.profiles().single().id)
        assertEquals(merged.nickname, b.profiles().single().nickname)
    }
}
