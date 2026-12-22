<script setup lang="ts">
// A recipe drawn like the game's crafting screens (#58), from the server's own recipes
// (docs/.vitepress/data/recipes.json, see scripts/copy-recipes.mjs), e.g. <Recipe id="adamantite_ingot" />.
// A slot that takes several items (any wood planks) cycles through them. Hovering a slot shows the item name.
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { withBase } from 'vitepress'
import recipes from '../data/recipes.json'
import names from '../data/mc-names.json'

const props = defineProps<{ id: string }>()

type Ref = string | string[]
interface RecipeData {
  type: string
  pattern?: string[]
  key?: Record<string, Ref>
  ingredients?: Ref[]
  input?: Ref
  template?: Ref
  base?: Ref
  addition?: Ref
  cookTime?: number
  result: { item: string; count: number }
}

const recipe = computed(() => (recipes as { recipes: Record<string, RecipeData> }).recipes[props.id])

const tick = ref(0)
let timer: ReturnType<typeof setInterval> | undefined
onMounted(() => {
  timer = setInterval(() => tick.value++, 1000)
})
onUnmounted(() => clearInterval(timer))

function pick(r: Ref | undefined | null): string | null {
  if (!r) return null
  if (Array.isArray(r)) return r.length ? r[tick.value % r.length] : null
  return r
}

function nameOf(ref: string | null) {
  return ref ? ((names as Record<string, string>)[ref] ?? ref) : ''
}

function src(ref: string) {
  const [ns, id] = ref.split(':')
  return withBase(`/mc/${ns}/${id}.png`)
}

const broken = ref<Record<string, boolean>>({})

// The 3x3 grid: a shaped pattern is centred; shapeless items fill from the top left.
const grid = computed<(Ref | null)[]>(() => {
  const r = recipe.value
  const cells: (Ref | null)[] = Array(9).fill(null)
  if (!r) return cells
  if (r.type === 'crafting_shaped' && r.pattern && r.key) {
    const h = r.pattern.length
    const w = Math.max(...r.pattern.map((row) => row.length))
    const top = Math.floor((3 - h) / 2)
    const left = Math.floor((3 - w) / 2)
    r.pattern.forEach((row, y) =>
      [...row].forEach((c, x) => {
        if (c !== ' ' && r.key![c]) cells[(top + y) * 3 + left + x] = r.key![c]
      }),
    )
  } else if (r.ingredients) {
    r.ingredients.forEach((ing, i) => {
      if (i < 9) cells[i] = ing
    })
  }
  return cells
})

const station = computed(() => {
  switch (recipe.value?.type) {
    case 'crafting_shaped':
    case 'crafting_shapeless':
      return '작업대'
    case 'smelting':
      return '화로'
    case 'blasting':
      return '용광로'
    case 'smoking':
      return '훈연기'
    case 'campfire':
      return '모닥불'
    case 'smithing':
      return '대장장이 작업대'
    default:
      return ''
  }
})

const kind = computed(() => {
  const t = recipe.value?.type ?? ''
  if (t.startsWith('crafting')) return 'crafting'
  if (t === 'smithing') return 'smithing'
  return 'cooking'
})

const seconds = computed(() => {
  // since 26.3 smokers and blast furnaces cook at double speed: their recipes hold the furnace time
  const fast = ['smoking', 'blasting'].includes(recipe.value?.type ?? '')
  const t = (recipe.value?.cookTime ?? 0) / (fast ? 2 : 1)
  return t ? `${Math.round((t / 20) * 10) / 10}초` : ''
})
</script>

<template>
  <figure v-if="recipe" class="mc-recipe" :class="kind">
    <div class="panel">
      <div v-if="kind === 'crafting'" class="grid">
        <span v-for="(cell, i) in grid" :key="i" class="slot">
          <template v-if="pick(cell)">
            <img v-if="!broken[pick(cell)!]" :src="src(pick(cell)!)" alt="" @error="broken[pick(cell)!] = true" />
            <span v-else class="word">{{ nameOf(pick(cell)) }}</span>
            <span class="tip">{{ nameOf(pick(cell)) }}</span>
          </template>
        </span>
      </div>

      <div v-else-if="kind === 'cooking'" class="cook">
        <span class="slot">
          <img v-if="!broken[pick(recipe.input)!]" :src="src(pick(recipe.input)!)" alt="" @error="broken[pick(recipe.input)!] = true" />
          <span v-else class="word">{{ nameOf(pick(recipe.input)) }}</span>
          <span class="tip">{{ nameOf(pick(recipe.input)) }}</span>
        </span>
        <img v-if="!broken.flame" class="flame" :src="withBase('/mc/gui/flame.png')" alt="" @error="broken.flame = true" />
        <span v-else class="flame drawn" aria-hidden="true"></span>
        <span class="slot fuel">
          <img v-if="!broken['minecraft:coal'] && recipe.type !== 'campfire'" :src="src('minecraft:coal')" alt="" @error="broken['minecraft:coal'] = true" />
          <span class="tip">연료</span>
        </span>
      </div>

      <div v-else class="smith">
        <span v-for="part in [recipe.template, recipe.base, recipe.addition]" :key="String(part)" class="slot">
          <template v-if="pick(part)">
            <img v-if="!broken[pick(part)!]" :src="src(pick(part)!)" alt="" @error="broken[pick(part)!] = true" />
            <span v-else class="word">{{ nameOf(pick(part)) }}</span>
            <span class="tip">{{ nameOf(pick(part)) }}</span>
          </template>
        </span>
      </div>

      <span class="arrow" aria-hidden="true"></span>

      <span class="slot result">
        <img v-if="!broken[recipe.result.item]" :src="src(recipe.result.item)" alt="" @error="broken[recipe.result.item] = true" />
        <span v-else class="word">{{ nameOf(recipe.result.item) }}</span>
        <template v-if="recipe.result.count > 1">
          <img v-if="!broken.count" class="count" :src="withBase(`/mc/count/${recipe.result.count}.png`)" :style="{ width: `${String(recipe.result.count).length * 12}px` }" alt="" @error="broken.count = true" />
          <span v-else class="count">{{ recipe.result.count }}</span>
        </template>
        <span class="tip">{{ nameOf(recipe.result.item) }}</span>
      </span>
    </div>
    <figcaption>
      {{ [station, seconds, nameOf(recipe.result.item) + (recipe.result.count > 1 ? ` ${recipe.result.count}개` : '')].filter(Boolean).join(' · ') }}
    </figcaption>
  </figure>
  <span v-else class="mc-recipe-missing">조합법 없음: {{ id }}</span>
