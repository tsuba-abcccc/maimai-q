package com.abcccc.maimaiqueue

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/*
 * The icons of the key queue operations (maintainer, 2026-11-28; chosen one by one from
 * docs/mockups/operation-icons-mockup.html and operation-icons-final.html).
 *
 * Rules the maintainer set with them:
 * - every icon is designed and chosen, never picked at random;
 * - only key operations have one; 暂缓一次, 轮空一次, 暂时离开 and 移至队尾 stay text only;
 * - an operation that has an icon shows it on every button and dialog title for it, on the
 *   terminal, the management app and the website (public-site/src/queue/operationIcons.js holds
 *   the same path data).
 *
 * Every icon is drawn on a 24 grid with lines 2 wide and round ends and corners, as the return
 * arrow of 结束本轮 always was. The path data is the mockup's, so the two cannot differ.
 */

/**
 * Where the middle of a Chinese character sits, above its baseline, in parts of the font size:
 * CJK fonts draw ideographs in an em box from 0.88 above the baseline to 0.12 below it, so its
 * middle is 0.38 above. An icon centred there shares the characters' centre line whatever the
 * font's line height (dialog titles, maintainer 2026-11-28).
 */
const val CJK_CENTRE_ABOVE_BASELINE = 0.38f

/** One line of an icon: SVG path data, and how strongly it is drawn (the origin of 转至 is faint). */
class OperationIconPath(val pathData: String, val alpha: Float = 1f)

