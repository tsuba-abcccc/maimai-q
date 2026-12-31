// 设置 of the web management console (ManagementSettingsTab.kt; docs/plans/management-redesign-2026-12.md,
// 三 “设置”; mockup m_settings): a grouped list; every row but the two switches opens a full page
// that saves only its own part (decision 4). The machine pages are in settingsMachines.js, the
// group 现场终端 in settingsTerminal.js. With the version list of /api/versions (VersionInfo.kt).
import { ref, shallowRef, toRaw, watch } from 'vue'
import * as api from '../api.js'
import { DAYS_OF_WEEK, DEFAULT_MACHINE_GROUP_ID, DEFAULT_MACHINE_GROUP_NAME } from '../model.js'
import { clock } from '../format.js'
import { back, closeSheet, openSheet, state, track } from '../store.js'
import { validMachinePairs } from './settingsDraft.js'
import { normalizeMachineGroupName } from './settingsMachines.js'

/** The pending-operation key of a settings save (one at a time: each carries the settings revision). */
export const SETTINGS_PENDING_KEY = 'settings'
export const REGISTRATION_KEY = 'registration-open'
export const POLICY_KEY = 'terminal-policy'

/** Sentences of the old settings page, kept. */
export const UNSUPPORTED_TAKEOVER = '当前终端版本不支持管理端接管。'
const NOT_TAKEN_OVER = '请先在“由管理端接管的设置”中点按“绑定并接管”。'
/** Why a page can be looked at but not saved for want of the token's permission. */
export const NO_PERMISSION = '当前管理身份没有修改这项设置的权限。'

/**
 * The kind of state.sheet for the sheets of 设置 (the queue's sheet host shows none of them), so
 * that the browser's 返回 closes a sheet before its page, as the app's back gesture does. The
 * page that opened one shows it: { kind: SETTINGS_SHEET, name, … }.
 */
export const SETTINGS_SHEET = 'settingsSheet'

/** Opens the sheet [name] of the page shown (not while operations are unavailable). */
export function openSettingsSheet(name, details = {}) {
  openSheet({ kind: SETTINGS_SHEET, name, ...details })
}

/** The sheet of 设置 shown, or null. */
export function settingsSheet() {
  return state.sheet?.kind === SETTINGS_SHEET ? state.sheet : null
}

/** Closes a sheet of 设置 (when its page goes, say); another sheet stays. */
export function closeSettingsSheet() {
  if (settingsSheet()) closeSheet()
}

// --- small helpers ------------------------------------------------------------------------------

/** Whether two plain values (the overview's objects, drafts) are equal, as Kotlin data classes compare. */
export function sameValue(first, second) {
  if (first === second) return true
  if (first === null || second === null || typeof first !== 'object' || typeof second !== 'object') return false
  if (Array.isArray(first) !== Array.isArray(second)) return false
  if (Array.isArray(first)) {
    return first.length === second.length && first.every((item, index) => sameValue(item, second[index]))
  }
  const keys = Object.keys(first)
  if (keys.length !== Object.keys(second).length) return false
  return keys.every((key) => Object.prototype.hasOwnProperty.call(second, key) && sameValue(first[key], second[key]))
}

/** A plain copy of the overview's data, for a page's draft. */
export function copyOf(value) {
  return value == null ? value : JSON.parse(JSON.stringify(toRaw(value)))
}

/**
 * Puts the [kept] text back into the field an input event came from (a field limited to a number
 * of characters shows only what is kept), unless an input method is still composing. Bound as
 * @input and @compositionend on an InputField whose value is limited.
 */
export function showKept(event, kept) {
  const field = event.target
  if (event.isComposing || !field || typeof field.value !== 'string') return
  if (field.value !== kept) field.value = kept
}

/** What the token and the terminal let the console change (ManagementSettingsAccess). */
export function settingsAccess(overview) {
  const supported = overview.terminalSettings.supported
  const bound = overview.terminalPolicy.managementAppBound
  return {
    capabilities: overview.capabilities,
    /** Settings the terminal executes need a terminal that supports takeover and has been taken over. */
    can: (capability) => supported && bound && capability === true,
    /** Why nothing can be changed, shown at the top of the pages; null when it can. */
    lockReason: !supported ? UNSUPPORTED_TAKEOVER : !bound ? NOT_TAKEN_OVER : null
  }
}

/** Why a page can be looked at but not saved: the terminal, or the token's permission (SettingsLockNotice). */
export function settingsLockReason(access, capability) {
  return access.lockReason ?? (!capability ? NO_PERMISSION : null)
}

// --- business hours (BusinessHours.kt) ----------------------------------------------------------

const MINUTES_PER_DAY = 24 * 60

function clampMinutes(minutes) {
  return Math.min(Math.max(minutes, 0), MINUTES_PER_DAY - 1)
}

