package com.abcccc.maimaiqueue.player

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.security.MessageDigest

/**
 * Holds PlayerQueueActions (使用移动设备操作队列, 1.4.0; 1.4.1) to the website's playerQueueActions.js:
 * the same gates, parts of a position's sheet and of a single registration's, the machine's
 * 结束本轮, no-show cards, confirmations, requests and the results of the on-site confirmation for
 * the queue page's scenario snapshots, word for word. The expected answers were written by the website's own
 * code (public-site/scripts/export-player-queue-action-fixtures.mjs).
 *
 * A field left out and a field that is null compare as equal.
 */
class PlayerQueueActionParityTest {
    private val fixtures = JSONObject(
        checkNotNull(javaClass.getResource("/player-queue-action-fixtures.json")) { "fixtures missing" }.readText()
    )
    private val now = fixtures.getLong("now")
    private val snapshots = fixtures.getJSONObject("snapshots")
    private val accessSources = fixtures.getJSONObject("access")
    private val onSiteAnswers = fixtures.getJSONObject("on_site_answers")
    private val read = mutableMapOf<String, Pair<QueueSnapshotData, Map<String, RegistrationExtras>>>()

    private fun snapshot(name: String): Pair<QueueSnapshotData, Map<String, RegistrationExtras>> = read.getOrPut(name) {
        val data = JSONObject(snapshots.getJSONObject(name).toString())
        data.put("received_at", now - 10_000)
        QueueSnapshot.read(data, now) to PlayerQueueActions.collectRegistrationExtras(data)
    }

    private fun access(key: String): PlayerQueueAccess? {
        val source = accessSources.opt(key)
        if (source == null || source == JSONObject.NULL) return PlayerQueueActions.readAccess(null)
        return PlayerQueueActions.readAccess(JSONObject().put("player_queue_actions", source))
    }

