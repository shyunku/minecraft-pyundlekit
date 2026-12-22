<script setup lang="ts">
// A recipe slot on the item pages that takes several items (any wood planks) and shows them in turn.
// scripts/make-dex.mjs writes these; slots with a single item are plain HTML.
import { computed } from 'vue'
import { held, useTick } from './dexTick'

const props = defineProps<{ cls?: string; o: [number, number, string, string][] }>()
const tick = useTick()
const now = computed(() => props.o[tick.value % props.o.length])
</script>

<template>
  <span class="slot" :class="cls" @mouseenter="held = true" @mouseleave="held = false">
    <a :href="now[3]" :aria-label="now[2]"><i class="it" :style="{ '--x': now[0], '--y': now[1] }"></i></a>
    <slot />
    <span class="t">{{ now[2] }}</span>
  </span>
</template>
