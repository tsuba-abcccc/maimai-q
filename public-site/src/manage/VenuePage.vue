<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import FullPage from './components/FullPage.vue'
import AppSheet from './components/AppSheet.vue'
import SheetTitle from './components/SheetTitle.vue'
import SheetActions from './components/SheetActions.vue'
import DetailRow from './components/DetailRow.vue'
import RowGroup from './components/RowGroup.vue'
import BarButton from './components/BarButton.vue'
import InputField from './components/InputField.vue'
import Icon from './components/Icon.vue'
import SectionLabel from './components/SectionLabel.vue'
import { dateTime, clockSeconds } from './format.js'
import { venueRequest, requestId, venueUsage } from './api.js'
import { back, canOperate, fail, failureText, loadDirectory, open, selectVenue, signOut, state } from './store.js'
import { forgetNotifications } from './settings/notifications.js'

const props = defineProps({ page: { type: Object, required: true }, root: Boolean })
const { kind, id } = props.page
const creating = kind === 'newVenue'
const editing = creating || kind === 'editVenue' || kind === 'instance'
const choosing = kind === 'choose'
const name = ref(props.page.venue?.name || (kind === 'instance' ? state.instance.name : '') || '')
const city = ref(props.page.venue?.city || '')
const description = ref(props.page.venue?.description || '')
const source = ref('')
const detail = ref(null)
const usage = ref(null)
const error = ref('')
const busy = ref(false)
const confirmation = ref(null)
const issued = ref(null)
const writable = computed(() => canOperate() && !state.serverUnreachable)
const active = computed(() => state.venues.filter(v => v.status === 'ACTIVE'))
const groups = computed(() => choosing ? [active.value] : [active.value, state.venues.filter(v => v.status === 'DISABLED')])
const title = computed(() => ({
  choose: '选择机厅', venues: '机厅管理', instance: '服务端信息', venue: detail.value?.name || '机厅信息',
  newVenue: '新建机厅', editVenue: '编辑机厅信息', venueUsage: '机厅使用情况'
})[kind])
const valid = computed(() => name.value.trim() && Array.from(name.value.trim()).length <= 40 &&
  Array.from(city.value.trim()).length <= 20 && Array.from(description.value.trim()).length <= 200)
const path = 'venues/' + encodeURIComponent(id)
const label = v => v.name || '未命名机厅'
const identity = v => [v.city, v.code].filter(Boolean).join('　')
let live = true
onBeforeUnmount(() => { live = false })
onMounted(read)
async function read() {
  if (props.root || editing || busy.value) return
  error.value = ''
  busy.value = true
  try {
    if (kind === 'venueUsage') usage.value = await venueUsage(id)
    else if (kind === 'venue') detail.value = (await venueRequest(path)).venue
    else await loadDirectory({ initial: false })
  } catch (e) { error.value = failureText(e, '暂时无法读取。') }
  finally { busy.value = false }
}

let lastBody, creationId
async function save() {
  if (!valid.value || busy.value || !writable.value) return
  const body = { name: name.value.trim(), city: city.value.trim(), description: description.value.trim() }
  if (creating) {
    if (source.value) Object.assign(body, { initial_settings: 'copy_from', copy_from: source.value })
    const key = JSON.stringify(body)
    if (lastBody !== key) creationId = requestId()
    lastBody = key
    body.request_id = creationId
  }
  busy.value = true
  try {
    const result = kind === 'instance'
      ? await venueRequest('instance', 'PATCH', { instance_name: body.name })
      : await venueRequest(creating ? 'venues' : path, creating ? 'POST' : 'PATCH', body)
    if (!live) return
    if (result.instance) state.instance = result.instance
    if (result.venue) {
      const v = result.venue
      if (creating) state.venues.push(v)
      else state.venues = state.venues.map(row => row.id === id ? v : row)
    }
    back()
    if (creating) open({kind:'venue', id:result.venue.id})
  } catch (e) { if (live) fail(failureText(e, '未能保存，请重试。')) }
  finally { busy.value = false }
}

function ask(action, terminal) {
  const v = detail.value
  const venue = '“' + label(v) + '”' + '（' + v.code + '）'
  const blocked = action === 'disable' || (action === 'release' && terminal.owns_queue)
    ? (v.disable_blockers || []).map(b => b.message).join('') : ''
  const device = terminal ? [terminal.name, terminal.id].filter(Boolean).join('　') : ''
  const [verb, text] = {
    disable: ['停用机厅', (active.value.length === 1 ? '这是最后一家启用的机厅。' : '') + '停用后玩家无法进入这个机厅。机厅资料和历史记录会保留。'],
    enable: ['启用机厅', '启用后玩家可以选择这个机厅。' + (active.value.length ? '请先确认各端已更新，旧版客户端可能无法选择机厅。' : '')],
    release: ['解除绑定', '这台终端需要重新注册。原机厅的队列、授权和操作不会随终端转移。'],
    reissue: ['补发凭证', '原凭证将立即失效。']
  }[action]
  confirmation.value = { action, terminal, verb, venue, device, blocked, text }
}
async function submit() {
  const { action, terminal, device } = confirmation.value
  if (busy.value || !writable.value) return
  busy.value = true
  confirmation.value = null
  try {
    if (terminal) {
      const url = path + '/terminals/' + encodeURIComponent(terminal.id)
      const result = action === 'release' ? await venueRequest(url,'DELETE') : await venueRequest(url+'/reissue','POST')
      if (live) issued.value = { device, token: result.registration_token, expires: result.expires_at }
    } else {
      const result = await venueRequest(path + '/' + action, 'POST')
      if (live) detail.value = result.venue
    }
  } catch (e) { if (live) fail(failureText(e,'操作未完成，请刷新后查看。')) }
  finally {
    if (live) {
      await loadDirectory({ initial:false })
      busy.value = false
      if (live) await read()
    }
  }
}
async function leave() {
  if (await signOut()) forgetNotifications()
}
</script>

