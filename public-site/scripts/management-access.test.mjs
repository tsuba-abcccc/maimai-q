import test from 'node:test'
import assert from 'node:assert/strict'
import { validMachinePairs, withoutMachine } from '../src/manage/settings/settingsDraft.js'
import { takeoverReason, reorderReason } from '../src/manage/operationAccess.js'

test('换序与编辑登记分别授权，按登记份数判断', () => {
  assert.equal(reorderReason({ queueEditAll: false, queueReorder: true }, 2), '')
  assert.match(reorderReason({ queueEditAll: true, queueReorder: false }, 2), /权限/)
  assert.match(reorderReason({ queueReorder: true }, 1), /少于 2 份/)
})

test('机台控制需要终端设置支持，删除资料只需接管支持，两者均须已接管、授权和在线', () => {
  const state = { terminalPolicy: { supported: true, managementAppBound: false },
    terminalSettings: { supported: true }, terminalOnline: true }
  for (const needsSettings of [false, true]) {
    state.terminalPolicy.managementAppBound = false
    assert.match(takeoverReason(state, true, needsSettings), /绑定并接管/)
    state.terminalPolicy.managementAppBound = true
    assert.match(takeoverReason(state, false, needsSettings), /权限/)
    assert.equal(takeoverReason(state, true, needsSettings), '')
    state.terminalOnline = false
    assert.match(takeoverReason(state, true, needsSettings), /离线/)
    state.terminalOnline = true
  }
  state.terminalSettings.supported = false
  assert.match(takeoverReason(state, true, true), /不支持/)
  assert.equal(takeoverReason(state, true), '')
  state.terminalPolicy.supported = false
  assert.match(takeoverReason(state, true), /不支持/)
})

test('接管后删除中间机台，只重排编号，保留其余机台的身份、分组和配对', () => {
  const [a, b, c] = ['A', 'B', 'C'].map(id => ({
    id, stableId: id.toLowerCase(), groupId: id, configuration: { capacity: 2 }
  }))
  const kept = withoutMachine([a, b, c], b)
  assert.deepEqual(kept, [a, { ...c, id: 'B' }])
  assert.deepEqual(validMachinePairs([['a', 'c']], kept), [['a', 'c']])
  assert.deepEqual(validMachinePairs([['b', 'c']], kept), [])
  assert.throws(() => withoutMachine(kept, b))
  assert.throws(() => withoutMachine([a], a))
})
