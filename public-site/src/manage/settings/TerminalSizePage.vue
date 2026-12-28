<script setup>
// 界面大小 (ManagementTerminalSizePage): the selector of the terminal's 应用详情
// (AppDetailSizeSelector), one cell a level, saved as a command the terminal carries out.
import { computed, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, isPending, state, track } from '../store.js'
import { rememberPageCloser } from './settingsTab.js'
import { SIZE_KEY, sizeLevelLabel, sizeLevels, terminalSubject } from './settingsTerminal.js'

const overview = computed(() => state.overview)
const levels = computed(() => sizeLevels(overview.value.terminalStatus))
const saved = computed(() => {
  const level = overview.value.terminalStatus?.sizeLevel
  return level != null && levels.value.includes(level) ? level : null
})
const level = ref(saved.value)
const pending = computed(() => isPending(SIZE_KEY))
// Changing the size needs a terminal that carries it out (TERMINAL_SIZE_EDIT; 功能审查后的调整).
const terminalUpdated = computed(() => overview.value.capabilities?.terminalSizeEdit === true)
const close = rememberPageCloser()

function save() {
  const chosen = level.value
  if (chosen == null) return
  track({ operation: '保存界面大小', subject: terminalSubject(overview.value), success: '界面大小已修改。' }, [SIZE_KEY], close,
    () => api.setTerminalSize(chosen))
}
</script>

<template>
  <FullPage title="界面大小">
    <div class="s-sizes" role="radiogroup" aria-label="界面大小">
      <button v-for="index in levels" :key="index" type="button" class="s-size"
        :class="{ 'is-on': index === level }" role="radio" :aria-checked="index === level ? 'true' : 'false'"
        :disabled="index === level || pending || !terminalUpdated || !canOperate()" @click="level = index">{{ sizeLevelLabel(index) }}</button>
    </div>
    <FieldHelp v-if="!terminalUpdated" :text="TERMINAL_NOT_UPDATED" error />
    <template #bottom>
      <BarButton text="保存" :enabled="!pending && level != null && level !== saved && terminalUpdated && canOperate()" @click="save" />
    </template>
  </FullPage>
</template>

<style scoped>
.s-sizes { display: flex; height: 48px; margin-top: 16px; padding: 3px; border-radius: 12px; background: var(--disabled); }
.s-size {
  flex: 1; min-width: 0; height: 100%; border-radius: 10px; display: flex; align-items: center; justify-content: center;
  font-size: 12.04px; color: var(--text2); white-space: nowrap; overflow: hidden; text-align: center;
}
.s-size.is-on { background: var(--card); color: var(--text); font-weight: 600; }
.s-size:disabled { cursor: default; }
</style>
