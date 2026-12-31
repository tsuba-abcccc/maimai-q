package com.abcccc.maimaiqueue

// The terminal settings the management app sends in one command (kept from the old
// ManagementSettingsUi.kt when the settings tab was rebuilt, 2026-12-13).

internal data class ManagementSettingsDraft(
    val showCommonPlayPreview: Boolean,
    val businessHours: BusinessHoursSettings,
    val machineGroups: List<MachineGroupConfiguration>,
    val defaultMachineGroupId: String,
    val machines: List<ManagementMachine>,
    /** Null when the terminal does not offer the setting; the command then leaves it out. */
    val pairedMachineQueue: PairedMachineQueueConfiguration? = null
)

/**
 * The pairs that are still possible with [machines]: both machines present, the same play
 * capacity, each machine in one pair at most. Editing machines can make a pair impossible.
 */
internal fun validMachinePairs(
    pairs: List<Pair<String, String>>,
    machines: List<ManagementMachine>
): List<Pair<String, String>> {
    val machineByStableId = machines.mapNotNull { machine ->
        machine.stableId?.let { it to machine }
    }.toMap()
    val used = mutableSetOf<String>()
    return pairs.filter { (first, second) ->
        val firstMachine = machineByStableId[first]
        val secondMachine = machineByStableId[second]
        val valid = firstMachine != null && secondMachine != null && first != second &&
            first !in used && second !in used &&
            firstMachine.configuration.capacity == secondMachine.configuration.capacity
        if (valid) {
            used += first
            used += second
        }
        valid
    }
}

/** Only letters change. Groups, settings and pairs follow the machine's stable identity. */
internal fun List<ManagementMachine>.withoutMachine(target: ManagementMachine): List<ManagementMachine> {
    require(size > 1 && any { it.id == target.id && it.stableId == target.stableId })
    return sortedBy { it.id }.filterNot { it.id == target.id }.mapIndexed { index, machine ->
        machine.copy(id = MachineId.entries[index].name)
    }
}
