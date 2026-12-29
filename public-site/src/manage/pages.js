// The tabs and the pages over them. A page is { kind, … } in state.pages (store.open); its
// component gets it as the `page` prop.
//
// Pages: { kind: 'reorder', machineId }, { kind: 'createRegistration' }, { kind: 'batchCreate' },
// { kind: 'commands' },
// { kind: 'profile', profileId }, { kind: 'profileField', profileId, field },
// { kind: 'createProfile' }, { kind: 'settings', section, itemId },
// { kind: 'install' }, { kind: 'notifications' }.
import VenuePage from './VenuePage.vue'
import QueueTab from './queue/QueueTab.vue'
import ProfilesTab from './profiles/ProfilesTab.vue'
import LogsTab from './logs/LogsTab.vue'
import SettingsTab from './settings/SettingsTab.vue'
import ReorderPage from './queue/ReorderPage.vue'
import CreateRegistrationPage from './queue/CreateRegistrationPage.vue'
import BatchCreatePage from './queue/BatchCreatePage.vue'
import CommandsPage from './commands/CommandsPage.vue'
import ProfilePage from './profiles/ProfilePage.vue'
import ProfileFieldPage from './profiles/ProfileFieldPage.vue'
import CreateProfilePage from './profiles/CreateProfilePage.vue'
import SettingsSectionPage from './settings/SettingsSectionPage.vue'
import InstallPage from './settings/InstallPage.vue'
import NotificationsPage from './settings/NotificationsPage.vue'

/** The four tabs (ManagementShell: 排队状态, 玩家资料库, 操作日志, 设置). */
export const TABS = [
  { label: '排队状态', icon: 'queue-tab', component: QueueTab },
  { label: '玩家资料库', icon: 'profile-library', component: ProfilesTab },
  { label: '操作日志', icon: 'log', component: LogsTab },
  { label: '设置', icon: 'settings-tab', component: SettingsTab }
]

export const PAGES = {
  choose: VenuePage, venues: VenuePage, venue: VenuePage, newVenue: VenuePage,
  editVenue: VenuePage, instance: VenuePage, venueUsage: VenuePage,
  reorder: ReorderPage,
  createRegistration: CreateRegistrationPage,
  batchCreate: BatchCreatePage,
  commands: CommandsPage,
  profile: ProfilePage,
  profileField: ProfileFieldPage,
  createProfile: CreateProfilePage,
  settings: SettingsSectionPage,
  install: InstallPage,
  notifications: NotificationsPage
}
