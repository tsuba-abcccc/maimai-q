// The terminal settings the management console sends in one command (ManagementSettingsDraft.kt).
//
// A draft is { showCommonPlayPreview, businessHours, machineGroups, defaultMachineGroupId,
// machines, pairedMachineQueue }, with the overview's objects; pairedMachineQueue is null when the
// terminal does not offer the setting, and the command then leaves it out.

/**
 * The pairs that are still possible with [machines]: both machines present, the same play
 * capacity, each machine in one pair at most. Editing machines can make a pair impossible.
 * A pair is [firstStableId, secondStableId].
 */
export function validMachinePairs(pairs, machines) {
  const machineByStableId = new Map(machines.filter((machine) => machine.stableId != null).map((machine) => [machine.stableId, machine]))
  const used = new Set()
  return pairs.filter(([first, second]) => {
    const firstMachine = machineByStableId.get(first)
    const secondMachine = machineByStableId.get(second)
    const valid = Boolean(firstMachine && secondMachine) && first !== second &&
      !used.has(first) && !used.has(second) &&
      firstMachine.configuration.capacity === secondMachine.configuration.capacity
    if (valid) {
      used.add(first)
      used.add(second)
    }
    return valid
  })
}

// Reassign letters only. The submitted configuration and pair membership use stable IDs.
export function withoutMachine(machines, target) {
  if (machines.length < 2 || !machines.some(m => m.id === target.id && m.stableId === target.stableId)) {
    throw new Error('机台配置已更新，请刷新后重试。')
  }
  const ordered = [...machines].sort((a, b) => a.id.localeCompare(b.id))
  return ordered.filter(m => m.id !== target.id).map((machine, index) => ({ ...machine, id: ordered[index].id }))
}
