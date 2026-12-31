import { version } from './versions.mjs'
// Current queue, registration and confirmation screens. Keep the original drawing primitives
// and the same example players across the terminal, website and phone.
import { C, T, R, L, I, qr, svg, width, round, AV } from './drawings.mjs'
import { homeTop, icon, wrap } from './drawings-1.4.mjs'

const title = (x,y,s,size=16,c=C.text) => T(x,y,s,size,{w:600,c})
const mid = (x,y,s,size=15,c=C.text,w=500) => T(x,y,s,size,{a:'middle',c,w})
const end = (x,y,s,size=13,c=C.sec) => T(x,y,s,size,{a:'end',c})
const note = (x,y,s,size=13,c=C.sec) => T(x,y,s,size,{c})
const paragraph = (x,y,s,max,size=14) => wrap(s,size,max).map((line,i)=>note(x,y+i*(size+7),line,size)).join('')
const frame = (w,h,body,bg=C.card,r=20) => svg(w,h,R(0,0,w,h,r,bg)+body)
const phone = (h,body,bg=C.page) => frame(390,h,body,bg,0)
const box = (x,y,w,h,fill=C.card,line=C.hair,r=14) => R(x+.5,y+.5,w-1,h-1,r,fill,line)
const circle = (x,y,r,c) => R(x-r,y-r,r*2,r*2,r,c)
const avatar = (x,y,r) => circle(x,y,r,AV[0])+mid(x,y,'M',r,C.card,600)
const chevron = (x,y) => I('chev',x,y,14,C.ter)
const arrow = (x,y) => `<path d="M${x-5} ${y-2}l5 5 5-5" stroke="${C.ter}" stroke-width="1.8" fill="none" stroke-linecap="round" stroke-linejoin="round"/>`
const label = (cx,y,s,ic,size=15,c=C.blue) => (ic?icon(ic,cx-width(s,size)/2-4,y,size+3,c):'') + mid(cx+(ic?(size+10)/2:0),y,s,size,c,600)
const button = (x,y,w,h,s,ic,fill=C.blue,c=C.card) => R(x,y,w,h,12,fill,fill===C.card?C.softline:undefined)+label(x+w/2,y+h/2,s,ic,15,c)
const back = I('back',25,26,18)+note(41,26,'返回',15,C.blue)
const open = '允许他人加入'
const ops = (x,y,w,r,labels=false,terminal=false) =>
  ['pref','transfer','postpone','leave'].map((ic,i)=>round(x+w*(i+.5)/4,y,r,ic,labels?['更改游玩偏好',terminal?'转至 左侧·机台 A':'转至其他机台','延后游玩','退出排队'][i]:'',{red:i===3,font:terminal?14:11.5,size:r*.8})).join('')
// The heading deliberately has no icon for the correction section. The operation itself keeps it.
function folded(x,y,w,rows,expanded=false) {
  return R(x,y,w,rows.length*51,14,C.page)+rows.map(([name,ic],i)=>{
    const top=y+i*51
    return (i?L(x,top,x+w,top):'')+(ic?icon(ic,x+26,top+26,18,C.text):'')+
      title(x+(ic?44:16),top+26,name,15)+(expanded && i===rows.length-1?
        `<g transform="translate(0 ${2*(top+26)}) scale(1 -1)">`+arrow(x+w-24,top+26)+'</g>':arrow(x+w-24,top+26))
  }).join('')
}
const correction = ['屏幕记录与现场不一致时']
const absent = ['玩家不在现场时','no-show']
const finished = ['游玩结束时','end']
function logs(x,y,w,rows,phoneApp=false) {
  return box(x,y,w,rows.length*49,C.card,phoneApp?'none':C.line)+rows.map(([ic,name,time],i)=>{
    const cy=y+24+i*49
    return (i?L(x+15,cy-24,x+w-15,cy-24):'')+I(ic,x+24,cy,17,C.text)+
      T(x+43,cy,name,14,{w:500})+end(x+w-36,cy,time,12)+chevron(x+w-18,cy)
  }).join('')
}
const events = [['transfer','转至 右侧·机台 B','21:23'],['end','结束本轮','21:20'],['plus','加入排队','20:57']]
const cancel = (cx,y)=>mid(cx,y,'取消',15,C.blue)
const registration = (expanded=false) => frame(558,expanded?711:607,
  avatar(50,49,26)+title(90,39,'Mika',22)+note(90,64,'QQ：10001000')+chevron(520,48)+
  title(24,104,'约 9 分钟后游玩',18,C.blue)+note(24,131,'将与“幸运的汽水”共同游玩',14)+
  logs(24,155,510,events)+ops(18,356,522,29,true,true)+mid(83,421,open,12,C.sec)+
  folded(24,448,510,[absent,correction],expanded)+
  (expanded?R(24,532,510,122,14,C.page)+note(40,563,'调整这份登记在等待顺序中的先后。',14)+
    button(40,589,478,48,'调整等待顺序',null,C.card,C.blue):'')+cancel(279,expanded?683:579))