    @Test
    fun theFixturesBelongToTheWebsitesCurrentModule() {
        val module = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "public-site/src/queue/playerQueueActions.js") }
            .firstOrNull(File::isFile) ?: return
        val hash = MessageDigest.getInstance("SHA-256").digest(module.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(
            "playerQueueActions.js has changed: run node public-site/scripts/export-player-queue-action-fixtures.mjs and change PlayerQueueActions.kt with it",
            fixtures.getJSONObject("source").getString("playerQueueActions.js"),
            hash
        )
    }

    @Test
    fun everyCaseAnswersAsTheWebsite() {
        val cases = fixtures.getJSONArray("cases")
        val mismatches = mutableListOf<String>()
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val fn = case.getString("fn")
            val args = case.getJSONObject("args")
            val actual = try {
                answer(fn, args)
            } catch (error: Exception) {
                "threw $error"
            }
            val expected = case.opt("result")
            if (!same(expected, actual)) mismatches += "$fn $args\n  website: $expected\n  app:     $actual"
        }
        if (mismatches.isNotEmpty()) fail("${mismatches.size} of ${cases.length()} differ:\n" + mismatches.take(15).joinToString("\n"))
    }

    private fun answer(fn: String, args: JSONObject): Any? {
        when (fn) {
            "readAccess" -> return access(args.getString("access"))?.let(::accessJson)
            "accessGate" -> return gateJson(
                PlayerQueueActions.accessGate(access(args.getString("access")), args.getBoolean("terminalOnline"), args.getBoolean("busy"))
            )
            "successTitle" -> return PlayerQueueCopy.successTitle(
                args.getString("action"),
                args.getBoolean("startsNext")
            )
            "copy" -> {
                val name = args.getString("name")
                val group = args.getBoolean("group")
                return JSONArray(
                    listOf(
                        PlayerQueueCopy.operatorNote(name),
                        PlayerQueueCopy.removalOperatorNote(name, group),
                        PlayerQueueCopy.affectedOperatorNote(name),
                        PlayerQueueCopy.removalReminder(group),
                        PlayerQueueCopy.removalNoShowExplanation(group)
                    )
                )
            }
            "onSiteConfirmationResult" -> return resultJson(onSiteResult(args.getString("answer")))
            "onSiteConfirmationOutcome" -> return resultJson(
                PlayerQueueActions.onSiteConfirmationOutcome(
                    if (args.isNull("answer")) null else onSiteResult(args.getString("answer")),
                    access(args.getString("access"))
                )
            )
            "onSiteConfirmationError" -> return resultJson(
                PlayerQueueActions.onSiteConfirmationError(if (args.isNull("message")) null else args.getString("message"))
            )
        }
        val (data, extras) = snapshot(args.getString("snapshot"))
        if (fn == "extras") {
            return JSONObject().apply {
                extras.toSortedMap().forEach { (id, extra) ->
                    put(
                        id,
                        JSONObject()
                            .put("nextGroup", extra.nextGroup ?: JSONObject.NULL)
                            .put("deferOneRoundUsed", extra.deferOneRoundUsed)
                            .put("onlineRegistrationNotPlayed", extra.onlineRegistrationNotPlayed)
                    )
                }
            }
        }
        val machine = data.machines.first { it.id == args.getString("machine") }
        when (fn) {
            "nextWaitingGroup" -> return JSONArray(PlayerQueueActions.nextWaitingGroup(machine, extras).map { it.registrationId })
            "machineRoundButton" -> return PlayerQueueActions.machineRoundButton(
                access(args.getString("access")),
                machine,
                now + args.getLong("now"),
                args.getBoolean("terminalOnline"),
                args.getBoolean("busy"),
                args.getBoolean("closingGrace")
            )?.let { JSONObject().put("enabled", it.enabled).put("reason", it.reason).put("gate", gateJson(it.gate)) }
            "endRoundTexts" -> {
                val texts = PlayerQueueActions.endRoundTexts(
                    machine,
                    PlayerQueueActions.nextWaitingGroup(machine, extras),
                    args.getString("nextName"),
                    args.getBoolean("closingGrace")
                )
                return JSONObject().put("main", texts.main).put("remove", texts.remove).put("endOnly", texts.endOnly)
            }
        }
        val index = if (args.isNull("index")) null else args.getInt("index")
        val isPlaying = index == null
        val position = if (index == null) machine.playing else machine.waitingPositions[index].registrations
        // One registration of the position (1.4.1): the cases that name it take it alone.
        val single = if (args.has("registration")) position[args.getInt("registration")] else null
        val registrations = single?.let(::listOf) ?: position
        return when (fn) {
            "registrationActions" -> PlayerQueueActions.registrationActions(
                access(args.getString("access")),
                machine,
                single,
                isPlaying,
                extras,
                now + args.getLong("now"),
                args.getBoolean("terminalOnline"),
                args.getBoolean("busy"),
                args.optBoolean("closingGrace", false)
            )?.let(::registrationActionsJson)
            "ownActions" -> PlayerQueueActions.ownActions(
                access(args.getString("access")),
                machine,
                single,
                isPlaying,
                extras,
                now + args.getLong("now"),
                args.getBoolean("terminalOnline"),
                args.getBoolean("busy"),
                args.optBoolean("closingGrace", false)
            )?.let {
                JSONObject().put("gate", gateJson(it.gate)).put("endRound", endRoundJson(it.endRound)).put("correction", correctionJson(it.correction))
            }
            "withdrawRegistrationText" -> PlayerQueueActions.withdrawRegistrationText(machine, checkNotNull(single))
            "withdrawConfirmationText" -> PlayerQueueActions.withdrawConfirmationText(machine, registrations)
            "moveIntoPlayingText" -> PlayerQueueActions.moveIntoPlayingText(machine, checkNotNull(single))
            "removalFixedPairNotice" -> PlayerQueueActions.removalFixedPairNotice(registrations)
            "roundJustStarted" -> PlayerQueueActions.roundJustStarted(machine, now + args.getLong("now"))
            "positionActions" -> PlayerQueueActions.positionActions(
                access(args.getString("access")),
                machine,
                registrations,
                isPlaying,
                extras,
                now + args.getLong("now"),
                args.getBoolean("terminalOnline"),
                args.getBoolean("busy"),
                args.optBoolean("closingGrace", false)
            )?.let(::actionsJson)
            "noShowReason" -> PlayerQueueActions.noShowReason(machine, registrations, extras)
            "noShowChoices" -> choicesJson(
                PlayerQueueActions.noShowChoices(machine, registrations, isPlaying, extras, args.getBoolean("allowDefer"))
            )
            "noShowConfirmation" -> PlayerQueueActions.noShowConfirmation(machine, registrations, isPlaying, args.getString("resolution")).let {
                JSONObject().put("title", it.title).put("confirm", it.confirm).put("text", it.text).put("remove", it.remove)
            }
            "withdrawPairedNotice" -> PlayerQueueActions.withdrawPairedNotice(registrations, args.getString("paired"))
            "requestBody" -> {
                val action = args.getString("action")
                PlayerQueueActions.requestBody(
                    action = action,
                    machine = machine,
                    queueId = "44444444-5555-4666-8777-888888888888",
                    queueRevision = 41,
                    machineConfigurationRevision = 3,
                    registrationIds = registrations.mapNotNull { it.registrationId },
                    noShowResolution = when {
                        action != PlayerQueueActions.MARK_NO_SHOW -> null
                        single != null -> PlayerQueueActions.NO_SHOW_REMOVE
                        else -> PlayerQueueActions.NO_SHOW_MOVE_TO_TAIL
                    },
                    requestId = "request"
                )
            }
            else -> error("unknown function $fn")
        }
    }

    private fun accessJson(access: PlayerQueueAccess) = JSONObject()
        .put("allowed", access.allowed)
        .put("reason", access.reason ?: JSONObject.NULL)
        .put("reasonText", access.reasonText)
        .put("operatorName", access.operatorName)
        .put("registrationId", access.registrationId ?: JSONObject.NULL)
        .put("operations", JSONArray(access.operations))

    /** What the website's onSiteConfirmationResult makes of [key]'s answer, read as the app reads it. */
    private fun onSiteResult(key: String): OnSiteConfirmationResult {
        val answer = OnSiteAnswer.fromJson(onSiteAnswers.getJSONObject(key)) as OnSiteAnswer.OnSiteConfirmed
        return PlayerQueueActions.onSiteConfirmationResult(answer.allowed, answer.reasonText)
    }

    private fun resultJson(result: OnSiteConfirmationResult) = JSONObject().put("ok", result.ok).put("title", result.title).put("text", result.text)

    private fun correctionJson(part: CorrectionPart?): Any = part?.let {
        JSONObject().put("action", it.action).put("title", it.title).put("description", it.description).put("enabled", it.enabled)
            .put("onlyOnTerminal", it.onlyOnTerminal).put("secondaryDescription", it.secondaryDescription ?: JSONObject.NULL)
    } ?: JSONObject.NULL

    private fun endRoundJson(part: EndRoundPart?): Any = part?.let {
        JSONObject().put("enabled", it.enabled).put("reason", it.reason).put("removeCurrent", it.removeCurrent).put("description", it.description)
    } ?: JSONObject.NULL

    private fun noShowJson(part: NoShowPart?): Any = part?.let {
        JSONObject().put("title", it.title).put("description", it.description).put("enabled", it.enabled)
    } ?: JSONObject.NULL

    private fun registrationActionsJson(actions: RegistrationActions) = JSONObject()
        .put("gate", gateJson(actions.gate))
        .put("remove", JSONObject().put("title", actions.remove.title).put("enabled", actions.remove.enabled).put("reason", actions.remove.reason))
        .put("correction", correctionJson(actions.correction))
        .put("noShow", noShowJson(actions.noShow))

    private fun gateJson(gate: PlayerQueueGate?): Any = gate?.let {
        JSONObject().put("scan", it.scan).put("title", it.title ?: JSONObject.NULL).put("text", it.text)
    } ?: JSONObject.NULL

    private fun actionsJson(actions: PositionActions) = JSONObject()
        .put("gate", gateJson(actions.gate))
        .put("group", actions.group)
        .put("own", actions.own)
        .put("endRound", endRoundJson(actions.endRound))
        .put("remove", JSONObject().put("title", actions.remove.title).put("enabled", actions.remove.enabled).put("reason", actions.remove.reason))
        .put("correction", correctionJson(actions.correction))
        .put(
            "noShow",
            actions.noShow?.let { JSONObject().put("title", it.title).put("description", it.description).put("enabled", it.enabled) } ?: JSONObject.NULL
        )

    private fun choicesJson(choices: NoShowChoices) = JSONObject()
        .put("group", choices.group)
        .put("title", choices.title)
        .put("playingNotice", choices.playingNotice)
        .put("intro", choices.intro)
        .put("pairedNotice", choices.pairedNotice)
        .put("cards", JSONArray(choices.cards.map { card ->
            JSONObject()
                .put("resolution", card.resolution)
                .put("title", card.title)
                .put("summary", card.summary)
                .put("facts", JSONArray(card.facts.map { (label, text) -> JSONArray(listOf(label, text)) }))
                .put("reason", card.reason)
                .put("destructive", card.destructive)
        }))

    /** Deep equality where a missing field equals null, and numbers compare by value. */
    private fun same(expected: Any?, actual: Any?): Boolean {
        val left = if (expected == JSONObject.NULL) null else expected
        val right = if (actual == JSONObject.NULL) null else actual
        return when {
            left == null || right == null -> left == null && right == null
            left is JSONObject && right is JSONObject ->
                (left.keySet() + right.keySet()).all { key -> same(left.opt(key), right.opt(key)) }
            left is JSONArray && right is JSONArray ->
                left.length() == right.length() && (0 until left.length()).all { same(left.opt(it), right.opt(it)) }
            left is Number && right is Number -> BigDecimal(left.toString()).compareTo(BigDecimal(right.toString())) == 0
            else -> left == right
        }
    }
}
