<script setup lang="ts">
// A Minecraft item icon from docs/public/icons (see scripts/copy-icons.mjs), e.g. <Mc i="emerald" />.
import { withBase } from 'vitepress'

defineProps<{ i: string }>()
</script>

<template>
  <img class="mc" :src="withBase(`/icons/${i}.png`)" alt="" aria-hidden="true" width="16" height="16" />
</template>
