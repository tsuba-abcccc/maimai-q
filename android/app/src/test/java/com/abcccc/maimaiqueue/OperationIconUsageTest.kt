package com.abcccc.maimaiqueue

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An operation that has an icon shows it on every button and title for it, on the terminal, in the
 * management app and in the player app (maintainer 2026-11-28, and 2026-12-22 of 加入排队:
 * “该有的地方就应该都有”). The website has the same check: operation-icon-usage.test.mjs.
 *
 * The player app goes by the rule of 2026-12-27, which the other clients follow later: under a
 * title that has the icon its buttons do not repeat it (“如果大标题已经有icon，子操作不再用icon”), and the
 * branches of 加入排队 (线上加入排队, 为他人线上加入排队) carry none anywhere.
 */
class OperationIconUsageTest {
    private val names = Regex(
        "(完成并|为他人线上|为朋友|使用这份玩家资料)?加入排队|更改游玩偏好|转至.*|延后游玩|退出排队|操作日志|查看日志|玩家资料库|" +
            "(确认)?组成固定组合|解除固定组合|与朋友共同游玩|结束本轮|进入游玩位置|移除(登记|这组登记)|推进至此位置|" +
            "撤回至等待顺序|补入至游玩位置|这[名组]玩家未到场|(扫码|立即|现场)签到|(重新)?扫码|扫描.*二维码"
    )

    /** The shared parts that draw a title or a button. The rows of a list are left out on purpose. */
    private val parts = Regex(
        "\\b(FullPage|TabPageHeader|PlayerLibraryScreen|TerminalPageHeader|StepFlowPage|SheetTitle|DialogTitle|BarButton|SheetPrimary|" +
            "SheetTextButton|TextLink|HeaderButton|PrimaryButton|SecondaryButton|DestructiveButton|DangerSecondaryButton|" +
            "FlowPrimaryButton|FlowSecondaryButton|SheetActions|DialogActions|DialogSingleAction|SmallActionButton|" +
            "QueuePanelButton|ManagementQueuePanelButton|BandButton|MenuAction)\\("
    )
    private val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")

    private fun arguments(source: String, open: Int): String {
        var depth = 0
        for (index in open until source.length) {
            if (source[index] == '(') depth++
            if (source[index] == ')' && --depth == 0) return source.substring(open, index + 1)
        }
        return source.substring(open)
    }

    /** The operations named in the source, each with whether its icon is passed or, on [mobile], its page's title has it. */
    private fun namedOperations(source: String, mobile: Boolean = false): List<Pair<String, Boolean>> = parts.findAll(source).flatMap { part ->
        val arguments = arguments(source, part.range.last)
        val hasIcon = arguments.contains("icon", ignoreCase = true) || mobile && underPageTitleWithIcon(source, part.range.first)
        literal.findAll(arguments).map { it.groupValues[1].removeSuffix("？") }
            .filter { names.matches(it) && !(mobile && "线上加入排队" in it) }.map { it to hasIcon }
    }.toList()

    /** Whether the call at [position] stands in a FullPage whose title, before its content, has an icon. */
    private fun underPageTitleWithIcon(source: String, position: Int): Boolean =
        Regex("\\bFullPage\\(").findAll(source).any { page ->
            val arguments = arguments(source, page.range.last)
            position > page.range.last && position < page.range.last + arguments.length &&
                "icon = OperationIcon." in arguments.substringBefore("bottom =")
        }

    private val titles = Regex("\\b(SheetTitle|DialogTitle|OperationDialogTitle)\\(")
    private val actions = Regex("\\b(SheetActions|DialogActions)\\(")

    /** The 确认 buttons without an icon under a title that has one: each with that title. */
    private fun confirmationsWithoutIcon(source: String): List<String> = actions.findAll(source).mapNotNull { action ->
        val button = arguments(source, action.range.last)
        val title = titles.findAll(source.substring(0, action.range.first)).lastOrNull()
            ?.let { arguments(source, it.range.last) }.orEmpty()
        title.takeIf { "\"确认\"" in button && "icon" !in button && "OperationIcon." in it }
    }.toList()