</template>

<style scoped>
.mc-recipe {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  margin: 8px 12px 8px 0;
  vertical-align: top;
}
.panel {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 12px;
  background: #c6c6c6;
  border: 2px solid;
  border-color: #fff #555 #555 #fff;
  box-shadow: 0 0 0 2px #000;
  border-radius: 3px;
}
.grid {
  display: grid;
  grid-template-columns: repeat(3, 36px);
  grid-auto-rows: 36px;
}
.cook {
  display: grid;
  grid-template-rows: repeat(3, 36px);
  place-items: center;
}
.smith {
  display: flex;
}
.slot {
  position: relative;
  width: 36px;
  height: 36px;
  box-sizing: border-box;
  background: #8b8b8b;
  border: 2px solid;
  border-color: #373737 #fff #fff #373737;
  display: flex;
  align-items: center;
  justify-content: center;
}
/* the smithing table's result slot is as small as the others */
.mc-recipe:not(.smithing) .slot.result {
  width: 52px;
  height: 52px;
}
/* undo the frame .vp-doc img gives to screenshots */
.panel img {
  max-width: none;
  margin: 0;
  border: 0;
  border-radius: 0;
  image-rendering: pixelated;
}
.slot img {
  width: 32px;
  height: 32px;
}
.slot .word {
  font-size: 9px;
  line-height: 1.1;
  text-align: center;
  color: #222;
  word-break: keep-all;
  overflow: hidden;
}
/* like the game: the count's shadow ends one game pixel outside the 16x16 item */
.slot .count {
  position: absolute;
  right: 6px;
  bottom: 6px;
}
.smithing .slot .count {
  right: -2px;
  bottom: -2px;
}
.slot img.count {
  height: 16px;
}
.slot span.count {
  font-weight: 700;
  font-size: 14px;
  line-height: 1;
  color: #fff;
  text-shadow: 2px 2px 0 #3f3f3f;
}
/* the arrow of the game's crafting screens, in steps of one game pixel (2px) */
.arrow {
  width: 44px;
  height: 30px;
  flex: none;
  background: #8b8b8b;
  clip-path: polygon(0 12px, 28px 12px, 28px 0, 30px 0, 30px 2px, 32px 2px, 32px 4px, 34px 4px, 34px 6px, 36px 6px, 36px 8px, 38px 8px, 38px 10px, 40px 10px, 40px 12px, 42px 12px, 42px 14px, 44px 14px, 44px 16px, 42px 16px, 42px 18px, 40px 18px, 40px 20px, 38px 20px, 38px 22px, 36px 22px, 36px 24px, 34px 24px, 34px 26px, 32px 26px, 32px 28px, 30px 28px, 30px 30px, 28px 30px, 28px 18px, 0 18px);
}
.flame {
  width: 28px;
  height: 28px;
}
.flame.drawn {
  background: linear-gradient(#ffcf4a, #ff6a1a);
  clip-path: polygon(50% 0, 80% 40%, 100% 70%, 80% 100%, 20% 100%, 0 70%, 20% 40%, 35% 55%);
}
.tip {
  display: none;
  position: absolute;
  left: 50%;
  bottom: calc(100% + 6px);
  transform: translateX(-50%);
  white-space: nowrap;
  padding: 3px 7px;
  font-size: 13px;
  color: #fff;
  background: rgba(16, 0, 16, 0.94);
  border: 2px solid #2d0a63;
  border-radius: 3px;
  z-index: 10;
  pointer-events: none;
}
.slot:hover .tip {
  display: block;
}
.slot:hover {
  background: #a7a7a7;
}
figcaption {
  font-size: 13px;
  color: var(--vp-c-text-2);
}
.mc-recipe-missing {
  color: var(--vp-c-danger-1);
}
</style>
