import { defineConfig } from 'vitepress'

// Base path. "/" when the wiki is served at the root of its own domain.
// For a subpath build, set WIKI_BASE, e.g. WIKI_BASE=/wiki/ pnpm build.
const base = process.env.WIKI_BASE || '/'

export default defineConfig({
  lang: 'ko-KR',
  title: '편들 위키',
  description: '편들(Pyundle) 마인크래프트 서버 플레이어 안내서',
  base,
  cleanUrls: false,
  lastUpdated: false,
  head: [
    ['meta', { name: 'theme-color', content: '#3b82f6' }],
  ],
  themeConfig: {
    siteTitle: '편들 위키',
    nav: [
      { text: '처음 오셨나요?', link: '/guide/join' },
      { text: '서버 개요', link: '/guide/overview' },
      { text: '업데이트 내역', link: '/info/changelog' },
    ],
    sidebar: [
      {
        text: '시작하기',
        items: [
          { text: '서버 소개·접속', link: '/guide/join' },
          { text: '서버 개요 (바닐라와 다른 점)', link: '/guide/overview' },
          { text: '셰이더 켜기 (선택)', link: '/guide/shaders' },
        ],
      },
      {
        text: '생존',
        items: [
          { text: '생존 규칙', link: '/play/survival' },
          { text: '갈증', link: '/play/thirst' },
          { text: '업적', link: '/play/achievements' },
        ],
      },
      {
        text: '편들 모드 기능',
        items: [
          { text: '편들 메뉴', link: '/social/menu' },
          { text: '친구·만난 사람·평판', link: '/social/friends' },
          { text: '위치 표시줄·친구 표시', link: '/social/locator' },
          { text: '좌표 저장·공유', link: '/social/waypoints' },
          { text: '조준 메뉴 (Shift)', link: '/social/aim-menu' },
          { text: '핑 (위치 찍기)', link: '/social/ping' },
          { text: '거래·자유시장·받을 물건함', link: '/social/trade' },
          { text: '음성 채팅', link: '/social/voice' },
          { text: '알림', link: '/social/alerts' },
        ],
      },
      {
        text: '안내',
        items: [
          { text: '이용 수칙', link: '/info/rules' },
          { text: '업데이트 내역', link: '/info/changelog' },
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
      },
    },
    footer: {
      message: '편들 클라 모드·서버 플러그인 0.4.0 기준',
    },
  },
})