function normalizedDaily(hours) {
  return { openingMinutes: clampMinutes(hours.openingMinutes), closingMinutes: clampMinutes(hours.closingMinutes) }
}

/** BusinessHoursSettings.normalized(): every day filled in and within the day. */
export function normalizedBusinessHours(hours) {
  return {
    enabled: hours.enabled,
    useWeeklySchedule: hours.useWeeklySchedule,
    defaultHours: normalizedDaily(hours.defaultHours),
    weeklyHours: Object.fromEntries(DAYS_OF_WEEK.map((day) => [day, normalizedDaily(hours.weeklyHours[day] || hours.defaultHours)]))
  }
}

/** HH:mm of [minutes] after midnight. */
export function formatBusinessTime(minutes) {
  const normalized = clampMinutes(minutes)
  return `${String(Math.floor(normalized / 60)).padStart(2, '0')}:${String(normalized % 60).padStart(2, '0')}`
}

const WEEKDAY_NAMES = { MONDAY: '周一', TUESDAY: '周二', WEDNESDAY: '周三', THURSDAY: '周四', FRIDAY: '周五', SATURDAY: '周六', SUNDAY: '周日' }

export function weekdayName(day) {
  return WEEKDAY_NAMES[day] || day
}


// --- saving a part ------------------------------------------------------------------------------

/** The old page's normalizedDraft: names filled in, machines in existing groups, pairs still possible. */
function normalizedForSending(draft) {
  const seen = new Set()
  let groups = draft.machineGroups
    .map((group, index) => ({ id: group.id, name: normalizeMachineGroupName(group.name, index) }))
    .filter((group) => {
      if (seen.has(group.id)) return false
      seen.add(group.id)
      return true
    })
  if (!groups.length) groups = [{ id: DEFAULT_MACHINE_GROUP_ID, name: DEFAULT_MACHINE_GROUP_NAME }]
  const groupIds = new Set(groups.map((group) => group.id))
  const fallbackGroup = groupIds.has(draft.defaultMachineGroupId) ? draft.defaultMachineGroupId : groups[0].id
  const machines = draft.machines.map((machine) => {
    const remark = machine.configuration.remark.trim() || `机台 ${machine.id}`
    return {
      ...machine,
      name: `${remark}·机台 ${machine.id}`,
      groupId: groupIds.has(machine.groupId) ? machine.groupId : fallbackGroup,
      capacity: machine.configuration.capacity,
      configuration: { ...machine.configuration, remark }
    }
  })
  // A group without machines cannot be shown first (the terminal's rule).
  const usedGroups = new Set(machines.map((machine) => machine.groupId))
  const defaultGroup = usedGroups.has(fallbackGroup)
    ? fallbackGroup
    : groups.find((group) => usedGroups.has(group.id))?.id ?? fallbackGroup
  // As the terminal: a group without machines is dropped on saving (also after the last machine
  // of a group is deleted); the server refuses empty groups.
  const keptGroups = groups.filter((group) => usedGroups.has(group.id))
  return {
    ...draft,
    businessHours: normalizedBusinessHours(draft.businessHours),
    machineGroups: keptGroups.length ? keptGroups : groups.slice(0, 1),
    defaultMachineGroupId: defaultGroup,
    machines,
    pairedMachineQueue: draft.pairedMachineQueue
      ? { ...draft.pairedMachineQueue, pairs: validMachinePairs(draft.pairedMachineQueue.pairs, machines) }
      : null
  }
}

/**
 * Sends updateTerminalSettings built from the current overview with only [change] applied, so a
 * page sends nothing but its own part (decision 4). [label] {operation, subject, success}; [keys]
 * more pending keys; [onDone] when the terminal has done it; [basedOn] the overview the page's
 * draft was taken from (rememberSettingsBase), whose revisions are sent.
 */
export function submitSettingsPart(label, reason, change, { keys = [], onDone = null, basedOn = null } = {}) {
  const current = state.overview
  if (!current) return null
  const settings = current.terminalSettings
  const expected = basedOn || current
  const draft = normalizedForSending(change({
    showCommonPlayPreview: settings.showCommonPlayPreview,
    businessHours: settings.businessHours,
    machineGroups: settings.machineGroups,
    defaultMachineGroupId: settings.defaultMachineGroupId,
    machines: current.machines,
    pairedMachineQueue: settings.pairedMachineQueue
  }))
  return track(label, [...keys, SETTINGS_PENDING_KEY], onDone, () => api.updateTerminalSettings({
    // The revisions the page's draft was read at: when the terminal changed the settings since,
    // the terminal refuses the save instead of the draft undoing that change.
    expectedQueueId: expected.queueId,
    expectedSettingsRevision: expected.terminalSettings.revision,
    expectedPolicyRevision: expected.terminalPolicy.revision,
    expectedMachineConfigurationRevision: expected.machineConfigurationRevision,
    expectedRegistrationOpen: expected.registrationOpen,
    showCommonPlayPreview: draft.showCommonPlayPreview,
    businessHours: draft.businessHours,
    machineGroups: draft.machineGroups,
    defaultMachineGroupId: draft.defaultMachineGroupId,
    machines: draft.machines,
    reason,
    pairedMachineQueue: draft.pairedMachineQueue
  }))
}