<template>
  <FullPage :title="title" :on-back="root ? false : null">
    <p v-if="error || state.directoryError" class="m-notice is-danger">{{ error || state.directoryError }}</p>
    <button v-if="error || state.directoryError" class="m-text-link" @click="error ? read() : loadDirectory({ initial: !state.instance })">重新读取</button>
    <p v-if="busy || state.directoryBusy" class="m-page-note">正在读取…</p>
    <template v-if="(choosing || kind==='venues') && state.instance">
      <p v-if="!active.length" class="m-page-subtitle">暂无启用的机厅。请启用已有机厅，或新建机厅。</p>
      <template v-for="(list,i) in groups" :key="i">
        <SectionLabel v-if="!choosing && list.length" :text="i ? '已停用' : '已启用'" />
        <RowGroup v-if="list.length">
          <button v-for="v in list" :key="v.id" class="m-detail-row venue-row"
            :class="{ selected:choosing && state.venueId===v.id }"
            :disabled="busy || state.directoryBusy || !writable"
            @click="choosing ? selectVenue(v.id) : open({kind:'venue',id:v.id})">
            <span><span class="m-row-title">{{ label(v) }}</span>
              <span class="m-row-text">{{ identity(v) }} {{ !choosing && state.venueId===v.id ? '当前机厅' : '' }}</span></span>
            <Icon v-if="!choosing" name="chevron" :size="14" class="m-chevron" />
            <Icon v-else-if="state.venueId===v.id" name="check" />
          </button>
        </RowGroup>
      </template>
      <template v-if="!choosing">
        <RowGroup>
          <DetailRow label="新建机厅" label-tone="blue" :clickable="writable" @click="open({kind:'newVenue'})" />
          <DetailRow label="服务端信息" :clickable="writable" :value="state.instance.name || state.instance.code" @click="open({kind:'instance'})" />
        </RowGroup>
      </template>
    </template>
    <button v-if="root" class="m-text-link" @click="leave">退出登录</button>
    <template v-if="editing">
      <template v-if="kind==='instance'">
        <RowGroup>
          <DetailRow label="服务端编号" :value="state.instance.code" :clickable="false" />
          <DetailRow label="访问地址" :value="state.instance.public_url || '未设置'" :clickable="false" />
        </RowGroup>
      </template>
      <SectionLabel :text="kind==='instance'?'服务端名称':'机厅名称'" />
      <InputField v-model="name" label="名称" placeholder="1 至 40 个字符" />
      <template v-if="kind!=='instance'">
        <SectionLabel text="城市" /><InputField v-model="city" label="城市" placeholder="选填，最多 20 个字符" />
        <SectionLabel text="机厅简介" /><InputField v-model="description" label="机厅简介" placeholder="选填，最多 200 个字符" />
      </template>
      <template v-if="creating">
        <SectionLabel text="初始设置" />
        <RowGroup>
          <button v-for="v in [{id:'',name:'使用默认设置'}, ...state.venues]" :key="v.id" class="m-radio-row" @click="source=v.id">
            <span class="m-radio" :class="{'is-on':source===v.id}"></span>
            <span>{{ v.id ? '复制“'+label(v)+'”的设置（'+v.code+'）' : v.name }}</span>
          </button>
        </RowGroup>
        <p v-if="source" class="m-page-note">复制营业时间、机台和玩家排队操作设置。限制名单、终端、登记和历史记录不会复制。</p>
        <p class="m-page-note">新机厅创建后处于停用状态。启用后才能注册终端。</p>
        <p v-if="state.venues.length===1" class="m-notice is-warning">创建后，旧版管理端可能无法继续管理机厅。请先更新管理端。</p>
      </template>
    </template>
    <template v-if="detail">
      <SectionLabel text="机厅信息" />
      <RowGroup>
        <DetailRow label="机厅编号" :value="detail.code" :clickable="false" />
        <DetailRow label="城市" :value="detail.city || '未填写'" :clickable="false" />
        <DetailRow label="机厅简介" :value="detail.description || '未填写'" :clickable="false" />
        <DetailRow label="状态" :value="detail.status==='ACTIVE'?'已启用':'已停用'" :clickable="false" />
        <DetailRow label="编辑机厅信息" label-tone="blue" @click="open({kind:'editVenue',id,venue:detail})" />
      </RowGroup>
      <SectionLabel text="排队状态" />
      <RowGroup>
        <DetailRow label="上次同步" :value="detail.last_snapshot_at ? dateTime(detail.last_snapshot_at) : '尚未同步'" :clickable="false" />
        <DetailRow label="上次同步时的登记" :value="detail.last_snapshot_at ? detail.registration_count+' 份' : '暂无记录'" :clickable="false" />
        <DetailRow label="等待处理的操作" :value="detail.pending_commands+' 项'" :clickable="false" />
      </RowGroup>
      <SectionLabel text="现场终端" />
      <p v-if="!detail.terminals.length" class="m-page-note">暂无绑定的终端。请在启用机厅后到现场终端完成注册。</p>
      <RowGroup v-for="device in detail.terminals" :key="device.id">
        <DetailRow :label="device.name || '未命名终端'" :value="device.id" :clickable="false" />
        <DetailRow v-if="device.owns_queue" label="队列同步终端" :value="detail.terminal_online?'在线':'离线'" :clickable="false" />
        <DetailRow label="上次联系" :value="device.last_seen_at ? dateTime(device.last_seen_at) : '暂无记录'" :clickable="false" />
        <DetailRow label="解除绑定" label-tone="danger" @click="ask('release',device)" />
      </RowGroup>
      <template v-if="detail.released_terminals?.length">
        <SectionLabel text="待重新注册" />
        <RowGroup><DetailRow v-for="r in detail.released_terminals" :key="r.id" :label="r.id" value="补发凭证" @click="ask('reissue',r)" /></RowGroup>
      </template>
      <RowGroup>
        <DetailRow v-if="detail.status==='ACTIVE'" label="停用机厅" label-tone="danger" @click="ask('disable')" />
        <DetailRow v-else label="启用机厅" label-tone="blue" @click="ask('enable')" />
      </RowGroup>
      <button class="m-text-link" :disabled="busy" @click="read">刷新机厅信息</button>
    </template>
    <template v-if="usage">
      <p class="m-page-subtitle">{{ page.name }}</p>
      <RowGroup><DetailRow label="累计使用次数最多的机厅" :value="usage.frequent_venue ? label(usage.frequent_venue) : '暂无记录'" :clickable="false" /></RowGroup>
      <SectionLabel text="使用次数" />
      <p v-if="!usage.usage.length" class="m-page-note">暂无记录</p>
      <RowGroup v-else><DetailRow v-for="u in usage.usage" :key="u.venue.id" :label="label(u.venue)+'（'+u.venue.code+'）'" :value="u.usage_count+' 次'" :clickable="false" /></RowGroup>
      <SectionLabel text="最近到访" />
      <p v-if="!usage.recent_visits.length" class="m-page-note">暂无记录</p>
      <RowGroup v-else><DetailRow v-for="(v,i) in usage.recent_visits" :key="i" :label="label(state.venues.find(p=>p.id===v.venue_id) || {})" :value="dateTime(v.used_at)" :clickable="false" /></RowGroup>
    </template>
    <template v-if="editing" #bottom><BarButton :text="creating?'创建机厅':'保存'" :enabled="Boolean(valid && !busy && writable)" @click="save" /></template>
  </FullPage>
  <AppSheet v-if="confirmation" :label="confirmation.verb" @close="confirmation=null">
    <SheetTitle :title="confirmation.blocked ? '暂不能'+confirmation.verb : confirmation.verb+'？'" />
    <p class="m-sheet-text">{{ confirmation.venue }} {{ confirmation.device }}</p>
    <p class="m-sheet-text">{{ confirmation.blocked || confirmation.text }}</p>
    <BarButton v-if="confirmation.blocked" text="刷新机厅信息" class="m-sheet-primary" @click="confirmation=null; read()" />
    <SheetActions v-else :confirm-text="confirmation.verb" :enabled="!busy && writable" :danger="['disable','release'].includes(confirmation.action)" @cancel="confirmation=null" @confirm="submit" />
  </AppSheet>
  <AppSheet v-if="issued" label="重新注册凭证" @close="issued=null">
    <SheetTitle title="重新注册凭证" />
    <p class="m-sheet-text">{{ issued.device }}</p>
    <div class="venue-code">{{ issued.token.match(/.{1,4}/g).join(' ') }}</div>
    <p class="m-sheet-text">{{ clockSeconds(issued.expires) }} 前有效，只能使用一次。关闭后可在“待重新注册”中补发。</p>
    <BarButton class="m-sheet-primary" text="完成" @click="issued=null" />
  </AppSheet>
</template>

<style scoped>
.venue-row { padding:12px 14px; justify-content:space-between; overflow-wrap:anywhere }
.selected { color:var(--blue) }
.venue-code { margin:16px 0; font-size:30px; font-weight:600; text-align:center; font-variant-numeric:tabular-nums; letter-spacing:2px }
:deep(.m-detail-row-value) { min-width:0; overflow-wrap:anywhere }
</style>
