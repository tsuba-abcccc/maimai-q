// What every sheet of 排队登记 needs (ManagementQueueSheetScope): the data, sending, moving to
// another sheet, explaining. The host (QueueSheetHost.vue) makes one per sheet shown and gives
// it to the sheet as its `scope` prop.
//
// Sheets (state.sheet): { kind: 'registration', machineId, registrationId },
// { kind: 'position', machineId, index } (index from 1, null the playing position),
// { kind: 'machine', machineId }, { kind: 'endRound', machineId }, { kind: 'enterPlaying', machineId }.
import { allRegistrations } from '../model.js'
import { closeSheet, openSheet, queueAction, state } from '../store.js'

export function createSheetScope(explain) {
  let sent = false
  const scope = {
    get state() { return state },
    get overview() { return state.overview },
    get nowMillis() { return state.now },
    get canEdit() { return state.overview?.capabilities.queueEditAll === true },
    /** Moves to another sheet, or closes with null. */
    go(sheet) {
      if (sheet) openSheet(sheet)
      else closeSheet()
    },
    close() { closeSheet() },
    /** Why an operation is grey, in a sheet of its own over this one (我知道了). */
    explain(title, reason, icon = null) { explain(title, reason, icon) },
    machine(id) { return state.overview?.machines.find((machine) => machine.id === id) || null },
    /** Closes the sheet and sends [request]; a second tap before it has closed sends nothing. */
    send(request, operation, subject, onDone = null) {
      if (sent) return
      sent = true
      closeSheet()
      queueAction(request, operation, subject, onDone)
    },
    /** For sends of other kinds (a chain, a queue command): true the first time only. */
    claimSend() {
      if (sent) return false
      sent = true
      return true
    },
    otherMachines(machine) { return (state.overview?.machines || []).filter((item) => item.id !== machine.id) },
    pairedMachineName(machine) {
      if (!machine.pairedMachineId) return null
      return scope.machine(machine.pairedMachineId)?.name || `机台 ${machine.pairedMachineId}`
    },
    get allRegistrations() { return allRegistrations(state.overview) },
    /** Whether [name] is used by another registration of the venue (as the terminal compares). */
    nameTaken(name, exceptRegistrationId = null) {
      const normalized = name.trim()
      if (!normalized) return false
      return scope.allRegistrations.some((registration) => registration.registrationId !== exceptRegistrationId &&
        registration.displayId.trim().toLowerCase() === normalized.toLowerCase())
    },
    /** The first waiting position of [machine] (its index from 1), or null. */
    firstWaitingIndex(machine) { return machine.waitingPositions[0]?.index ?? null }
  }
  return scope
}

/** The terminal's sentence when what a sheet was opened on is gone (QueueSheetChanged.vue). */
export const QUEUE_SHEET_CHANGED = '队列位置、组内登记或登记状态已发生变化，请重新选择后再操作。'
/** The terminal's stopped-machine sentence of the position menu and the machine's operations. */
export const QUEUE_MACHINE_STOPPED_REASON = '当前机台已停止使用，暂不能执行这项操作。'
/** 当前管理身份没有修改队列的权限。 */
export const QUEUE_NO_EDIT_REASON = '当前管理身份没有修改队列的权限。'
