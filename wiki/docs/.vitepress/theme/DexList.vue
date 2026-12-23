<script setup lang="ts">
// The two lists of the 도감: every mob or item page in one table per kind, with a box to find a name.
// The data comes from scripts/make-dex.mjs.
import { computed, ref } from 'vue'
import { useRouter, withBase } from 'vitepress'

interface Row {
  /** page */ u: string
  /** name */ n: string
  /** place on the picture sheet */ i?: [number, number]
  /** health; a boss of ours has none, and no mob of ours drops: not told yet */ h?: string
  /** drops; the last 1 marks an item of ours */ d?: [number, number, string, number?][]
  /** stack size */ s?: string
  /** ours, where the server changes the health or stack size */ v?: string
  /** ways to get it */ w?: string
  /** other names to find it by */ k?: string
  /** only on our server */ o?: 1
  /** hidden for now: no name or picture, u is the guide page about it */ x?: 1
}
const props = defineProps<{ kind: 'mob' | 'item'; data: [string, Row[]][] }>()
const mob = props.kind === 'mob'
const find = ref('')
const shown = computed(() => {
  const words = find.value.trim().split(/\s+/)
  return props.data
    .map(([group, rows]) => [group, rows.filter((r) => words.every((w) => r.n.includes(w) || r.k?.includes(w)))] as const)
    .filter(([, rows]) => rows.length)
})
const router = useRouter()
const urlOf = (r: Row) => withBase(r.x ? `/${r.u}` : `/dex/${r.u}.html`)
function open(e: MouseEvent, r: Row) {
  if (!(e.target as HTMLElement).closest('a, .van')) router.go(urlOf(r))
}
</script>

<template>
  <input v-model="find" class="find" type="search" :placeholder="`${mob ? '몹' : '아이템'} 이름으로 찾기`" aria-label="이름으로 찾기" />
  <template v-for="[group, rows] in shown" :key="group">
    <h2>{{ group }}<span>{{ rows.length }}{{ mob ? '종' : '개' }}</span></h2>
    <table class="full" :class="kind">
      <thead>
        <tr>
          <th>이름</th>
          <th>{{ mob ? '체력' : '한 칸에' }}</th>
          <th>{{ mob ? '떨어뜨리는 것' : '얻는 방법' }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(r, n) in rows" :key="r.x ? `${group}${n}` : r.u" @click="open($event, r)">
          <td>
            <a class="cell" :class="{ own: r.o }" :href="urlOf(r)"><i v-if="r.i" :class="mob ? 'mb' : 'it'" :style="{ '--x': r.i[0], '--y': r.i[1] }"></i><i v-else class="hidden-it" aria-hidden="true">?</i>{{ r.n }}</a>
          </td>
          <td v-if="mob && r.o && !r.h"><span class="later">추후 공개</span></td>
          <td v-else-if="mob && r.v"><span class="van" tabindex="0"><span class="hp"><img :src="withBase('/dex/heart.png')" alt="체력" />{{ r.h }}</span><span class="t">바닐라 마인크래프트 설정입니다.</span></span> <b>{{ r.v }}</b></td>
          <td v-else-if="mob"><span class="hp"><img :src="withBase('/dex/heart.png')" alt="체력" />{{ r.h }}</span></td>
          <td v-else-if="r.x"><span class="later">{{ r.s }}</span></td>
          <td v-else-if="r.v"><span class="van" tabindex="0">{{ r.s }}<span class="t">바닐라 마인크래프트 설정입니다.</span></span> <b>{{ r.v }}</b></td>
          <td v-else>{{ r.s }}</td>
          <td v-if="mob">
            <span v-if="r.o" class="later">추후 공개</span>
            <span v-else-if="r.d!.length" class="drops"><span v-for="d in r.d" :key="d[2]" class="cell" :class="{ own: d[3] }"><i class="it" data-s="16" :style="{ '--x': d[0], '--y': d[1] }"></i>{{ d[2] }}</span></span>
            <template v-else>없음</template>
          </td>
          <td v-else>{{ r.w }}</td>
        </tr>
      </tbody>
    </table>
  </template>
  <div v-if="!shown.length" class="void">찾는 이름이 없습니다.</div>
</template>
