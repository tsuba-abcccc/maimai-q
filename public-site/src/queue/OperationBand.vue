<script setup>
// The grey band of the terminal's menus, folded item by item (maintainer 2026-12-22: “把每一个灰色
// 下沉的标题作为一项缩起来”): folded, a rounded box inside the margins with one row per “……时” and
// the icon of the operation inside; opening one widens the box to the edges of the dialog (or
// page), in one movement, with that item's sentence and button. One is open at a time.
//
// items: operationBandItems() of operationDialogs.js. `action` (event) for a usable button; `gated`
// for a grey one that waits for the scan on site ([scanGated]); any other grey button has its
// reason as the item's sentence. An item without a button has a grey title: its sentence says where
// the operation is done.
import { ChevronDown } from '@lucide/vue'
import { computed, ref } from 'vue'
import OperationIcon from './OperationIcon.vue'

const props = defineProps({
  items: { type: Array, required: true },
  scanGated: { type: Boolean, default: false }
})
const emit = defineEmits(['action', 'gated'])

const openTitle = ref(null)
const shownOpen = computed(() => (props.items.some((item) => item.title === openTitle.value) ? openTitle.value : null))
function toggle(title) {
  openTitle.value = shownOpen.value === title ? null : title
}
function tap(button) {
  if (button.enabled) emit('action', button.event)
  else if (props.scanGated) emit('gated')
}
</script>

<template>
  <div v-if="items.length" class="q-band" :class="{ 'is-open': shownOpen }">
    <div v-for="item in items" :key="item.title" class="q-band-item" :class="{ 'is-open': shownOpen === item.title, 'is-told': !item.button }">
      <button class="q-band-head" type="button" :aria-expanded="shownOpen === item.title ? 'true' : 'false'" @click="toggle(item.title)">
        <OperationIcon v-if="item.icon" :name="item.icon" :size="18" />
        <span>{{ item.title }}</span>
        <ChevronDown class="q-band-chev" :size="22" aria-hidden="true" />
      </button>
      <div class="q-band-body" :inert="shownOpen === item.title ? null : ''"><div>
        <p>{{ item.description }}</p>
        <button v-if="item.button" class="q-band-act" :class="{ 'is-primary': item.button.primary, 'is-off': !item.button.enabled }" type="button"
          :aria-disabled="item.button.enabled ? 'false' : 'true'" :disabled="!item.button.enabled && !scanGated" @click="tap(item.button)">
          <OperationIcon :name="item.button.icon" :size="18" />{{ item.button.text }}
        </button>
        <p v-if="item.additionalDescription" class="q-band-additional">{{ item.additionalDescription }}</p>
        <button v-if="item.textAction" class="q-band-text" :class="{ 'is-off': !item.textAction.enabled }" type="button"
          :aria-disabled="item.textAction.enabled ? 'false' : 'true'" :disabled="!item.textAction.enabled && !scanGated" @click="tap(item.textAction)">
          <OperationIcon :name="item.textAction.icon" :size="15" />{{ item.textAction.text }}
        </button>
      </div></div>
    </div>
  </div>
</template>
