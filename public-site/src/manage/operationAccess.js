/** Only operations that require takeover use this check. Queue edits remain independent. */
export function takeoverReason(overview, capability, needsSettings = false) {
  if (!overview?.terminalPolicy?.supported || (needsSettings && !overview.terminalSettings?.supported)) return '当前现场终端不支持这项操作。'
  if (!capability) return '当前管理身份没有执行这项操作的权限。'
  if (!overview.terminalPolicy.managementAppBound) return '请先在“由管理端接管的设置”中点按“绑定并接管”。'
  if (!overview.terminalOnline) return '现场终端暂时离线。'
  return ''
}

export function reorderReason(capabilities, count) {
  if (!capabilities.queueReorder) return '当前管理身份没有调整等待顺序的权限。'
  return count < 2 ? '等待中的登记少于 2 份，不需要调整顺序。' : ''
}