function position(pair) {
  const players=pair?[['幸运的汽水',open],['Mika',open]]:[['幸运的橘子','单人游玩']]
  return frame(558,531,title(24,39,pair?'位置 B1':'位置 B3',22)+note(24,72,pair?'约 9 分钟后游玩':'约 44 分钟后游玩',15)+
    title(24,115,'此位置中的登记',13,C.sec)+players.map(([n,pref],i)=>{
      const w=pair?250:510,x=24+i*260
      return box(x,135,w,78,C.pos)+title(x+14,160,n)+note(x+14,187,pref)+chevron(x+w-19,174)
    }).join('')+
    (pair?round(186,274,28,'transfer','转至 左侧·机台 A')+round(372,274,28,'pair','组成固定组合'):
      box(24,235,510,99)+R(40,252,20,20,5,C.blue)+I('check',50,262,14,C.card)+
      title(75,262,'允许后方的登记越过',15)+paragraph(75,291,'允许后方的登记越过这份登记，与前方的玩家共同游玩。',425,13))+
    folded(24,361,510,[absent,correction])+cancel(279,499))
}
const choices = (x,y,w,items,selected=0) => {
  const h=items[0][1]?82:52
  return box(x,y,w,h*items.length,C.card,C.line)+items.map(([s,desc],i)=>{
    const top=y+i*h,cy=top+h/2
    return (i?L(x+1,top,x+w-1,top):'')+circle(x+26,cy,10,i===selected?C.blue:C.faint)+
      (i===selected?I('check',x+26,cy,14,C.card,2.5):circle(x+26,cy,8.5,C.card))+
      title(x+49,desc?top+23:cy,s,15)+(desc?paragraph(x+49,top+47,desc,w-64,13):'')
  }).join('')
}
const head=(ic,s,desc,w=558,tint=C.page) => R(0,0,w,99,20,tint)+R(0,60,w,39,0,tint)+
  I(ic,36,35,24,C.text)+title(58,35,s,22)+note(24,72,desc,14)
