// 玩家操作现场队列 in 设置 (1.4.0; docs/plans/remote-player-operations-2026-12.md 五.4, 七; contract
// docs/plans/remote-player-operations-contract-2026-12.md 一, 二; mockups M1–M3): the settings and
// 不允许操作的玩家 are kept by the server itself, not the terminal, so they are read from their
// own address and every change is done at once (direct), with nothing to wait for. The settings
// page and the list share what was read last, and the settings page's unsaved change is kept here
// too: the page is built again when 不允许操作的玩家 is opened and closed.
import { ref, watch } from 'vue'
import * as api from '../api.js'
import { dataGeneration, direct, failureText, onDataSwitched, state } from '../store.js'

export const PLAYER_QUEUE_ACTIONS_TITLE = '使用移动设备操作队列'
export const BLOCKED_TITLE = '不允许操作的玩家'
export const BLOCKED_INTRO = '这些玩家不能使用移动设备操作队列；本人的登记仍可以正常操作。'
export const SWITCH_TITLE = '允许使用移动设备操作队列'
export const VALIDITY_LABEL = '有效时间'
export const VALIDITY_HELP = '在现场扫码、在现场终端上用玩家资料登记，或正常游玩一轮，均视为已在现场确认；超过有效时间后，需要再次确认。'
const INTRO_WHO = '已登录玩家账户、正在排队并且在现场确认过的玩家'
// 不限 needs no confirmation on site (mockup M2's note).
const INTRO_WHO_UNLIMITED = '已登录玩家账户、正在排队的玩家'
const INTRO_REST = '，可以使用移动设备结束本轮、进入游玩位置、记录未到场、移除登记、推进至指定等待位置、撤回至等待顺序和补入至游玩位置。操作日志会写明操作者。'

/** The sentence under the page's title. */
export function playerQueueActionsIntro(validity) {
  return `${validity === 'UNLIMITED' ? INTRO_WHO_UNLIMITED : INTRO_WHO}${INTRO_REST}`
}

/** 有效时间, in the page's order: { value, title, description }. */
export const VALIDITY_OPTIONS = [
  { value: 'HOURS_1', title: '1 小时' },
  { value: 'HOURS_2', title: '2 小时' },
  { value: 'HOURS_3', title: '3 小时' },
  { value: 'HOURS_5', title: '5 小时' },
  // As the server counts it and the manual words it (1.4.2; it said 到当天营业结束为止).
  { value: 'TODAY', title: '当天', description: '营业时间内到本次营业结束；营业时间外到下一次营业开始。' },
  { value: 'UNLIMITED', title: '不限', description: '不需要在现场确认。' }
]

/** The value of the row in 设置 (M1): 已开启·2 小时, or 未开启. */
export function playerQueueActionsSummary(settings) {
  if (!settings?.enabled) return '未开启'
  const option = VALIDITY_OPTIONS.find((candidate) => candidate.value === settings.validity)
  return option ? `已开启·${option.title}` : '已开启'
}

/** What was read last (parsePlayerQueueActions), or null; [loadError] why it could not be read. */
export const playerQueueActions = ref(null)
export const playerQueueActionsLoading = ref(false)
export const playerQueueActionsLoadError = ref('')

/**
 * The settings page's unsaved change, { enabled, validity, base } with [base] the settings it was
 * made from (whose revision 保存 sends), or null for none. Dropped on 保存, when the page switches
 * data, and once it equals what the server holds.
 */
export const playerQueueActionsDraft = ref(null)
/** 保存 is being sent. */
export const playerQueueActionsSaving = ref(false)

function sameSettings(first, second) {
  return first.enabled === second.enabled && first.validity === second.validity
}

// A reading that shows what the draft says ends the draft (saved here, or by another manager).
watch(playerQueueActions, (latest) => {
  const draft = playerQueueActionsDraft.value
  if (draft && (!latest || sameSettings(draft, latest))) playerQueueActionsDraft.value = null
})

// Nothing of the other data stays: what was read, its draft, its answers still on their way.
onDataSwitched(() => {
  playerQueueActions.value = null
  playerQueueActionsDraft.value = null
  playerQueueActionsLoadError.value = ''
  playerQueueActionsLoading.value = false
  playerQueueActionsSaving.value = false
})

/** Reads the settings and the list; the settings read, or null where they could not be (or the page switched data meanwhile). */
export async function loadPlayerQueueActions() {
  const generation = dataGeneration()
  playerQueueActionsLoading.value = true
  try {
    const read = await api.fetchPlayerQueueActions()
    if (generation !== dataGeneration()) return null
    playerQueueActions.value = read
    playerQueueActionsLoadError.value = ''
    return read
  } catch (error) {
    if (generation === dataGeneration()) playerQueueActionsLoadError.value = failureText(error, '暂时无法连接服务端。')
    return null
  } finally {
    if (generation === dataGeneration()) playerQueueActionsLoading.value = false
  }
}