/** An icon of lines 2 wide on a 24 grid, as every operation icon (also for the player app's tab icons). */
fun strokeIcon(name: String, vararg paths: OperationIconPath, lineWidth: Float = 2f): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    paths.forEach { path ->
        builder.addPath(
            pathData = addPathNodes(path.pathData),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeAlpha = path.alpha,
            strokeLineWidth = lineWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return builder.build()
}

/** A circle as path data, as the mockup's `<circle>`. */
fun circlePath(cx: Float, cy: Float, r: Float): String =
    "M${cx - r} ${cy} a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0"

/** A rounded rectangle as path data, as the mockup's `<rect rx>`. */
fun roundedRectPath(x: Float, y: Float, width: Float, height: Float, radius: Float): String {
    val innerWidth = width - 2 * radius
    val innerHeight = height - 2 * radius
    return "M${x + radius} $y h$innerWidth a$radius $radius 0 0 1 $radius $radius v$innerHeight " +
        "a$radius $radius 0 0 1 ${-radius} $radius h${-innerWidth} " +
        "a$radius $radius 0 0 1 ${-radius} ${-radius} v${-innerHeight} " +
        "a$radius $radius 0 0 1 $radius ${-radius} z"
}

/**
 * [red]: the operation removes something or corrects the record, so its buttons are red and its
 * icon is drawn in red wherever it stands alone (a dialog title, the management app).
 */
enum class OperationIcon(val paths: List<OperationIconPath>, val red: Boolean = false) {
    /**
     * 加入排队 (every way of joining, also 线上加入排队 and 批量创建临时登记 in the log): a plus, the one
     * the management app drew for its create button (maintainer 2026-12-16, “按建议改”).
     */
    JOIN_QUEUE(listOf(OperationIconPath("M12 5 v14 M5 12 h14"))),

    /** 更改游玩偏好: three sliders, each with its knob. */
    CHANGE_PREFERENCE(
        listOf(
            OperationIconPath("M3.5 6 h9.5 M17 6 h3.5 M3.5 12 h2.5 M10 12 h10.5 M3.5 18 h11.5 M19 18 h1.5"),
            OperationIconPath(circlePath(15f, 6f, 2f)),
            OperationIconPath(circlePath(8f, 12f, 2f)),
            OperationIconPath(circlePath(17f, 18f, 2f))
        )
    ),

    /** 转至: an arc from this machine (faint) over to the other one. */
    TRANSFER(
        listOf(
            OperationIconPath(roundedRectPath(1.5f, 11f, 6f, 10f, 1.6f), alpha = .45f),
            OperationIconPath(roundedRectPath(16.5f, 11f, 6f, 10f, 1.6f)),
            OperationIconPath("M4.5 8.2 C6.2 4.8 8.8 3.2 12 3.2 s5.6 1.4 7 4.4 M16.4 6.6 l2.8 1.6 l1 -3")
        )
    ),

    /** 延后游玩 (and its 取消……): a clock with a clockwise arrow. */
    POSTPONE(
        listOf(
            OperationIconPath("M20.5 12 a8.5 8.5 0 1 1 -2.5 -6 M20.5 3.5 v4.4 h-4.4 M12 8 v4.2 l2.8 1.7")
        )
    ),

    /** 退出排队: walking out of a door. */
    LEAVE_QUEUE(
        listOf(
            OperationIconPath(
                "M10 4 H6 a2 2 0 0 0 -2 2 v12 a2 2 0 0 0 2 2 h4 M15 8 l4 4 l-4 4 M19 12 H9"
            )
        ),
        red = true
    ),

    /** 查看日志 and 操作日志: a page of records. */
    LOG(
        listOf(
            OperationIconPath(
                "M7 3 h8 l4 4 v12 a2 2 0 0 1 -2 2 H7 a2 2 0 0 1 -2 -2 V5 a2 2 0 0 1 2 -2 z"
            ),
            OperationIconPath("M15 3 v4 h4 M9 12 h6 M9 16 h4")
        )
    ),

    /**
     * 玩家资料库: two people, everybody's profiles, where the player app's own 玩家资料 is one person
     * (maintainer, 2026-12-22: “玩家资料库改用两个人头的图标”). The front one is 签到's person.
     */
    PROFILE_LIBRARY(
        listOf(
            OperationIconPath(circlePath(9f, 8f, 3.4f)),
            OperationIconPath("M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2 a5.2 5.2 0 0 1 5.2 5.2 v0.8"),
            OperationIconPath("M15.6 4.75 a3.4 3.4 0 0 1 0 6.5 M18.2 14.5 a5.2 5.2 0 0 1 3.4 4.7 v0.8")
        )
    ),

    /** 排队状态: the playing position over two waiting rows, shared by the title and both phone apps. */
    QUEUE_STATUS(
        listOf(
            OperationIconPath(roundedRectPath(3f, 3.5f, 18f, 7f, 2f)),
            OperationIconPath("M3.5 15h17M3.5 20h11")
        )
    ),

    /**
     * 玩家资料, one's own: one person (the player app's chosen tab icon, 2026-11-28). Everybody's
     * profiles are [PROFILE_LIBRARY] (maintainer 2026-12-27: “玩家资料是单人，玩家资料库是双人”).
     */
    PLAYER_PROFILE(
        listOf(
            OperationIconPath(circlePath(12f, 8f, 3.8f)),
            OperationIconPath("M4.5 20.5v-.8a5.2 5.2 0 0 1 5.2-5.2h4.6a5.2 5.2 0 0 1 5.2 5.2v.8")
        )
    ),

    /** 组成固定组合: two links of a chain. */
    FORM_PAIR(
        listOf(
            OperationIconPath(
                "M10 14 a4 4 0 0 0 5.66 0 l3 -3 a4 4 0 0 0 -5.66 -5.66 l-1 1 " +
                    "M14 10 a4 4 0 0 0 -5.66 0 l-3 3 a4 4 0 0 0 5.66 5.66 l1 -1"
            )
        )
    ),

    /** 解除固定组合: the chain broken. */
    DISSOLVE_PAIR(
        listOf(
            OperationIconPath(
                "M14.6 9.4 l1.4 -1.4 a3.3 3.3 0 0 1 4.7 4.7 l-1.4 1.4 " +
                    "M9.4 14.6 L8 16 a3.3 3.3 0 0 1 -4.7 -4.7 l1.4 -1.4 M4 4 l16 16"
            )
        )
    ),

    /**
     * 结束本轮: the return arrow (↵) the maintainer chose for it. Drawn 1 lower than the mockup's
     * (M20.2 3.4 …): its weight is in the long line at the top right, so centred by its outline it
     * looked high; the maintainer, 2026-11-28: “结束本轮logo比较特别，在任何地方出现这个logo都微微下移
     * 一点点，这样在视觉上比较平衡。”
     */
    END_ROUND(listOf(OperationIconPath("M20.2 4.4 v12 H3.4 M8.7 11.1 l-5.3 5.3 l5.3 5.3"))),

    /** 进入游玩位置: start. */
    ENTER_PLAYING(
        listOf(
            OperationIconPath(
                "M7.5 4.8 v14.4 a1 1 0 0 0 1.5 0.86 l11.2 -7.2 a1 1 0 0 0 0 -1.72 L9 3.94 a1 1 0 0 0 -1.5 0.86 z"
            )
        )
    ),

    /** 移除登记: a person and a minus. */
    REMOVE_REGISTRATION(
        listOf(
            OperationIconPath(circlePath(9f, 8f, 3.4f)),
            OperationIconPath("M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2 a5.2 5.2 0 0 1 5.2 5.2 v0.8 M17 11 h5")
        ),
        red = true
    ),

    /**
     * 签到 (扫码签到, 已到场, 立即为线上登记签到): a person and a check, the opposite of 未到场. Chosen
     * from docs/mockups/check-in-icon-mockup.html (maintainer, 2026-11-30: 甲).
     */
    CHECK_IN(
        listOf(
            OperationIconPath(circlePath(9f, 8f, 3.4f)),
            OperationIconPath("M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2 a5.2 5.2 0 0 1 5.2 5.2 v0.8 M15.8 10.8 l2.3 2.3 l4.1 -4.6")
        )
    ),

    /** 推进至此位置: skip to the next. */
    ADVANCE_TO_POSITION(
        listOf(
            OperationIconPath(
                "M5.5 5.8 v12.4 a0.8 0.8 0 0 0 1.25 0.66 l8.6 -6.2 a0.8 0.8 0 0 0 0 -1.32 " +
                    "L6.75 5.14 A0.8 0.8 0 0 0 5.5 5.8 z M18.5 5 v14"
            )
        ),
        red = true
    ),

    /** 撤回至等待顺序: an arrow put back into the middle of the waiting order. */
    RETURN_TO_WAITING(
        listOf(OperationIconPath("M11 6 h10 M11 12 h10 M11 18 h10 M2.5 12 h5.5 M6 9.5 L8.5 12 L6 14.5")),
        red = true
    ),

    /** 补入至游玩位置: the same, put in at the top. */
    MOVE_INTO_PLAYING(
        listOf(OperationIconPath("M11 6 h10 M11 12 h10 M11 18 h10 M2.5 6 h5.5 M6 3.5 L8.5 6 L6 8.5")),
        red = true
    ),

    /**
     * 扫码, 重新扫码 and 扫描现场终端上的二维码: the four corners of a viewfinder and a line across
     * (candidate 甲 of the player app's 扫码, chosen 2026-11-30). An operation as the others, so its
     * buttons, rows and titles carry it through the same parameters.
     */
    SCAN(
        listOf(
            OperationIconPath(
                "M3 8V5.5A2.5 2.5 0 0 1 5.5 3H8M16 3h2.5A2.5 2.5 0 0 1 21 5.5V8M21 16v2.5a2.5 2.5 0 0 1-2.5 2.5H16M8 21H5.5A2.5 2.5 0 0 1 3 18.5V16M7 12h10"
            )
        )
    ),

    /** 未到场: a person and a question mark. */
    NO_SHOW(
        listOf(
            OperationIconPath(circlePath(9f, 8f, 3.4f)),
            OperationIconPath(
                "M2.8 20 v-0.8 a5.2 5.2 0 0 1 5.2 -5.2 h2.4 " +
                    "M17.2 10.2 a2.4 2.4 0 1 1 3.3 2.2 c-0.7 0.3 -1.1 0.9 -1.1 1.6 v0.5 M19.4 18.3 v0.1"
            )
        ),
        red = true
    );

    val imageVector: ImageVector by lazy { strokeIcon(name, *paths.toTypedArray()) }

    /**
     * The empty room left of the drawing on the 24 grid. A title takes it off and the room on the
     * right ([inkEnd]), so that every title has its icon at the same place and at the same distance
     * (OperationDialogTitle). The website has the same numbers (operationIconInk.js).
     */
    val inkStart: Float
        get() = when (this) {
            JOIN_QUEUE, LOG -> 4f
            FORM_PAIR -> 3.2f
            PLAYER_PROFILE -> 3.5f
            LEAVE_QUEUE -> 3f
            CHANGE_PREFERENCE, POSTPONE -> 2.5f
            END_ROUND -> 2.4f
            QUEUE_STATUS, SCAN -> 2f
            CHECK_IN, REMOVE_REGISTRATION, NO_SHOW, PROFILE_LIBRARY -> 1.8f
            RETURN_TO_WAITING, MOVE_INTO_PLAYING -> 1.5f
            DISSOLVE_PAIR -> 1.3f
            TRANSFER -> .5f
            ENTER_PLAYING -> 6.5f
            ADVANCE_TO_POSITION -> 4.5f
        }

    /**
     * Where the eye puts the middle of the drawing on the 24 grid, top to bottom. Every icon is
     * drawn around the middle of its grid but 结束本轮: the head of its arrow reaches below its line,
     * and centred by that tip it looks too high. Its lower edge counts as half-way between the tip
     * (21.7) and the line (16.4), so its middle is (4.4 + 19.05) / 2 (maintainer 2026-12-27:
     * “把实际下边界和折线的下边界取中间值作为下边界”); the website has the same number.
     */
    val opticalCentreY: Float
        get() = if (this == END_ROUND) 11.725f else 12f

    /** The empty room right of the drawing on the 24 grid. */
    val inkEnd: Float
        get() = when (this) {
            JOIN_QUEUE, LOG, LEAVE_QUEUE -> 4f
            PLAYER_PROFILE -> 3.5f
            FORM_PAIR -> 3.2f
            END_ROUND -> 2.8f
            CHANGE_PREFERENCE, POSTPONE -> 2.5f
            ENTER_PLAYING -> 2.3f
            QUEUE_STATUS, SCAN -> 2f
            RETURN_TO_WAITING, MOVE_INTO_PLAYING -> 2.1f
            PROFILE_LIBRARY -> 1.4f
            DISSOLVE_PAIR -> 1.3f
            REMOVE_REGISTRATION, NO_SHOW -> 1f
            CHECK_IN -> .8f
            TRANSFER -> .5f
            ADVANCE_TO_POSITION -> 4.5f
        }
}