function settingsBaseKey(overview) {
  return JSON.stringify([
    overview.queueId,
    overview.terminalSettings.revision,
    overview.machineConfigurationRevision,
    overview.terminalPolicy.revision,
    overview.registrationOpen
  ])
}

/**
 * The overview a settings page's draft was taken from (2026-12-13 review), as a ref. While the
 * staff have not changed the draft ([edited] is false against the base), newer settings replace it
 * through [rebase]; once they have, the base stays, and its revisions go with the save, so the
 * terminal refuses it if it changed those settings meanwhile instead of the save silently undoing
 * them. Call in a page's setup.
 */
export function rememberSettingsBase(edited, rebase) {
  const base = shallowRef(state.overview)
  watch(
    [() => (state.overview ? settingsBaseKey(state.overview) : null), () => (base.value ? edited(base.value) : false)],
    () => {
      const overview = state.overview
      if (!overview || !base.value) return
      if (settingsBaseKey(overview) !== settingsBaseKey(base.value) && !edited(base.value)) {
        base.value = overview
        rebase(overview)
      }
    }
  )
  return base
}

/**
 * Closes the page it was called on (in its setup) once the terminal has done it, unless another
 * page is shown by then.
 */
export function rememberPageCloser() {
  const page = toRaw(state.pages[state.pages.length - 1])
  return () => {
    if (state.pages.length && toRaw(state.pages[state.pages.length - 1]) === page) back()
  }
}

// --- the tab ------------------------------------------------------------------------------------

export function sendRegistrationOpen(open) {
  const current = state.overview
  if (!current) return
  track(
    {
      operation: open ? '开启登记排队' : '关闭登记排队',
      subject: current.venueName,
      success: open ? '登记排队已开启，并开始新的空队列。' : '登记排队已关闭，所有机台的登记已移除。'
    },
    [REGISTRATION_KEY],
    null,
    () => api.updateRegistrationAvailability({
      expectedQueueId: current.queueId,
      expectedQueueRevision: current.queueRevision,
      expectedPolicyRevision: current.terminalPolicy.revision,
      expectedMachineConfigurationRevision: current.machineConfigurationRevision,
      expectedRegistrationOpen: current.registrationOpen,
      registrationOpen: open,
      expectedRegistrationIds: current.machines.flatMap((machine) => [
        ...machine.playing.map((registration) => registration.registrationId),
        ...machine.waiting.map((registration) => registration.registrationId)
      ]),
      confirmClearQueue: !open,
      reason: open ? '管理端开启登记排队' : '管理端关闭登记排队'
    })
  )
}

export function businessHoursSummary(hours) {
  if (!hours.enabled) return '已关闭'
  if (hours.useWeeklySchedule) return '按星期分别设置'
  return `每天 ${formatBusinessTime(hours.defaultHours.openingMinutes)} 至 ${formatBusinessTime(hours.defaultHours.closingMinutes)}`
}

export function machinesSummary(machines) {
  const stopped = machines.filter((machine) => !machine.operational).length
  return stopped === 0 ? `${machines.length} 台，均正常使用` : `${machines.length} 台，${stopped} 台已停止使用`
}

export function pairsSummary(settings, machines) {
  if (!settings.enabled) return '已关闭'
  const pairs = validMachinePairs(settings.pairs, machines)
  const byStableId = new Map(machines.filter((machine) => machine.stableId != null).map((machine) => [machine.stableId, machine]))
  if (pairs.length === 0) return '已开启'
  if (pairs.length === 1) return `已开启·机台 ${byStableId.get(pairs[0][0])?.id} 与机台 ${byStableId.get(pairs[0][1])?.id}`
  return `已开启·${pairs.length} 对`
}

export function versionsSummary(list) {
  if (!list || !list.rows.length) return ''
  if (list.rows.every((row) => row.tone === 'GOOD')) return '均为最新'
  if (list.rows.some((row) => row.tone === 'ATTENTION')) return '有新版本'
  return ''
}

