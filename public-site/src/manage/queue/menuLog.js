// A registration's log rows for its menu, from the shared helper of the website and the phone
// (src/queue/menuLogRows.js: menuLogKind, menuLogRows, menuLogTime and the title fallback for the
// icon of entries written before 1.4.0, as the terminal's AUDIT_LOG_TITLE_OPERATIONS).
import { logEntryIconName, logTitleOperation, menuLogKind, menuLogRows, menuLogTime } from '../../queue/menuLogRows.js'
import { nestLogEvents } from '../../queue/queueSnapshot.js'
import { clock } from '../format.js'

export { logEntryIconName, logTitleOperation, menuLogKind, menuLogRows, menuLogTime }

/** A registration's log as its menu's rows: the outcomes go with their entry, as its log page lists them. */
export function registrationMenuLogRows(logs) {
  return menuLogRows(nestLogEvents(logs).map(({ event }) => ({
    title: event.title,
    clock: event.occurredAtMillis > 0 ? clock(event.occurredAtMillis) : '',
    icon: logEntryIconName(event),
    time: event.occurredAtMillis > 0 ? event.occurredAtMillis : null
  })))
}
