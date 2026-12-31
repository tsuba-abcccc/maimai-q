<script setup>
// 管理权限 (CapabilitiesPage of ManagementSettingsTab.kt): what the management token may do.
import { computed } from 'vue'
import FullPage from '../components/FullPage.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import DetailRow from '../components/DetailRow.vue'
import { open, state } from '../store.js'

const groups = computed(() => {
  const capabilities = state.overview.capabilities
  const { terminalPolicy, terminalSettings } = state.overview
  const permission = allowed => allowed ? '允许' : '不可用'
  function controlled(allowed, needsSettings = true) {
    if (!allowed || !terminalPolicy.supported || (needsSettings && !terminalSettings.supported)) return '不可用'
    return terminalPolicy.managementAppBound ? '允许' : '需接管'
  }
  return [
    ['排队操作', [
      ['查看完整队列', permission(capabilities.queueReadAll)],
      ['编辑所有登记', permission(capabilities.queueEditAll)],
      ['调整等待顺序', permission(capabilities.queueReorder)],
      ['批量创建临时登记', permission(capabilities.batchTemporaryRegistrations)],
      ['单人游玩允许后方的登记越过', permission(capabilities.allowsPassingEdit)],
      ['固定组合允许后方的登记越过', permission(capabilities.fixedPairPassingEdit)]
    ]],
    ['登记排队', [
      ['开启或关闭登记排队', controlled(capabilities.registrationControl)],
      ['修改营业时间', controlled(capabilities.businessHoursEdit)],
      ['修改共同游玩预览', controlled(capabilities.commonPlayPreviewEdit)]
    ]],
    ['机台', [
      ['停止或恢复使用机台', controlled(capabilities.machineStatusEdit)],
      ['修改机台和机台分组', controlled(capabilities.machineConfigurationEdit)],
      ['修改一对机台', controlled(capabilities.pairedMachineQueueEdit)]
    ]],
    ['玩家资料', [
      ['查看私有玩家资料', permission(capabilities.profileReadPrivate)],
      ['创建玩家资料', permission(capabilities.profileCreate)],
      ['编辑所有玩家资料', permission(capabilities.profileEditAll)],
      ['修改 QQ 号', permission(capabilities.profileQqEdit)],
      ['删除玩家资料', controlled(capabilities.profileDelete, false)]
    ]],
    ['账户与登录', [
      ['修改玩家密码', permission(capabilities.profileResetPassword)],
      ['在所有设备上退出登录', permission(capabilities.playerAccountSignOut)],
      ['解除玩家账户绑定', permission(capabilities.playerAccountUnbind)]
    ]],
    ['现场终端', [
      ['修改由管理端接管的设置', permission(capabilities.terminalPolicyEdit)],
      ['修改机厅与终端名称', permission(capabilities.venueNamesEdit)],
      ['修改界面大小', permission(capabilities.terminalSizeEdit)],
      ['让现场终端检查更新', permission(capabilities.terminalUpdateCheck)],
      ['查看等待执行的操作', permission(capabilities.commandQueue)]
    ]],
    ['操作日志', [
      ['查看操作日志', permission(capabilities.auditRead)],
      ['回溯排队状态', permission(capabilities.queueRollback)]
    ]]
  ]
})
</script>

<template>
  <FullPage title="管理权限">
    <RowGroup v-if="state.overview.terminalPolicy.supported" :top="14">
      <DetailRow label="由管理端接管的设置" :value="state.overview.terminalPolicy.managementAppBound ? '已接管' : '未接管'"
        @click="open({ kind: 'settings', section: 'policy' })" />
    </RowGroup>
    <template v-for="[title, entries] in groups" :key="title">
      <SectionLabel :text="title" />
      <RowGroup>
        <div v-for="[label, status] in entries" :key="label" class="s-capability">
          <span class="s-capability-label">{{ label }}</span>
          <span :class="status === '允许' ? 's-capability-on' : 's-capability-off'">{{ status }}</span>
        </div>
      </RowGroup>
    </template>
  </FullPage>
</template>

<style scoped>
.s-capability { display: flex; align-items: center; min-height: 52px; gap: 12px; padding: 0 14px; font-size: 12.9px; }
.s-capability-label { flex: 1; padding: 8px 0; text-wrap: balance; color: var(--text); }
.s-capability-on { color: var(--online); }
.s-capability-off { color: var(--text3); }
</style>
