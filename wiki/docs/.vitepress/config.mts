import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitepress'
import { searchBox } from './searchBox'

// Base path. "/" when the wiki is served at the root of its own domain.
// For a subpath build, set WIKI_BASE, e.g. WIKI_BASE=/wiki/ pnpm build.
const base = process.env.WIKI_BASE || '/'

// Sidebar labels start with a Minecraft item icon (docs/public/icons, see scripts/copy-icons.mjs).
const mc = (icon: string, text: string) =>
  `<img class="mc" src="${base}icons/${icon}.png" alt="" aria-hidden="true" width="16" height="16">${text}`

// Heading ids. VitePress takes Korean letters apart (NFKD) in its own ids, so links such as /play/ores#만들기, typed the
// usual way, found no heading. The same rules, put back together at the end.
const slugify = (text: string) =>
  text
    .normalize('NFKD')
    .replace(/[\u0300-\u036F\u0000-\u001f]/g, '')
    .replace(/[\s~`!@#$%^&*()\-_+=[\]{}|\\;:"'“”‘’<>,.?/]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .replace(/^(\d)/, '_$1')
    .toLowerCase()
    .normalize('NFC')

export default defineConfig({
  lang: 'ko-KR',
  title: 'Pyundlekit Wiki',
  description: '편들(Pyundle) 마인크래프트 서버 플레이어 안내서',
  base,
  cleanUrls: false,
  lastUpdated: false,
  head: [
    ['meta', { name: 'theme-color', content: '#3b82f6' }],
  ],
  vite: {
    plugins: [searchBox],
    resolve: { alias: { '@dex-search': fileURLToPath(new URL('./theme/dexSearch.ts', import.meta.url)) } },
  },
  markdown: {
    anchor: { slugify },
    container: {
      tipLabel: '팁',
      infoLabel: '안내',
      warningLabel: '주의',
      dangerLabel: '위험',
      detailsLabel: '자세히',
    },
  },
  themeConfig: {
    siteTitle: 'Pyundlekit Wiki',
    nav: [
      { text: '다운로드', link: '/guide/install' },
      { text: '서버 개요', link: '/guide/overview' },
      { text: '업데이트 내역', link: '/info/changelog' },
    ],
    sidebar: [
      {
        text: '시작하기',
        items: [
          { text: mc('oak_door', '서버 소개·접속'), link: '/guide/join' },
          { text: mc('map', '서버 개요 (바닐라와 다른 점)'), link: '/guide/overview' },
          { text: mc('bundle', '설치·다운로드'), link: '/guide/install' },
          { text: mc('amethyst_shard', '셰이더 켜기 (선택)'), link: '/guide/shaders' },
        ],
      },
      {
        text: '생존',
        items: [
          { text: mc('iron_sword', '생존 규칙'), link: '/play/survival' },
          { text: mc('water_bottle', '갈증'), link: '/play/thirst' },
          { text: mc('beef_stew', '음식·조리 냄비'), link: '/play/food' },
          { text: mc('knowledge_book', '업적'), link: '/play/achievements' },
          { text: mc('adamantite_ingot', '새 광물'), link: '/play/ores' },
          { text: mc('pistol', '권총'), link: '/play/gun' },
          { text: mc('gravekeeper_seal', '강화 몹·보스'), link: '/play/bosses' },
          { text: mc('meteor_core', '운석·블러드문'), link: '/play/events' },
        ],
      },
      {
        // Every page of this group is made by scripts/make-dex.mjs.
        text: '도감',
        items: [
          { text: mc('iron_golem_spawn_egg', '몹 도감'), link: '/dex/mobs' },
          { text: mc('diamond', '아이템 도감'), link: '/dex/items' },
        ],
      },
      {
        text: '편들 모드 기능',
        items: [
          { text: mc('nether_star', '편들 메뉴'), link: '/social/menu' },
          { text: mc('player_head', '친구·만난 사람·평판'), link: '/social/friends' },
          { text: mc('compass', '위치 표시줄·친구 표시'), link: '/social/locator' },
          { text: mc('filled_map', '좌표 저장·공유'), link: '/social/waypoints' },
          { text: mc('spyglass', '조준 메뉴 (Shift)'), link: '/social/aim-menu' },
          { text: mc('spyglass', '핑 (위치 찍기)'), link: '/social/ping' },
          { text: mc('emerald', '거래·자유시장·받을 물건함'), link: '/social/trade' },
          { text: mc('note_block', '음성 채팅'), link: '/social/voice' },
          { text: mc('bell', '알림'), link: '/social/alerts' },
        ],
      },
      {
        text: '안내',
        items: [
          { text: mc('writable_book', '이용 수칙'), link: '/info/rules' },
          { text: mc('clock', '업데이트 내역'), link: '/info/changelog' },
          { text: mc('map', '향후 계획'), link: '/info/roadmap' },
          { text: mc('name_tag', '출처·크레딧'), link: '/info/credits' },
        ],
      },
    ],
    outline: { level: [2, 3], label: '이 페이지에서' },
    docFooter: { prev: '이전', next: '다음' },
    darkModeSwitchLabel: '테마',
    lightModeSwitchTitle: '밝은 테마로',
    darkModeSwitchTitle: '어두운 테마로',
    sidebarMenuLabel: '메뉴',
    returnToTopLabel: '맨 위로',
    notFound: {
      title: '페이지를 찾을 수 없습니다',
      quote: '주소가 바뀌었거나 없는 페이지입니다.',
      linkText: '첫 화면으로',
    },
    search: {
      provider: 'local',
      options: {
        translations: {
          button: { buttonText: '검색', buttonAriaLabel: '검색' },
          modal: {
            displayDetails: '자세히 보기',
            resetButtonTitle: '지우기',
            backButtonTitle: '닫기',
            noResultsText: '검색 결과가 없습니다',
            footer: { selectText: '선택', navigateText: '이동', closeText: '닫기' },
          },
        },
        // Korean has no spaces inside words; match on prefixes so "갈증" finds "갈증이" too.
        miniSearch: {
          searchOptions: { prefix: true, fuzzy: 0.1 },
        },
        // Item and mob pages are found by name (and the names of their colours), not by every word on them.
        _render(src, env, md) {
          const html = md.render(src, env)
          const { dex, title, words, search } = env.frontmatter ?? {}
          if (search === false) return ''
          return dex ? `<h1>${title}<a href="#"></a></h1><p>${(words ?? []).join(' ')} </p>` : html
        },
      },
    },
    footer: {
      message: '편들 클라 모드·서버 플러그인 1.1.1 기준',
    },
  },
})
