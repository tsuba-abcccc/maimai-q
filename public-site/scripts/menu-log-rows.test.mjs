import assert from 'node:assert/strict'
import test from 'node:test'
import { logEntryIconName, logTitleOperation, menuLogAgo, menuLogKind, menuLogRows, menuLogTime } from '../src/queue/menuLogRows.js'

const item = (title) => ({ title, clock: '08:00', icon: null, time: null })

test('the kinds of entries a menu shows', () => {
  assert.equal(menuLogKind('线上加入排队'), 'JOIN')
  assert.equal(menuLogKind('仅结束本轮'), 'END')
  assert.equal(menuLogKind('转至 右侧·机台 B'), 'IMPORTANT')
  assert.equal(menuLogKind('更改游玩偏好'), 'HIDDEN')
})

test('four rows at most, join last, dashed above hidden entries', () => {
  const rows = menuLogRows(['结束本轮', '更改游玩偏好', '签到', '调整等待顺序', '撤回至等待顺序', '组成固定组合', '加入排队'].map(item))
  assert.deepEqual(rows.map((row) => row.item.title), ['结束本轮', '签到', '调整等待顺序', '加入排队'])
  assert.deepEqual(rows.map((row) => row.gapAbove), [false, true, false, true])
})

test('the newest entry stands in when none of the kinds is there', () => {
  assert.deepEqual(menuLogRows(['更改游玩偏好', '暂缓一次'].map(item)).map((row) => row.item.title), ['更改游玩偏好'])
  assert.deepEqual(menuLogRows([]), [])
})

test('how long ago, within half an hour only', () => {
  assert.equal(menuLogAgo(1000, 30_000), '刚刚')
  assert.equal(menuLogAgo(0, 5 * 60_000), '5 分钟前')
  assert.equal(menuLogAgo(0, 31 * 60_000), '')
  assert.equal(menuLogAgo(null, 0), '')
  // One time only: how long ago while it is recent, the clock time after that.
  assert.equal(menuLogTime({ clock: '13:05', time: 0 }, 5 * 60_000), '5 分钟前')
  assert.equal(menuLogTime({ clock: '13:05', time: 0 }, 31 * 60_000), '13:05')
  assert.equal(menuLogTime({ clock: '13:05', time: null }, 0), '13:05')
})

test('an old entry names its operation by its title', () => {
  assert.equal(logTitleOperation('左侧·机台 A：结束本轮'), 'END_ROUND')
  assert.equal(logTitleOperation('转至 左侧·机台 A'), 'TRANSFER')
  assert.equal(logTitleOperation('取消暂时离开'), 'POSTPONE')
  assert.equal(logTitleOperation('记录未到场（第 1 次）'), 'NO_SHOW')
  assert.equal(logTitleOperation('更改固定组合'), 'FORM_PAIR')
  // An operation without an icon of its own falls back to the title too.
  assert.equal(logEntryIconName({ operation: 'OTHER', title: '更改固定组合' }), 'form-pair')
  assert.equal(logEntryIconName({ operation: 'OTHER', title: '修改登记昵称' }), null)
})
