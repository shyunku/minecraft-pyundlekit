// The stock search box with two groups, "안내 글" and "도감", and an icon on every row (#61).
// Only these places of VitePress' own component change, so they are replaced while it is compiled instead of
// keeping a copy of the whole file. If an update of VitePress moves one of them, the build stops and says so.
import type { Plugin } from 'vitepress'

const CHANGES: [string, string][] = [
  ["import { useData } from '../composables/data'", "import { useData } from '../composables/data'\nimport { arrange } from '@dex-search'"],
  ['results.value = index\n      .search(filterTextValue)\n      .slice(0, 16) as (SearchResult & Result)[]', 'results.value = arrange(index.search(filterTextValue) as (SearchResult & Result)[], filterTextValue, theme.value.sidebar)'],
  // the item and mob pages have no sections to quote
  ['results.value.map((r) => fetchExcerpt(r.id))', "results.value.filter((r) => r.id.includes('#')).map((r) => fetchExcerpt(r.id))"],
  ['<li\n            v-for="(p, index) in results"\n            :key="p.id"', '<template v-for="(p, index) in results" :key="p.id">\n          <li v-if="p.head" class="group" role="presentation">{{ p.head }}</li>\n          <li'],
  ['</a>\n          </li>\n          <li\n            v-if="filterText', '</a>\n          </li>\n          </template>\n          <li\n            v-if="filterText'],
  ['selected: selectedIndex === index\n', 'selected: selectedIndex === index, dex: p.place\n'],
  ['<span class="title-icon">#</span>', '<span v-if="p.icon" v-html="p.icon" style="display: contents" />\n                  <span v-else class="title-icon">#</span>'],
  ['<span class="text" v-html="p.title" />\n                  </span>', '<span class="text" v-html="p.title" />\n                  </span>\n                  <em v-if="p.place">{{ p.place }}</em>'],
  ['<div v-if="showDetailedList" class="excerpt-wrapper">', '<div v-if="showDetailedList && !p.place" class="excerpt-wrapper">'],
]

export const searchBox: Plugin = {
  name: 'pyundle:search-box',
  enforce: 'pre',
  transform(code, id) {
    if (!id.endsWith('/VPLocalSearchBox.vue')) return
    let out = code.replace(/\r\n/g, '\n')
    for (const [from, to] of CHANGES) {
      if (out.split(from).length !== 2) this.error(`searchBox.ts: VitePress' search box changed, not found: ${from}`)
      out = out.replace(from, () => to)
    }
    return { code: out, map: null }
  },
}
