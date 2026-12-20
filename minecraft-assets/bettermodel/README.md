# BetterModel boss models

Blockbench models (`.bbmodel`, textures embedded) for the three bosses of #36. The server loads them from
`plugins/BetterModel/models/`; copy the files there and run `/bettermodel reload` (or restart the server).

| File | Boss | Animations |
| --- | --- | --- |
| `gravekeeper.bbmodel` | Gravekeeper | idle, walk, shovel_slam, lantern_raise, death, bind_hands, dive, emerge, stun |
| `ember_lord.bbmodel` | Ember Lord | idle, walk, fist_slam, magma_throw, core_open, core_hold, core_close, core_full, core_fight, death |
| `void_hunter.bbmodel` | Void Hunter | idle, walk, scythe_dash, cast, death |

Animation rotations follow the game order (offsets added to the rest rotation, applied Z, then Y, then X), which
differs from how Blockbench previews them.