/** The settings the page shows: the draft where there is one, else what was read; null before. */
export function shownPlayerQueueActions() {
  return playerQueueActionsDraft.value || playerQueueActions.value
}

/** Changes [name] (enabled or validity) of the draft, which is dropped where it comes back to what the server holds. */
export function editPlayerQueueActions(name, value) {
  const settings = playerQueueActions.value
  if (!settings) return
  const current = playerQueueActionsDraft.value
  const next = { enabled: (current || settings).enabled, validity: (current || settings).validity, [name]: value }
  playerQueueActionsDraft.value = sameSettings(next, settings) ? null : { ...next, base: current?.base || settings }
}

/**
 * The draft over [fresh] settings, read after 保存 was refused (409 SETTINGS_CHANGED: another
 * manager saved meanwhile): a field keeps the draft's value only where this manager changed it
 * from the settings the draft was made from, and takes [fresh]'s otherwise, so that the next
 * 保存 does not undo the other change. Null where nothing is left to save.
 */
export function rebasePlayerQueueActionsDraft(draft, fresh) {
  const pick = (name) => (draft[name] !== draft.base[name] ? draft[name] : fresh[name])
  const next = { enabled: pick('enabled'), validity: pick('validity') }
  return sameSettings(next, fresh) ? null : { ...next, base: fresh }
}

/**
 * 保存 of the settings page, with the revision the draft was made from; [onDone] runs once the
 * server has saved it. Refused (the settings changed meanwhile, say), the settings are read again
 * and the draft is laid over them (rebasePlayerQueueActionsDraft), so that 保存 sends it over what
 * the banner said changed.
 */
export function savePlayerQueueActions({ onDone = null } = {}) {
  const draft = playerQueueActionsDraft.value
  if (!draft || playerQueueActionsSaving.value) return
  const generation = dataGeneration()
  playerQueueActionsSaving.value = true
  let done = false
  direct(
    { operation: '保存使用移动设备操作队列的设置', subject: state.overview?.venueName, success: '使用移动设备操作队列的设置已更新。' },
    async () => {
      const saved = await api.updatePlayerQueueActions({
        expectedRevision: draft.base.revision,
        enabled: draft.enabled,
        validity: draft.validity
      })
      done = true
      if (generation === dataGeneration()) {
        playerQueueActionsDraft.value = null
        playerQueueActions.value = saved
      }
      return state.overview?.venueName
    },
    {
      onDone,
      onFinished: () => {
        if (generation !== dataGeneration()) return
        playerQueueActionsSaving.value = false
        if (done) return
        loadPlayerQueueActions().then((fresh) => {
          // The draft as it is now: changed meanwhile, it still keeps the base it was made from.
          const current = playerQueueActionsDraft.value
          if (fresh && current) playerQueueActionsDraft.value = rebasePlayerQueueActionsDraft(current, fresh)
        })
      }
    }
  )
}

/** The profile of 玩家资料库 with [profileId], or null. */
function libraryProfile(profileId) {
  return state.overview?.profiles.find((profile) => profile.id === profileId) || null
}

/**
 * A profile of the list as the rows show it: the list's own fields, with the library's where the
 * server left them out.
 */
export function blockedProfileView(entry) {
  const library = libraryProfile(entry.id)
  return {
    id: entry.id,
    nickname: entry.nickname || library?.nickname || '未命名玩家',
    publicPlayerId: entry.publicPlayerId || library?.publicPlayerId || null,
    avatarUrl: entry.avatarUrl || library?.avatarUrl || null,
    addedAtMillis: entry.addedAtMillis
  }
}

/**
 * Adds the profile to 不允许操作的玩家 ([blocked]) or takes it off; the 管理端 banner says what was
 * done. Also the switch on the profile's page. [onFinished] runs either way.
 */
export function setProfileBlocked(profile, blocked, { onFinished = null } = {}) {
  direct(
    {
      operation: blocked ? '不允许使用移动设备操作队列' : '允许使用移动设备操作队列',
      subject: profile.nickname,
      success: blocked ? '已停用这名玩家使用移动设备操作队列的功能。' : '已恢复这名玩家使用移动设备操作队列的功能。'
    },
    async () => {
      const generation = dataGeneration()
      const updated = await api.setPlayerQueueActionsBlocked(profile.id, blocked)
      if (generation === dataGeneration()) playerQueueActions.value = updated
      return profile.nickname
    },
    { onFinished }
  )
}
