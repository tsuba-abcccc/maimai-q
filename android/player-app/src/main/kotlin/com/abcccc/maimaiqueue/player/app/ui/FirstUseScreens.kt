package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.ActionColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 第一次使用 (design 2.1, mockup S1–S3-c), with the website's sentences for signing in
// (PlayerAccountDialog.vue) and the copy table's for what is new. The sign-in pages use the
// Miuix form controls of the profile pages: FormTitle, FormTextField, TextCard and the rows.

/** S1 欢迎. */
@Composable
fun WelcomeScreen(onScan: () -> Unit, onEnterAddress: () -> Unit) {
    FullPage(
        title = "",
        onBack = null,
        bottom = {
            BarButton("扫描现场终端上的二维码", onClick = onScan, icon = OperationIcon.SCAN)
            TextLink("输入机厅地址", onClick = onEnterAddress)
        }
    ) {
        val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        Box(
            Modifier.fillMaxWidth().padding(top = if (height < 700.dp) 72.dp else 124.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Logo, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(96.dp))
        }
        Text(
            "maimai Q",
            color = PrimaryText,
            fontSize = QueueTextSize.PageTitle,
            fontWeight = FontWeight.SemiBold,
            lineHeight = playerTextStyles.title3.lineHeight,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp)
        )
        Text(
            "查看机厅排队，在手机上管理你的登记，并在排队期间接收提醒。",
            color = SecondaryText,
            fontSize = QueueTextSize.Body,
            lineHeight = playerTextStyles.body1.lineHeight,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = ResultTextTop)
        )
    }
}

/** S2 输入机厅地址, and 添加机厅 from 当前机厅. */
@Composable
fun VenueAddressScreen(state: AppState, onBack: () -> Unit, title: String = "输入机厅地址") {
    val choices = state.addressChoices
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(choices) {
        if (choices.isNotEmpty()) keyboard?.hide()
    }
    FullPage(title = title, subtitle = "填写机厅排队网页端的地址。", onBack = onBack) {
        FormTitle("机厅地址")
        FormTextField(
            value = state.address,
            onValueChange = state::editAddress,
            label = "https://",
            error = state.addressError.isNotEmpty(),
            keyboardType = KeyboardType.Uri,
            autoFocus = true,
            onDone = state::checkAddress,
        )
        if (state.addressError.isNotEmpty()) FormHelp(state.addressError, error = true)
        if (choices.isEmpty()) {
            BarButton(
                if (state.addressChecking) "正在连接" else "继续",
                onClick = state::checkAddress,
                enabled = !state.addressChecking,
                modifier = Modifier.padding(top = 20.dp),
            )
        } else {
            FormTitle("请选择机厅")
            FormCard {
                choices.forEach { venue ->
                    VenueChoiceRow(venue, here = false, onSwitch = state::chooseAddressVenue)
                }
            }
        }
    }
}

