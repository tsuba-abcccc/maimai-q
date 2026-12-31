import { takeoverReason } from '../operationAccess.js'
// The helpers of the machine menu and the round sheets (the top-level management* functions of
// ManagementQueueMachineSheets.kt, the prefix dropped), with the terminal's wording they use.
import * as api from '../api.js'
import { state, track } from '../store.js'
import { formatWaitAmount } from './queueTexts.js'

/** Registrations a machine holds at most (the terminal's limit). */
const MACHINE_REGISTRATION_LIMIT = 20

/** The value under 新登记预计等待 on a machine card, so it does not repeat 预计 (the terminal's formatJoinWaitEstimate). */
export function formatJoinWaitEstimate(minutes) {
  if (minutes === null || minutes === undefined) return '暂时无法估算'
  if (minutes <= 0) return '很快可以游玩'
  return formatWaitAmount(minutes)
}

/** 登记已满, or the terminal's formatJoinWaitEstimate: 暂时无法估算, 很快可以游玩 or 约 N 分钟. */
export function newRegistrationWait(machine) {
  return machine.registrationCount >= MACHINE_REGISTRATION_LIMIT ? '登记已满' : formatJoinWaitEstimate(machine.newRegistrationWaitMinutes)
}

/** The terminal's machineGameTypeLabel. */
export function machineGameTypeLabel(gameType) {
  switch (gameType) {
    case 'MAIMAI_DX': return '舞萌 DX'
    case 'CHUNITHM': return '中二节奏'
    case 'ONGEKI': return 'Ongeki'
    case 'DANCE_CUBE': return '舞立方'
    case 'TAIKO_NO_TATSUJIN': return '太鼓达人'
    default: return '其他'
  }
}

/** The terminal's machineGameTypeDisplayName: the custom name of 其他, otherwise the game's. */
export function machineGameTypeDisplayName(configuration) {
  return configuration.gameType === 'OTHER' ? configuration.customGameType : machineGameTypeLabel(configuration.gameType)
}

/** The reasons a machine is stopped for, as on the settings page of the machine. */
export const QUEUE_STOP_REASONS = [
  ['NOT_POWERED_ON', '机台未开机'],
  ['NETWORK_DISCONNECTED', '机台断网'],
  ['MAINTENANCE', '机台维护'],
  ['OTHER', '其他原因']
]

/** The queue-core MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS. */
export const MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS = 40

/** Stops or resumes [machine] through the terminal (updateMachineStatus), with the banners (ManagementState.sendQueueMachineStatus). */
export function sendQueueMachineStatus(machine, operational, reason, detail) {
  const current = state.overview
  if (!current || takeoverReason(current, current.capabilities.machineStatusEdit, true)) return null
  return track(
    {
      operation: operational ? '恢复正常使用' : '停止使用',
      subject: machine.name,
      success: operational ? `${machine.name} 已恢复正常使用。` : `${machine.name} 已停止使用。`
    },
    [machine.id],
    null,
    () => api.updateMachineStatus({
      expectedQueueId: current.queueId,
      expectedPolicyRevision: current.terminalPolicy.revision,
      expectedMachineConfigurationRevision: current.machineConfigurationRevision,
      machine,
      operational,
      stopReason: reason,
      stopReasonDetail: detail,
      reason: operational ? '管理端恢复机台' : '管理端停止机台'
    })
  )
}
