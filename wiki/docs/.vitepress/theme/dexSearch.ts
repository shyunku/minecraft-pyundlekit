// What the search box shows (see ../searchBox.ts): up to eight guide sections, then up to twelve 도감 pages.
import icons from '../data/dex-icons.json'

interface Found {
  id: string
  title: string
  titles: string[]
}
const pages = icons as unknown as Record<string, ['it' | 'mb', number, number, string]>

export function arrange<T extends Found>(found: T[], query: string, sidebar: unknown) {
  const q = query.trim()
  const words = q.split(/\s+/)
  const rank = (r: T) => (r.title.startsWith(q) ? 0 : words.every((w) => r.title.includes(w)) ? 1 : 2)
  const guides = found.filter((r) => !pages[r.id]).slice(0, 8)
  const dex = found
    .filter((r) => pages[r.id])
    .sort((a, b) => rank(a) - rank(b) || (rank(a) < 2 ? a.title.length - b.title.length : 0))
    .slice(0, 12)
  return [
    ...guides.map((r, i) => ({ ...r, head: i ? '' : '안내 글', icon: guideIcon(r.id, sidebar), place: '' })),
    ...dex.map((r, i) => {
      const [kind, x, y, place] = pages[r.id]
      return { ...r, head: i ? '' : '도감', icon: `<i class="${kind}" style="--x:${x};--y:${y}"></i>`, place }
    }),
  ]
}

/** The icon that the page has in the left menu. */
function guideIcon(id: string, sidebar: unknown): string {
  const page = id.replace(/#.*$/, '').replace(/\.html$/, '')
  for (const group of sidebar as { items: { text: string; link: string }[] }[])
    for (const item of group.items) if (page.endsWith(item.link)) return item.text.match(/^<img[^>]*>/)?.[0] ?? ''
  return ''
}
