<script setup>
// 营业时间 (BusinessHoursPage of ManagementSettingsTab.kt): saved on its own; the times are picked
// with the browser's own time picker, as the app uses the system's.
import DotText from '../../queue/DotText.vue'
import { computed, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SwitchRow from '../components/SwitchRow.vue'
import { DAYS_OF_WEEK } from '../model.js'
import { canOperate, isPending, state } from '../store.js'
import BusinessTimeInput from './BusinessTimeInput.vue'
import SettingsLockNotice from './SettingsLockNotice.vue'
import {
  SETTINGS_PENDING_KEY, copyOf, formatBusinessTime, normalizedBusinessHours, rememberPageCloser, rememberSettingsBase,
  sameValue, settingsAccess, submitSettingsPart, weekdayName
} from './settingsTab.js'

const overview = computed(() => state.overview)
const access = computed(() => settingsAccess(overview.value))
const editable = computed(() => access.value.can(access.value.capabilities.businessHoursEdit) && canOperate())
const pending = computed(() => isPending(SETTINGS_PENDING_KEY))
const hours = ref(copyOf(overview.value.terminalSettings.businessHours))
const base = rememberSettingsBase(
  (from) => !sameValue(normalizedBusinessHours(from.terminalSettings.businessHours), normalizedBusinessHours(hours.value)),
  (latest) => { hours.value = copyOf(latest.terminalSettings.businessHours) }
)
const saved = computed(() => base.value.terminalSettings.businessHours)
const close = rememberPageCloser()

function hoursFor(day) {
  return hours.value.useWeeklySchedule ? (hours.value.weeklyHours[day] || hours.value.defaultHours) : hours.value.defaultHours
}

function setDefault(change) {
  hours.value = { ...hours.value, defaultHours: { ...hours.value.defaultHours, ...change } }
}

function setDay(day, change) {
  hours.value = { ...hours.value, weeklyHours: { ...hours.value.weeklyHours, [day]: { ...hoursFor(day), ...change } } }
}

function save() {
  const sent = copyOf(hours.value)
  submitSettingsPart(
    { operation: '保存营业时间', subject: overview.value.venueName, success: '营业时间已更新。' },
    '管理端更新营业时间',
    (draft) => ({ ...draft, businessHours: sent }),
    { onDone: close, basedOn: base.value }
  )
}
</script>

<template>
  <FullPage title="营业时间">
    <SettingsLockNotice :access="access" :capability="access.capabilities.businessHoursEdit" />
    <RowGroup :top="14">
      <SwitchRow title="设置营业时间" :checked="hours.enabled" :enabled="editable"
        :description="hours.enabled
          ? '闭店后停止接收新登记。所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。开店时不会自动开启登记排队。'
          : '不开启时，登记排队不会受到营业时间影响。'"
        @change="hours = { ...hours, enabled: $event }" />
    </RowGroup>
    <template v-if="hours.enabled">
      <SectionLabel text="默认营业时间" />
      <RowGroup>
        <div v-for="[label, key] in [['开店', 'openingMinutes'], ['闭店', 'closingMinutes']]" :key="key" class="m-detail-row s-time-row">
          <span class="m-detail-row-label">{{ label }}</span>
          <span class="m-detail-row-value"><DotText :text="formatBusinessTime(hours.defaultHours[key])" /></span>
          <Icon class="m-chevron" name="chevron" :size="14" />
          <BusinessTimeInput :minutes="hours.defaultHours[key]" :enabled="editable" :label="label"
            @picked="setDefault({ [key]: $event })" />
        </div>
      </RowGroup>
      <FieldHelp text="闭店时间早于开店时间时，按次日闭店计算；两者相同时按全天营业计算。" />
      <RowGroup :top="14">
        <SwitchRow title="按星期分别设置" :checked="hours.useWeeklySchedule"
          :enabled="editable" @change="hours = { ...hours, useWeeklySchedule: $event }" />
      </RowGroup>
      <RowGroup v-if="hours.useWeeklySchedule">
        <div v-for="day in DAYS_OF_WEEK" :key="day" class="s-day">
          <span class="s-day-name">{{ weekdayName(day) }}</span>
          <span v-for="[label, key] in [['开店', 'openingMinutes'], ['闭店', 'closingMinutes']]" :key="key" class="s-chip"
            :class="{ 'is-off': !editable }">
            {{ label }} {{ formatBusinessTime(hoursFor(day)[key]) }}
            <BusinessTimeInput :minutes="hoursFor(day)[key]" :enabled="editable" :label="`${weekdayName(day)} ${label}`"
              @picked="setDay(day, { [key]: $event })" />
          </span>
        </div>
      </RowGroup>
    </template>
    <template #bottom>
      <BarButton text="保存" :enabled="editable && !pending && !sameValue(normalizedBusinessHours(hours), normalizedBusinessHours(saved))"
        @click="save" />
    </template>
  </FullPage>
</template>

<style scoped>
.s-time-row { position: relative; }
.s-day { display: flex; align-items: center; min-height: 52px; padding: 0 6px 0 14px; }
.s-day-name { flex: 1; font-size: 12.9px; color: var(--text); }
.s-chip {
  position: relative; display: inline-flex; align-items: center; justify-content: center; min-height: 44px; padding: 0 8px;
  border-radius: 10px; overflow: hidden; font-size: 12.9px; color: var(--blue); white-space: nowrap;
}
.s-chip.is-off { color: var(--text3); }
</style>
