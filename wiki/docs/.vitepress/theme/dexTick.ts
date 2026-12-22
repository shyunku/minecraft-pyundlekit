// One clock for every slot of the item pages that takes several items, so that a recipe's dye and its result
// always change together. It stands still while the mouse is on a slot, so that the item under it can be clicked.
import { onMounted, onUnmounted, ref } from 'vue'

export const tick = ref(0)
export const held = ref(false)
let users = 0
let timer: ReturnType<typeof setInterval> | undefined

export function useTick() {
  onMounted(() => {
    if (users++ === 0) timer = setInterval(() => held.value || tick.value++, 1000)
  })
  onUnmounted(() => {
    if (--users === 0) clearInterval(timer)
    held.value = false
  })
  return tick
}