const confirmButtons=(x,y,w)=>button(x,y,w,50,'确认')+cancel(x+w/2,y+79)
function endRound(pending) {
  const y=332, extra=pending?60:0
  return frame(558,y+268+extra,head('end','结束本轮','游玩位置 A 本轮已游玩 14 分钟。请选择结束方式。')+
    choices(24,117,510,[['结束本轮并开始下一轮'],['移除本轮玩家的登记并开始下一轮'],['仅结束本轮']])+
    title(24,y-26,'确认后的变化',13,C.sec)+box(24,y,510,143+extra,C.card,C.line)+
    I('end',49,y+27,17,C.text)+title(70,y+27,'小雨',15)+note(275,y+27,'回到队尾',14)+L(25,y+53,533,y+53)+
    I('enter-playing',49,y+98,18,C.blue)+title(70,y+98,pending?'从位置 A2 进入游玩位置 A':'从位置 A1 进入游玩位置 A',14)+
    box(275,y+63,245,70,C.soft,C.play)+title(288,y+83,pending?'位置 A2':'位置 A1',12,C.blue)+
    ['Rin','Kai'].map((n,i)=>R(285+i*115,y+97,109,27,7,C.card)+mid(339+i*115,y+110,n,13)).join('')+
    (pending?L(25,y+143,533,y+143)+I('checkin',49,y+172,17,C.teal)+title(70,y+172,'Mika',15)+note(133,y+172,'尚未签到，本次轮空并移至队尾',13)+label(465,y+172,'扫码签到','checkin',14,C.teal):'')+
    confirmButtons(24,y+161+extra,510))
}
function delay(noShow) {
  const options=noShow?[
    ['暂缓一次','玩家暂时不在现场，预计很快回来。'],['移至队尾','玩家会稍晚回来，或无法确认是否回来。'],['移除登记','已确认玩家不会回来。']
  ]:[['暂缓一次','仍在现场，只是这一次轮到时还没有准备好。'],['轮空一次','需要延后游玩，预计能在再次轮到前返回。'],['暂时离开','需要离开现场一段时间。']]
  return frame(898,401,head(noShow?'noshow':'postpone',noShow?'记录这名玩家未到场':'延后游玩',noShow?'这是“Mika”第 1 次未到场。请选择处理方式。':'暂不能游玩时，请选择延后方式。',898,noShow?'#FFF3F2':C.page)+
    choices(24,124,404,options,noShow?1:0)+L(449,120,449,372)+title(473,136,'确认后的变化',13,C.sec)+
    box(473,157,401,95)+I(noShow?'noshow':'postpone',498,181,18,noShow?C.red:C.orange)+title(518,181,'Mika',15)+
    note(518,209,noShow?'记录未到场，移至队尾':'跳过这一次进入游玩位置的机会，等待顺序不变',14)+
    note(518,232,noShow?'未到场 1 次':'跳过一次后自动解除',13,noShow?C.red:C.orange)+confirmButtons(473,276,401))
}
function scanDialog(mode) {
  const create=mode==='create', check=mode==='check'
  const name=create?'创建玩家资料':check?'扫码签到':'使用移动设备扫码认证'
  const desc=create?'请使用手机扫描二维码，填写玩家资料并设置账户密码，创建玩家账户。':check?'请“Mika”本人使用手机扫描二维码，登录玩家账户后完成签到。':'“Mika”未允许现场终端直接操作这份登记。请本人使用手机扫描二维码，确认后继续“退出排队”。'
  return frame(690,create?512:393,(check?I('checkin',36,35,22,C.teal):'')+title(check?58:24,35,name,22)+
    paragraph(24,71,desc,639)+box(24,112,232,232)+qr(36,124,208,29)+
    paragraph(284,145,check?'二维码每分钟更换，请扫描终端上正在显示的二维码。':'二维码将在 21:51 过期。',367)+
    (create?paragraph(284,198,'创建玩家账户后，默认每次在现场终端编辑这份资料前，须由玩家本人扫码认证。',356):'')+
    (create?R(0,364,690,88,0,C.page)+title(24,392,'不创建玩家账户时',15)+note(24,421,'仅创建本地玩家资料，之后仍可以绑定玩家账户。')+button(419,382,247,52,'仅创建本地玩家资料',null,C.card,C.blue):'')+
    mid(345,create?482:366,create?'取消':'关闭',15,C.blue))
}
const log = () => frame(558,306,I('log',36,39,23,C.text)+title(59,39,'Mika',22)+note(24,76,'这份登记从创建到现在的日志，最新的在前。',14)+logs(24,104,510,events)+mid(279,278,'关闭',15,C.blue))

// The app and web share players, but not the toolbar, page background or navigation.
const nav = (active=0,pending=false,manage=false) => {
  const items=manage?['排队状态','玩家资料库','操作日志','设置']:['排队状态','操作日志','玩家资料']
  const keys=manage?['queue','library','log','settings']:['queue','log','profile']
  const w=manage?358:pending?230:252
  return R(0,724,390,76,0,C.page)+box(16,730,w,60,C.card,C.hair,20)+items.map((s,i)=>{
    const x=16+w*(i+.5)/items.length,c=i===active?C.blue:C.sec
    return I(keys[i],x,751,21,c)+mid(x,775,s,11,c)
  }).join('')+(manage?'':R(w+24,730,350-w,60,20,C.blue)+label((398+w)/2,760,pending?'扫码签到':'扫码','scan',15,C.card))
}
function positionRow(y,idx,tiles,app,letter='A') {
  const x=app?24:26,w=390-x*2,play=idx===0
  const tw=(w-96-6*(tiles.length-1))/tiles.length
  return box(x,y,w,64,play?C.soft:app?C.page:C.pos,play?C.softline:C.hair,12)+
    title(x+12,y+(play?22:32),play?'游玩位置 '+letter:'位置 '+letter+idx,12,play?C.blue:C.sec)+
    (play?note(x+12,y+42,app?'6 分钟':'已游玩 6 分钟',11):'')+
    tiles.map(([n,state,self],i)=>{
      const left=x+88+i*(tw+6),pending=state.includes('签到')
      return R(left,y+7,tw,50,9,pending?C.tealbg:C.card,self?C.blue:undefined,1.8)+
       title(left+8,y+23,n,14)+note(left+8,y+42,state,11.5,pending?C.teal:C.sec)
    }).join('')
}
function machine(y,app,pending=false,manage=false) {
  const rows=[[['小雨',open],['星野',open]],[['Rin','单人游玩']],[['Mika',pending?'线上登记·待签到':open,!manage],['幸运的汽水',open]],[['阿澈','固定组合'],['南枝','固定组合']]]
  return box(app?16:12,y,app?358:366,app&&!manage?332:354,C.card,app?'none':C.hair,16)+title(31,y+24,'左侧·机台 A',16)+chevron(132,y+24)+
    note(31,y+46,'3 个等待位置·7 份登记',12)+
    (app&&!manage?end(344,y+20,'新登记预计等待',11)+end(344,y+42,'约 52 分钟',15,C.text)+chevron(356,y+31):
     button(259,y+12,98,40,'结束本轮','end',manage?C.blue:C.soft,manage?C.card:C.blue))+
    rows.slice(0,pending?2:4).map((r,i)=>positionRow(y+(app&&!manage?58+i*68:65+i*71),i,r,app)).join('')
}
const venueBar = y=>R(16,y,358,67,16,C.card)+title(31,y+23,'示例机厅',16)+chevron(107,y+23)+
  note(31,y+46,'2 台机台·当前共 9 份登记',12)+button(259,y+13,103,41,'加入排队','plus',C.soft,C.blue)
