# Item and mob pages (도감)

`pnpm build` and `pnpm dev` run `scripts/make-dex.mjs`, which writes `docs/dex/**`, `docs/public/dex/**` and
`docs/.vitepress/data/dex-*.json`. None of that is committed. Recipes, drops, chances, trades and names are read from
the 26.3 client jar at that moment.

| Part | Where | Committed |
| --- | --- | --- |
| Our texts | `scripts/dex/items.mjs`, `scripts/dex/mobs.mjs` | yes |
| Page groups and categories | `scripts/dex/groups.mjs` | yes |
| Our own items and mobs: texts and places in the lists | `scripts/dex/own.mjs` | yes |
| Thirst and pot values | `scripts/dex/server.mjs` (reads the plugin's `config.yml`) | yes |
| Numbers the jar does not hold as data | `scripts/dex/facts.json` | yes |
| Pictures drawn by the game | `.local/wiki-dex/{items,mobs,mobs-small}` | no, they are Mojang's |

Our own mobs' pictures lie next to them (`mobs/<id>.png` up to 340 px, `mobs-small/<id>.png` up to 80 px); icons of our
items come from the client mod.

The pictures have to be on the machine that builds the wiki. Without them the pages are still built, but without
pictures. `WIKI_DEX=<folder>` reads them from elsewhere. `DEX_STRICT=1 node scripts/make-dex.mjs` fails on any problem
(missing picture, unknown id in a text, unknown loot condition).

## Writing texts

`[[id]]` or `[[id|text]]` links an item (ours too), `[[mob:id]]` a mob and `[[/play/thirst|text]]` a page. The Korean particle after
a link is corrected by the script. `{{vanilla|ours}}` strikes the vanilla value through and puts ours next to it; use it
only for what our server changes. The baseline is vanilla on Hard.

Do not copy text or pictures from the Minecraft Wiki, and do not name achievements or their conditions.

## After a Minecraft update

Only needed when items, mobs or their numbers changed. Run from `wiki/`; `<work>` is a folder under `.local`.

1. For this run only, make `dev.shyunku.pyundlekit.gametest.WikiMobCapture` the one `fabric-client-gametest` entrypoint
   in `client-mod/src/gametest/resources/fabric.mod.json`, set `PYUNDLE_WIKI_MOBS=<work>` and run
   `./gradlew runClientGameTest` in `client-mod/`. It opens a game window. It writes `wiki-mobs.json`, `wiki-items.json`
   and the screenshots. `PYUNDLE_WIKI_PARTS=items` captures only the items.
2. `python tools/cut-pictures.py <screenshots> <work>/wiki-items.json ../.local/wiki-dex`
3. Item components: run the server jar's data generator with `--reports`
   (`java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports --output <work>/reports`).
4. Block numbers and potions: `java -cp <deobfuscated jar and its libraries> tools/DexFacts.java <work>/blocks.json`
5. `node tools/make-facts.mjs <work>/reports/reports <work>/blocks.json <work>/wiki-mobs.json <work>/wiki-items.json`
6. Change the version in `scripts/mc-jar.mjs`, then `DEX_STRICT=1 node scripts/make-dex.mjs`.
