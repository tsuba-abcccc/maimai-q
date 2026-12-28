<script setup>
// 管理权限 (CapabilitiesPage of ManagementSettingsTab.kt): what the management token may do.
import { computed } from 'vue'
import FullPage from '../components/FullPage.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import { state } from '../store.js'

const groups = computed(() => {
  const capabilities = state.overview.capabilities
  return [
    ['登记排队', [
      ['查看完整队列', capabilities.queueReadAll],
      ['编辑所有登记', capabilities.queueEditAll],
      ['调整等待顺序', capabilities.queueReorder],
      ['开启或关闭登记排队', capabilities.registrationControl],
      ['修改营业时间', capabilities.businessHoursEdit],
      ['修改共同游玩预览', capabilities.commonPlayPreviewEdit]
    ]],
    ['机台', [
      ['停止或恢复使用机台', capabilities.machineStatusEdit],
      ['修改机台和机台分组', capabilities.machineConfigurationEdit],
      ['修改一对机台', capabilities.pairedMachineQueueEdit]
    ]],
    ['玩家资料', [
      ['查看私有玩家资料', capabilities.profileReadPrivate],
      ['编辑所有玩家资料', capabilities.profileEditAll],
      ['删除玩家资料', capabilities.profileDelete],
      ['修改玩家密码', capabilities.profileResetPassword]
    ]],
    ['设置与操作日志', [
      ['修改由管理端接管的设置', capabilities.terminalPolicyEdit],
      ['查看操作日志', capabilities.auditRead]
    ]]
  ]
})
</script>

<template>
  <FullPage title="管理权限">
    <template v-for="[title, entries] in groups" :key="title">
      <SectionLabel :text="title" />
      <RowGroup>
        <div v-for="[label, on] in entries" :key="label" class="s-capability">
          <span class="s-capability-label">{{ label }}</span>
          <span :class="on ? 's-capability-on' : 's-capability-off'">{{ on ? '已开启' : '已关闭' }}</span>
        </div>
      </RowGroup>
    </template>
  </FullPage>
</template>

<style scoped>
.s-capability { display: flex; align-items: center; min-height: 52px; padding: 0 14px; font-size: 12.9px; }
.s-capability-label { flex: 1; color: var(--text); }
.s-capability-on { color: var(--online); }
.s-capability-off { color: var(--text3); }
</style>