const mine=(y,app)=>box(app?16:12,y,app?358:366,app?159:174,C.card,app?'none':C.hair,16)+
  (app?'':title(29,y+19,'我的排队',12,C.sec)+L(13,y+101,377,y+101))+
  title(30,y+(app?23:41),'Mika',16)+title(30,y+(app?48:64),'约 24 分钟后游玩',16,C.blue)+
  note(30,y+(app?70:85),app?'位置 A2·允许他人加入':'左侧·机台 A 的位置 A2',12)+chevron(352,y+(app?46:51))+
  ops(21,y+(app?119:137),348,24)
const webHome=()=>phone(795,homeTop(false)+mine(234,false)+machine(420,false),C.card)
const webMine=()=>phone(546,back+title(16,84,'Mika',23)+chevron(359,84)+
  title(16,135,'约 24 分钟后游玩',20)+note(16,164,open,15)+note(16,190,'左侧·机台 A 的位置 A2',15)+
  logs(16,218,358,[['transfer','转至 左侧·机台 A','21:23'],...events.slice(1)])+L(16,387,374,387)+ops(6,434,378,27,true)+cancel(195,517),C.card)
const webPosition=()=>frame(366,384,title(20,36,'游玩位置 A',22)+note(20,70,'已游玩 14 分钟',15)+
  box(20,97,326,61,C.pos)+title(34,127,'小雨')+end(302,127,'单人游玩')+chevron(324,127)+
  folded(20,180,326,[finished,absent,correction])+cancel(183,359))
const pendingCard=R(16,184,358,257,16,C.card)+title(30,209,'Mika')+title(30,234,'22:11 前签到',17,C.teal)+
  note(30,258,'位置 A2')+chevron(352,232)+paragraph(30,292,'请在 45 分钟内、轮到游玩之前完成签到。首次轮到时未签到，登记会轮空一次并移至队尾；再次轮到时仍未签到，登记会自动移除。',327,13)+
  note(30,365,'签到规则',14,C.blue)+button(28,385,334,42,'退出排队','leave','#FFEFEE',C.red)
const queue = (pending=false) => R(0,0,390,800,0,C.page)+I('queue',32,38,25,C.text)+title(55,38,'排队状态',26)+
  venueBar(72)+title(30,164,'我的排队',13,C.sec)+(pending?pendingCard:mine(184,true))+
  title(30,pending?468:371,'机台排队',13,C.sec)+machine(pending?488:390,true,pending)+nav(0,pending)
const sheet = (top,body)=>phone(800,'<g class="background">'+queue()+'</g>'+R(0,0,390,800,0,'rgba(0,0,0,.30)')+
  R(0,top,390,834-top,26,C.page)+R(177,top+10,36,4,2,C.faint)+body)
const appMenu=()=>sheet(270,title(21,319,'Mika',22)+title(21,360,'约 24 分钟后游玩',18,C.blue)+note(21,385,'将与“幸运的汽水”共同游玩',14)+
  ops(13,438,364,25,true)+R(16,506,358,54,14,C.card)+title(31,533,'玩家资料',15)+chevron(350,533)+
  logs(16,574,358,[['transfer','转至 左侧·机台 A','21:23'],...events.slice(1)],true)+
  R(16,733,358,52,14,C.card)+I('log',42,759,18,C.text)+title(62,759,'查看日志',15)+chevron(350,759))
const update=()=>sheet(500,title(20,554,'发现新版本 '+version,22)+
  paragraph(20,598,'确认安装后，应用将关闭。登记不受影响。安装完成后，打开移动端即可恢复提醒。',346)+
  button(16,676,358,52,'下载更新')+mid(195,763,'暂不更新',15,C.blue))