/** S3 登录玩家账户, in the website's states; laid out anew with Miuix's form controls. */
@Composable
fun LoginScreen(state: AppState, onBack: () -> Unit, onScan: () -> Unit) {
    val login = state.login
    val venueLine = state.venue?.name.orEmpty().takeIf(String::isNotEmpty)?.let { "当前机厅：$it" }
    val keyboard = LocalSoftwareKeyboardController.current
    when (login.step) {
        LoginStep.QQ -> FullPage(
            title = "登录玩家账户",
            onBack = onBack,
        ) {
            venueLine?.let { PageNote(it) }
            FormTitle("QQ 号")
            FormTextField(
                value = login.qq,
                onValueChange = { value ->
                    login.qq = value.filter(Char::isDigit).take(12)
                    login.error = ""
                    login.fieldError = false
                },
                label = "输入 QQ 号",
                error = login.error.isNotEmpty() && login.fieldError,
                keyboardType = KeyboardType.Number,
                autoFocus = true,
                onDone = state::lookUpLogin,
            )
            if (login.error.isNotEmpty()) FormHelp(login.error, error = true)
            BarButton(
                if (login.submitting) "正在查询" else "继续",
                onClick = state::lookUpLogin,
                enabled = !login.submitting,
                modifier = Modifier.padding(top = 20.dp),
            )
        }

        LoginStep.PASSWORD -> {
            var passwordShown by remember { mutableStateOf(false) }
            FullPage(
                title = "登录玩家账户",
                onBack = { login.reset() },
            ) {
                venueLine?.let { PageNote(it) }
                LoginAccountRow(login.qq, onChange = { login.reset() })
                Box(Modifier.fillMaxWidth()) {
                    FormTitle("账户密码")
                    Text(
                        "忘记密码？",
                        style = playerTextStyles.body2,
                        color = ActionColor,
                        // On the heading's line and ending on the text line; what is pressed reaches further by itself.
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = TitleInset, bottom = 8.dp).clickable {
                            login.forgotPasswordVisible = !login.forgotPasswordVisible
                            // The answer stands under the field, where the keyboard and the button are.
                            if (login.forgotPasswordVisible) keyboard?.hide()
                        },
                    )
                }
                FormTextField(
                    value = login.password,
                    onValueChange = {
                        login.password = it.take(128)
                        login.error = ""
                        login.fieldError = false
                    },
                    label = "输入账户密码",
                    error = login.error.isNotEmpty() && login.fieldError,
                    password = !passwordShown,
                    autoFocus = true,
                    onDone = state::signIn,
                    trailingIcon = if (login.password.isNotEmpty()) {
                        {
                            Text(
                                if (passwordShown) "隐藏" else "显示",
                                color = MiuixTheme.colorScheme.primary,
                                fontSize = QueueTextSize.Body,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                    .clickable { passwordShown = !passwordShown }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
                if (login.error.isNotEmpty()) FormHelp(login.error, error = true)
                if (login.forgotPasswordVisible) FormHelp("忘记密码时，请联系管理员核验身份并重置密码。")
                BarButton(
                    if (login.submitting) "正在登录" else "登录",
                    onClick = state::signIn,
                    enabled = !login.submitting,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        }

        // A1 (1.4.0): a QQ with a profile and no account can be kept on this phone instead.
        LoginStep.UNBOUND -> if (login.canRemember) {
            KeepProfilePage(state, venueLine, onScan)
        } else {
            FullPage(
                title = "登录玩家账户",
                onBack = { login.reset() },
            ) {
                // The website's three cases (PlayerAccountDialog.vue, 2026-11-29), with 用移动端扫描 as on S3-c.
                val (title, text) = when (login.lookupState) {
                    "PROFILE" -> "这个 QQ 仅绑定了本地玩家资料" to
                        "请在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开这份资料后点按“绑定玩家账户”，再用移动端扫描显示的二维码设置密码。完成后，再使用 QQ 号和密码登录。"
                    "NONE" -> "这个 QQ 尚未绑定玩家资料" to
                        "请在现场终端创建玩家资料时，用移动端扫描二维码创建玩家账户。完成后，再使用 QQ 号和密码登录。"
                    else -> "这个 QQ 尚未绑定玩家账户" to
                        "请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开对应的玩家资料后点按“绑定玩家账户”，再用移动端扫描显示的二维码设置密码。完成绑定后，再使用 QQ 号和密码登录。"
                }
                venueLine?.let { PageNote(it) }
                // What was found and what to do about it: a statement, not a group's name, so it
                // is the first line of its own card and not a heading over bare text.
                TextCard(title) { CardText(text) }
                LoginAccountRow(login.qq, onChange = null)
                if (login.error.isNotEmpty()) FormHelp(login.error, error = true)
                BarButton(
                    "扫描现场终端上的二维码",
                    onClick = onScan,
                    modifier = Modifier.padding(top = 20.dp),
                    icon = OperationIcon.SCAN,
                )
                Spacer(Modifier.height(10.dp))
                BarButton("更换 QQ 号", onClick = { login.reset() }, secondary = true)
            }
        }
    }
}

/** A1's button and text (plan 第八章). */
const val KEEP_PROFILE = "在此设备上记住这份资料"
const val KEEP_PROFILE_TEXT = "可以先在此设备上记住这份资料，查看你的登记并接收排队通知。修改资料或更改登记前，需要在现场终端绑定玩家账户。"

/** A1 (plan 第七章 7.1, 第八章): 这个 QQ 仅绑定了本地玩家资料, with the profile's card and its two choices. */
@Composable
private fun KeepProfilePage(state: AppState, venueLine: String?, onScan: () -> Unit) {
    val login = state.login
    FullPage(
        title = "登录玩家账户",
        onBack = { login.reset() },
    ) {
        venueLine?.let { PageNote(it) }
        TextCard("这个 QQ 仅绑定了本地玩家资料") { CardText(KEEP_PROFILE_TEXT) }
        // 更换 QQ in the QQ's row, as on the step of the password.
        LoginAccountRow(login.qq, onChange = { login.reset() })
        // The card that lets the player see it is their own profile.
        login.lookupProfile?.let { card ->
            FormCard {
                ListRow(
                    title = card.nickname,
                    summary = card.publicPlayerId?.let { "玩家编号 $it" },
                    picture = {
                        val avatarUrl = card.avatarUrl
                        if (avatarUrl != null) PlayerAvatarPicture(avatarUrl, 48) else PlayerAvatarCircle(card.publicPlayerId ?: card.nickname, card.nickname, 48)
                    },
                )
            }
        }
        if (login.error.isNotEmpty()) FormHelp(login.error, error = true)
        BarButton(KEEP_PROFILE, onClick = state::rememberProfile, enabled = !login.submitting, modifier = Modifier.padding(top = 20.dp))
        Spacer(Modifier.height(10.dp))
        BarButton("扫描现场终端上的二维码", onClick = onScan, secondary = true, icon = OperationIcon.SCAN)
    }
}

/** The QQ one signs in with, and 更换 QQ 号 where the page has no button for it. */
@Composable
private fun LoginAccountRow(qq: String, onChange: (() -> Unit)?) {
    FormCard {
        ListRow(
            title = "QQ 号",
            value = qq,
            endActions = if (onChange == null) null else ({
                Text(
                    "更换 QQ 号",
                    style = playerTextStyles.body1,
                    color = ActionColor,
                    // The words end on the text line; the pressed area reaches further.
                    modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onChange).padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
                )
            }),
        )
    }
}
