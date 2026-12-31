<script setup>
// The grey band of a menu, folded per cell (MenuBand(foldable = true); maintainer 2026-12-22:
// “把每一个灰色下沉的标题作为一项缩起来，有几项就缩几项”): each “……时” cell shows only its title,
// the operation's icon before it and ˅ after it. Folded, the titles are one rounded grey list
// inside the margins; opening one grows the list into the band across the menu in one movement,
// with that cell's sentence and button. One cell is open at a time; tapping it again folds it.
// cells: [{ title, hideTitleIcon, description, button: { text, icon, kind: 'danger' | 'primary' | 'disabled',
// reason }, additionalDescription, additionalButtons, textAction: same or null }]. 'action' (cell, button) for a usable button,
// 'disabled' (button) for a grey one.
import { computed } from 'vue'
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({
  cells: { type: Array, required: true },
  /** The title of the open cell, kept by the sheet so that it stays open on the way back (v-model:open). */
  open: { type: String, default: null }
})
const emit = defineEmits(['update:open', 'action', 'disabled'])

// A cell that is no longer offered is no longer open.
const openTitle = computed(() => (props.cells.some((cell) => cell.title === props.open) ? props.open : null))

function toggle(cell) {
  emit('update:open', cell.title === openTitle.value ? null : cell.title)
}

function press(cell, button) {
  if (button.kind === 'disabled') emit('disabled', button)
  else emit('action', cell, button)
}
</script>

<template>
  <div v-if="cells.length" class="m-band" :class="{ 'is-open': openTitle }">
    <div v-for="cell in cells" :key="cell.title" class="m-band-cell" :class="{ 'is-open': cell.title === openTitle }">
      <button type="button" class="m-band-title" :aria-expanded="cell.title === openTitle ? 'true' : 'false'" @click="toggle(cell)">
        <Icon v-if="!cell.hideTitleIcon && cell.button?.icon" :name="cell.button.icon" :size="15.48" />
        <span><DotText :text="cell.title" /></span>
        <Icon name="chevron-down" :size="20.64" class="m-band-arrow" />
      </button>
      <div class="m-band-body" :class="{ 'is-told': !cell.button }">
        <div>
          <div class="m-band-inner" :class="{ 'has-text-action': cell.textAction }">
            <p class="m-band-text"><DotText :text="cell.description" /></p>
            <button v-if="cell.button" type="button" class="m-bar-button"
              :class="{ 'is-secondary is-danger': cell.button.kind === 'danger', 'is-off': cell.button.kind === 'disabled' }"
              :aria-disabled="cell.button.kind === 'disabled' ? 'true' : null" @click="press(cell, cell.button)">
              <Icon v-if="cell.button.icon" :name="cell.button.icon" :size="18" /><DotText :text="cell.button.text" />
            </button>
            <p v-if="cell.additionalDescription" class="m-band-text m-band-additional"><DotText :text="cell.additionalDescription" /></p>
            <button v-for="button in cell.additionalButtons || []" :key="button.text" type="button" class="m-bar-button"
              :class="{ 'is-secondary is-danger': button.kind === 'danger', 'is-off': button.kind === 'disabled' }"
              :aria-disabled="button.kind === 'disabled' ? 'true' : null" @click="press(cell, button)">
              <Icon v-if="button.icon" :name="button.icon" :size="18" /><DotText :text="button.text" />
            </button>
            <button v-if="cell.textAction" type="button" class="m-band-text-action" :class="{ 'is-off': cell.textAction.kind === 'disabled' }"
              :aria-disabled="cell.textAction.kind === 'disabled' ? 'true' : null" @click="press(cell, cell.textAction)">
              <Icon v-if="cell.textAction.icon" :name="cell.textAction.icon" :size="12.9" />{{ cell.textAction.text }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
