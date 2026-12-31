// 在手机上使用 (phone/): for players, how to put the website on an iPhone's home screen and how to
// install the player app on an Android phone, each step with its picture. One of the two parts shows
// at a time, chosen by the phone and by the switch at the top; without scripts both show, one after
// the other. The parts' ids are not the switch's #iphone and #android, so that the page opens at its
// top whichever the link asks for. Words of the product go in 「」, words of iOS and the browsers in “”, as the website's
// own 添加到主屏幕 page writes them (QueueInstallPage.vue). Pictures: drawings-phone.mjs and the
// drawings of earlier versions.
const svgIcon = (body) => `<svg class="inl" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${body}</svg>`
const SHARE = svgIcon('<path d="M12 3v11M8 7l4-4 4 4M7.5 10H5.5v10h13V10h-2"/>')
const INFO = svgIcon('<circle cx="12" cy="12" r="9"/><path d="M12 11v5.5"/><circle cx="12" cy="7.8" r=".6" fill="currentColor"/>')

// [title, sentences, ...figures]: a figure is a list of pictures side by side, a picture
// [drawing, caption, width, ring as left,top,width,height in percent].
const IPHONE = [
  ['在 Safari 中打开网页端', [
    '用 Safari 打开机厅的网页端，网页端地址见机厅的群公告。',
    '在 QQ 或微信中打开的网页不能添加到主屏幕。请先点按右上角的“…”，选择在浏览器中打开；也可以复制网页端地址，粘贴到 Safari 的地址栏中。'
  ]],
  ['点按分享按钮', [
    `点按 Safari 的分享按钮 ${SHARE}。页面下方没有这个按钮时，先点按地址栏旁的“···”，菜单中带有这个图标的一项就是分享。`
  ]],
  ['选择“添加到主屏幕”', [
    '在弹出的列表中向上滑动，找到并点按“添加到主屏幕”。列表中的其他项目因 iOS 版本和已安装的应用而不同。'
  ], [['ph-share', '在列表中找到“添加到主屏幕”', 340, '3.08,66.3,93.85,14.7']]],
  ['点按“添加”', [
    '名称会自动填写为“maimai Q”，点按“添加”即可。这一页上还有开关时，保持默认的开启状态。'
  ], [['ph-add', '点按“添加”', 340, '84.6,8.4,12.3,18.9']]],
  ['从主屏幕打开', [
    '之后从主屏幕上的“maimai Q”打开网页端，页面全屏显示；没有网络时也能打开，恢复连接后自动刷新。',
    '第一次从主屏幕打开时，需要点按右上方的「登录」，重新登录玩家账户；还没有玩家账户时，输入 QQ 号以后可以选择「在此设备上记住这份资料」。在 Safari 中标记为自己的登记不会带过去。'
  ], [['ph-home', '主屏幕上的 maimai Q', 0, '27.7,36.4,21.5,29.1'], ['w14-keep', '没有玩家账户时，记住这份资料', 0, '3.08,75,93.85,10.71']]],
  ['开启排队通知', [
    '登录或记住玩家资料以后，点按右上方的头像，再点按「排队通知」，打开最下方的「在这台设备上推送」，并在系统询问时选择允许。',
    '开启以后，网页没有打开时也能收到通知，例如轮到你进入游玩位置、登记被移除或者所在机台停止使用。推送需要 iOS 16.4 及以上版本，并且要从主屏幕打开网页端。'
  ], [['w12-push', '打开「在这台设备上推送」', 320, '3.08,72.3,93.85,12.47']]]
]

const ANDROID = [
  ['在浏览器中打开网页端', [
    '用手机的浏览器打开机厅的网页端，网页端地址见机厅的群公告。',
    '在 QQ 或微信中打开的网页可能无法下载安装包。请先点按右上角的“…”，选择在浏览器中打开。'
  ]],
  ['下载移动端', [
    `点按网页端首页右上方的 ${INFO} 打开「机厅与系统」，在「版本信息」中点按「移动端」一行，再点按「下载安卓移动端」。`
  ], [['w14-home', '点按右上方的信息按钮', 0, '71.28,1.51,12.31,6.04'], ['ph-venue', '点按「下载安卓移动端」', 0, '3.08,70.2,93.85,8.55']]],
  ['安装移动端', [
    '下载完成后，打开安装包，按照手机的提示安装。手机提示需要允许安装未知应用时，请允许这个浏览器安装应用。',
    '不能安装安卓应用的手机，可以按照本页最后的说明，把网页端添加到主屏幕。'
  ]],
  ['连接机厅', [
    '第一次打开移动端时，在现场点按「扫描现场终端上的二维码」，扫描现场终端上的任意一张二维码；不在现场时，点按「输入机厅地址」，填写机厅的网页端地址。'
  ], [['ph-welcome', '第一次打开移动端', 260, '3.08,80,93.85,7.89']]],
  ['登录并开启提醒', [
    '在「玩家资料」中点按「登录玩家账户」；还没有玩家账户时，输入 QQ 号以后可以选择「在此设备上记住这份资料」。',
    '然后打开「排队期间在这台手机上提醒」，并在系统询问时允许通知。排队期间，通知栏会显示你的位置和预计游玩时间；移动端也会在即将轮到和签到时限将到时提醒你。'
  ], [['app-profile', '打开「排队期间在这台手机上提醒」', 260, '3.08,62.25,93.85,11.25']], [['app-notice', '通知栏中的排队状态', 440]]],
  ['更新移动端', [
    '机厅更新以后，打开移动端会显示「发现新版本」，点按「下载更新」即可。登记不受影响。'
  ]]
]

