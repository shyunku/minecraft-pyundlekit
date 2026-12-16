// Copies the wiki screenshots from the repo's .local/wiki-shots into docs/public/shots.
// Screenshots are not committed (the repo is public); they live only in .local and are copied at build time.
// WIKI_SHOTS overrides the source folder.
import { cpSync, existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const source = resolve(process.env.WIKI_SHOTS || resolve(here, '../../.local/wiki-shots'))
const target = resolve(here, '../docs/public/shots')

rmSync(target, { recursive: true, force: true })
mkdirSync(target, { recursive: true })

if (!existsSync(source)) {
  console.warn(`[shots] ${source} not found; building without screenshots.`)
} else {
  const files = readdirSync(source).filter((name) => /\.(png|jpe?g|webp)$/i.test(name))
  for (const name of files) {
    cpSync(resolve(source, name), resolve(target, name))
  }
  console.log(`[shots] copied ${files.length} files from ${source}`)
}