    private val sheetTitle = Regex("\\bSheetTitle\\(")
    private val sheetButton = Regex("\\b(SheetActions|SheetPrimary|SheetButton)\\(")
    /** The icon of the button itself: what its press hands on (the title of the waiting sheet) is not on it. */
    private val buttonIcon = Regex("\\bicon = (OperationIcon\\.[A-Z_]+)")

    /** The buttons of a sheet that carry the very icon its title has: each with that title. */
    private fun buttonsRepeatingTheirTitle(source: String): List<String> = sheetButton.findAll(source).mapNotNull { action ->
        val icon = buttonIcon.find(arguments(source, action.range.last))?.groupValues?.get(1)
        val title = sheetTitle.findAll(source.substring(0, action.range.first)).lastOrNull()
            ?.let { arguments(source, it.range.last) }.orEmpty()
        title.takeIf { icon != null && Regex(Regex.escape(icon) + "\\b") in it }
    }.toList()

    private val mobile = File("../player-app/src/main/kotlin")

    private fun sources(roots: List<File> = listOf(File("src/main/java"), File("../ui-common/src/main/java"))): List<File> {
        roots.forEach { assertTrue("missing source folder ${it.path}", it.isDirectory) }
        return roots.flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
    }

    @Test
    fun aConfirmButtonUnderATitleWithAnIconShowsItToo() {
        assertEquals(emptyList<String>(), sources().flatMap { confirmationsWithoutIcon(it.readText()) })
        assertEquals(
            1,
            confirmationsWithoutIcon("DialogTitle(\"延后游玩\", OperationIcon.POSTPONE)\nDialogActions(\"确认\", onConfirm)").size
        )
    }

    @Test
    fun aButtonOfThePlayerAppDoesNotRepeatTheIconOfItsTitle() {
        assertEquals(emptyList<String>(), sources(listOf(mobile)).flatMap { buttonsRepeatingTheirTitle(it.readText()) })
        val title = "SheetTitle(\"延后游玩\", OperationIcon.POSTPONE)\n"
        assertEquals(1, buttonsRepeatingTheirTitle(title + "SheetActions(\"确认\", icon = OperationIcon.POSTPONE)").size)
        assertEquals(0, buttonsRepeatingTheirTitle(title + "SheetActions(\"确认\", onConfirm = { submit(\"延后游玩\", OperationIcon.POSTPONE) })").size)
        // Another operation's icon says something the title does not.
        assertEquals(0, buttonsRepeatingTheirTitle(title + "SheetPrimary(\"重新扫码\", icon = OperationIcon.SCAN)").size)
    }

    @Test
    fun everyButtonAndTitleOfAnOperationWithAnIconShowsIt() {
        fun found(files: List<File>, mobile: Boolean) =
            files.flatMap { file -> namedOperations(file.readText(), mobile).map { (name, hasIcon) -> "${file.name}: $name" to hasIcon } }
        val found = found(sources(), mobile = false) + found(sources(listOf(mobile)), mobile = true)
        assertTrue("only ${found.size} places found: does the check still read the sources?", found.size >= 40)
        assertEquals(emptyList<String>(), found.filterNot { it.second }.map { it.first })
    }

    @Test
    fun noticesATitleAndAButtonWithoutTheIcon() {
        val source = "SheetTitle(\"加入排队\")\nBarButton(\"完成并加入排队\", onClick = join::submit)"
        assertEquals(listOf("加入排队" to false, "完成并加入排队" to false), namedOperations(source))
        // On the phone the title's icon is enough; the title itself still needs it.
        val page = "FullPage(title = \"加入排队\", %s bottom = { BarButton(\"完成并加入排队\", onClick = submit) })"
        assertTrue(namedOperations(page.format("icon = OperationIcon.JOIN_QUEUE,"), mobile = true).all { it.second })
        assertTrue(namedOperations(page.format(""), mobile = true).none { it.second })
    }
}