const WEB_ON_ANDROID = [
  '也可以把网页端添加到主屏幕：用 Chrome 等浏览器打开网页端，在浏览器的菜单中选择“添加到主屏幕”或“安装应用”。浏览器支持时，网页端「机厅与系统」的「这台设备」中也会显示「添加到主屏幕」。',
  '登录或记住玩家资料以后，点按右上方的头像，在「排队通知」中打开「在这台设备上推送」，网页没有打开时也能收到通知。部分浏览器不支持添加到主屏幕或推送，请换用 Chrome 等浏览器。'
]

const SWITCH = `(function () {
  var parts = ['iphone', 'android'], links = [].slice.call(document.querySelectorAll('.pick a'))
  function show(id) {
    parts.forEach(function (p) { document.getElementById(p + '-part').hidden = p !== id })
    links.forEach(function (a) { var on = a.hash === '#' + id; a.classList.toggle('on', on); if (on) a.setAttribute('aria-current', 'true'); else a.removeAttribute('aria-current') })
  }
  var asked = location.hash.slice(1)
  show(parts.indexOf(asked) >= 0 ? asked : /Android/i.test(navigator.userAgent) ? 'android' : 'iphone')
  links.forEach(function (a) { a.addEventListener('click', function (e) { e.preventDefault(); show(a.hash.slice(1)); history.replaceState(null, '', a.hash) }) })
})()`

export function phoneGuide({ figure, esc }) {
  const pictures = (list, up) => figure({
    cls: list.length > 1 ? 'phone two' : list[0][0] === 'app-notice' ? 'card' : 'phone one',
    lines: list.map(([name, caption, w, ring]) => { const o = [w && `w=${w}`, ring && `ring=${ring}`].filter(Boolean).join(' '); return `![${caption}](${name})${o ? `{${o}}` : ''}` })
  }, up)
  const steps = (list, up) => list.map(([title, text, ...groups], i) => `<section class="pstep"><h2><i class="num">${i + 1}</i>${esc(title)}</h2>${
    text.map((t) => `<p>${t}</p>`).join('')}${groups.map((g) => pictures(g, up)).join('')}</section>`).join('')
  return (up) => `<article class="article phone"><p class="kind">使用指南</p><h1>在手机上使用 maimai Q</h1><p class="when">把网页端添加到主屏幕，或者安装安卓移动端。</p>
<div class="body"><p>在手机上可以随时查看机厅的队列和预计等待时间，管理本人的登记，并在排队期间接收通知。iPhone 可以把机厅的网页端添加到主屏幕，像应用一样打开；安卓手机推荐安装移动端。</p>
<nav class="seg pick" aria-label="手机的系统"><a href="#iphone" class="on">iPhone</a><a href="#android">安卓手机</a></nav>
<div id="iphone-part" class="ppart"><h2 class="ptitle">iPhone：把网页端添加到主屏幕</h2>${steps(IPHONE, up)}</div>
<div id="android-part" class="ppart"><h2 class="ptitle">安卓手机：安装移动端</h2><p>移动端是给玩家用的安卓应用。它会在通知栏常驻显示你的位置和预计游玩时间，也会在即将轮到和签到时限将到时提醒你。网页端开启推送后也能收到这些提醒。</p>${steps(ANDROID, up)}
<section class="pstep"><h2>不安装移动端时</h2>${WEB_ON_ANDROID.map((t) => `<p>${t}</p>`).join('')}</section></div>
</div><p class="note">图中的画面为绘制的示意图，机厅、玩家和 QQ 号均为示例。iPhone 的画面因 iOS 版本而略有不同。</p></article>
<script>${SWITCH}</script>`
}