const toggle=(x,y)=>R(x,y-13,46,26,13,C.blue)+circle(x+33,y,10,C.card)
function profile(){
  const settings=[['昵称和性别','Mika·不愿透露'],['QQ 号','10001000·仅现场终端显示'],['默认游玩偏好',open]]
  return phone(800,I('profile',32,41,25,C.text)+title(55,41,'玩家资料',26)+R(16,86,358,104,17,C.card)+avatar(65,138,34)+
    circle(90,161,14,C.blue)+I('pencil',90,161,14,C.card)+title(119,126,'Mika',19)+note(173,126,'#911123',14)+note(119,151,'QQ 号 10001000')+
    title(30,217,'资料与偏好',13,C.sec)+R(16,236,358,162,16,C.card)+settings.map(([name,value],i)=>{
      const y=263+i*54
      return (i?L(31,y-27,359,y-27):'')+title(31,y,name,15)+end(334,y,value,12)+chevron(350,y)
    }).join('')+
    title(30,429,'通知与提醒',13,C.sec)+R(16,448,358,136,16,C.card)+
    title(31,475,'排队通知',15)+end(334,475,'已开启：全部 4 项',12)+chevron(350,475)+L(31,502,359,502)+
    title(31,529,'排队期间在这台手机上提醒',15)+toggle(312,529)+
    note(31,557,'在现场终端创建的登记，打开一次移动端后开始提醒。',12)+
    title(30,614,'隐私与权限',13,C.sec)+R(16,633,358,58,16,C.card)+title(31,662,'公开机厅到访情况',15)+
    end(334,662,'完整机厅使用情况',12)+chevron(350,662)+nav(2))
}
const management=()=>phone(800,title(18,42,'排队状态',26)+title(18,85,'示例机厅',16)+chevron(97,85)+
  note(18,110,'2 台机台·当前共 9 份登记',12)+button(242,71,130,44,'创建登记','plus',C.soft,C.blue)+
  machine(138,true,false,true)+R(16,505,358,202,16,C.card)+title(31,531,'右侧·机台 B',16)+chevron(132,531)+
  note(31,552,'1 个等待位置·2 份登记',12)+button(259,517,98,40,'结束本轮','end')+
  positionRow(569,0,[['北川','单人游玩']],true,'B')+positionRow(637,1,[['Yuki','单人游玩']],true,'B')+nav(0,false,true))
function orderConfirm() {
  const changes=[['Mika','位置 A3','位置 A1'],['Rin','位置 A1','位置 A2'],['小雨','位置 A2','位置 A3']]
  return frame(558,462,title(24,39,'调整等待顺序？',22)+title(24,93,'确认后的变化',14,C.sec)+
    box(24,116,510,153)+changes.map(([name,from,to],i)=>{
      const y=141+i*51
      return (i?L(25,y-25,533,y-25):'')+title(40,y,name,15)+note(255,y,from,14)+chevron(345,y)+
        note(389,y,to,14,i?C.red:C.blue)
    }).join('')+
    box(24,288,510,48,C.page,'none')+box(38,302,20,20,C.card,C.line,5)+
    note(69,312,'已经得到所有因这次调整而延后的玩家明确同意。',14,C.text)+
    button(24,354,510,48,'确认',null,C.grey,C.ter)+mid(279,432,'保持原有顺序',15,C.blue))
}
const terminalUpdate = () => frame(510,243,title(24,37,'机厅与系统',22)+
  title(24,82,'版本信息',14,C.sec)+box(24,104,462,112)+title(41,132,'现场终端',15)+
  end(468,132,'发现新版本 '+version,14,C.blue)+button(40,154,430,46,'下载更新'))
export const drawings = {
  't-update':terminalUpdate(),
  't-menu':registration(), 't-order':registration(true), 't-drag-confirm':orderConfirm(), 't-log':log(), 't-posmenu':position(false), 't-pair':position(true),
  't-round':endRound(false), 't-endround':endRound(true), 't-postpone':delay(false), 't-noshow':delay(true),
  't-create':scanDialog('create'), 't-checkin':scanDialog('check'), 't14-confirm':scanDialog('auth'),
  'w14-home':webHome(), 'w14-position':webPosition(), 'w12-mine':webMine(),
  'app-queue':phone(800,queue()), 'app-menu':appMenu(), 'app-profile':profile(),
  'app-pending':phone(800,queue(true)), 'app-update':update(), 'm-queue':management()
}