/** The app's own time format (the old top bar's 刷新时间): MM-dd HH:mm. */
export function settingsTime(millis) {
  const date = new Date(millis)
  return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${clock(millis)}`
}

// --- the version list (VersionInfo.kt) ----------------------------------------------------------

const VERSION_VALUE = /^[0-9][A-Za-z0-9.+-]{0,39}$/

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

/** JSONObject.optLong: a number or a numeric string, else [fallback]. */
function longOf(source, name, fallback = 0) {
  const value = source?.[name]
  if (typeof value === 'number' && Number.isFinite(value)) return Math.trunc(value)
  if (typeof value === 'string' && value.trim() && Number.isFinite(Number(value))) return Math.trunc(Number(value))
  return fallback
}

function stringOf(source, name) {
  const value = source?.[name]
  return value === undefined || value === null ? '' : String(value)
}

function versionText(source) {
  if (!isObject(source)) return null
  const version = stringOf(source, 'version')
  if (!VERSION_VALUE.test(version)) return null
  const build = longOf(source, 'build', 0)
  return build > 0 ? `${version}（构建 ${build}）` : version
}

function sameVersion(left, right) {
  return isObject(left) && isObject(right) &&
    stringOf(left, 'version') === stringOf(right, 'version') && longOf(left, 'build', 0) === longOf(right, 'build', 0)
}

/** [label, tone] of a component's status; tone GOOD, ATTENTION or NEUTRAL. */
export function versionStatusLabel(status) {
  switch (status) {
    case 'LATEST': return ['已是最新版本', 'GOOD']
    case 'UPDATE_AVAILABLE': return ['有新版本', 'ATTENTION']
    case 'PROJECT_UPDATE': return ['项目已发布新版本', 'ATTENTION']
    case 'AHEAD': return ['高于公开版本', 'NEUTRAL']
    case 'UNAVAILABLE': return ['暂时不可用', 'NEUTRAL']
    default: return ['暂时无法确认', 'NEUTRAL']
  }
}

/**
 * /api/versions as {caption, rows: [{key, name, statusLabel, tone, lines: [{label, value}],
 * notice}]}; [formatTime] turns epoch milliseconds into the short time the list shows.
 */
export function parseVersionList(source, formatTime) {
  if (!isObject(source) || !Array.isArray(source.components)) throw new Error('Invalid version list')
  const published = isObject(source.published) ? source.published : null
  const checkedAt = published ? longOf(published, 'checked_at', 0) : 0
  let caption
  if (published?.enabled !== true) caption = '机厅未开启项目最新版本查询，以下只显示机厅当前的版本。'
  else if (checkedAt > 0) caption = `项目最新版本查询于 ${formatTime(checkedAt)}。`
  else caption = '暂时无法查询项目最新版本，以下只显示机厅当前的版本。'
  const rows = source.components.filter(isObject).flatMap((component) => {
    const key = stringOf(component, 'key')
    const name = stringOf(component, 'name')
    if (!name.trim()) return []
    const [statusLabel, tone] = versionStatusLabel(stringOf(component, 'status'))
    const current = isObject(component.current) ? component.current : null
    const offered = isObject(component.offered) ? component.offered : null
    const latest = isObject(component.published) ? component.published : null
    const lines = []
    if (component.available !== false) {
      lines.push({ label: '当前版本', value: versionText(current) ?? (key === 'terminal' ? '尚未上报' : '未知') })
      // Only where the venue offers something other than what the terminal runs.
      if (key === 'terminal' && offered && !sameVersion(offered, current)) {
        const text = versionText(offered)
        if (text) lines.push({ label: '可安装版本', value: text })
      }
      const latestText = versionText(latest)
      if (latestText) lines.push({ label: '项目最新版本', value: latestText })
      if (key === 'terminal') {
        const reportedAt = current ? longOf(current, 'reported_at', 0) : 0
        if (reportedAt > 0) lines.push({ label: '最后上报', value: formatTime(reportedAt) })
      }
    }
    const notice = stringOf(component, 'notice')
    return [{ key, name, statusLabel, tone, lines, notice: notice.trim() ? notice : null }]
  })
  return { caption, rows }
}

/**
 * One line for a row (VersionRow.summary): the current version, with its status where it is not
 * 已是最新版本, or the status alone where no version is known.
 */
export function versionRowSummary(row) {
  const current = row.lines.find((line) => line.label === '当前版本')?.value
  if (current == null) return row.statusLabel
  return row.tone === 'GOOD' ? current : `${current}·${row.statusLabel}`
}

/**
 * /api/versions as the version list (rememberVersionList): [result] is null while reading,
 * {list} once read, {error} when it could not be; [read] reads it (again).
 */
export function rememberVersionList() {
  const result = ref(null)
  let attempt = 0
  async function read() {
    attempt += 1
    const mine = attempt
    result.value = null
    let next
    try {
      next = { list: parseVersionList(await api.fetchVersions(), settingsTime) }
    } catch (error) {
      next = { error }
    }
    if (mine === attempt) result.value = next
  }
  return { result, read }
}
