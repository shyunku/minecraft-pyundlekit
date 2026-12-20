# #36 보스 기획 3차 소리·배경음 프롬프트

기획 3차 패턴에 필요한 소리 목록과 ElevenLabs 프롬프트다(2026-12-21 00:30 작성). 사용자가 소리를 만들어 wav로 올리면 ogg로 바꿔 `client-mod/src/main/resources/assets/pyundlekit/sounds/boss/`에 넣는다.

* 효과음은 이전과 같이 이벤트마다 4개씩 만든다. 재생할 때 직전과 다른 번호를 고르고 피치를 0.9~1.1로 흔든다.
* 프롬프트는 부정어 없이, 들려야 할 소리만 적는다.
* 길이는 ElevenLabs에서 지정하는 초다. "타격 위치"는 소리 안에서 쾅이 오는 시점이다. 게임 쪽에서 이 시점을 애니메이션에 맞춘다.
* ★ 표시는 기존 소리를 다시 만드는 것이다(패턴이 바뀌어 무게가 더 필요함).

## 공통 (`boss_`)

| 이름 | 길이 | 쓰는 곳 | 프롬프트 |
| --- | --- | --- | --- |
| `boss_block` | 0.6 | 정신 집중 중 맞았을 때 | Bright metallic clang of a sword striking an unbreakable stone shield, sharp ringing ping with a short shimmer tail, hit at the very start |
| `boss_telegraph` | 1.0 | 바닥 영역이 뜰 때 | Low ominous whoosh with a soft magical hum spreading across the ground, warning tone, starts instantly |
| `boss_deadly` | 2.5 | 즉사 영역이 뜰 때 | Deep pulsing heartbeat drone with a rising dissonant choir, tense and threatening, steady loopable pulse |
| `boss_quake` | 2.0 | 큰 공격 땅 흔들림 | Massive earthquake rumble, deep sub-bass boom followed by cracking stone and falling debris, hit at the start |
| `boss_phase` | 3.0 | 페이즈가 넘어갈 때 | Huge cinematic boss transformation roar layered with a deep brass hit and a rushing wind surge, epic and frightening |
| `boss_summon_end` | 1.0 | 소환한 몹이 사라질 때 | Ghostly soul whisper dissolving into a soft airy puff, quick fade |
| `boss_win` | 4.0 | 보스 처치 순간(배경음 끝) | Triumphant orchestral victory sting with bright brass and a big timpani hit, short heroic fanfare |
| `boss_fail` | 4.0 | 시간 초과·전멸 | Dark descending orchestral sting with low strings and a fading choir, somber defeat |

## 무덤지기 (`gk_`)

| 이름 | 길이 | 쓰는 곳 | 프롬프트 |
| --- | --- | --- | --- |
| `gk_shovel_slam` ★ | 1.4 | 삽 내려치기(타격 위치 1.1초) | Heavy iron shovel swung overhead with a whoosh, then a crushing impact into packed earth with a deep thud and scattering dirt, impact near the end |
| `gk_sweep` | 0.5 | 3페이즈 삽 9연속 한 번 | Fast heavy shovel swing whoosh ending in a short gritty scrape across dirt, quick and punchy |
| `gk_guard_charge` | 2.5 | 무덤 수호 집중 | Rising eerie wind of moaning spirits gathering around a grave, chains rattling softly, growing tension |
| `gk_guard_burst` | 1.5 | 무덤 수호 터짐 | Explosive burst of grave soil and bones bursting upward, deep boom with a ghostly shriek tail, hit at the start |
| `gk_undead_summon` | 2.0 | 언데드의 왕(좀비가 기어 나옴) | Graveyard ground cracking open as rotting hands claw out of the dirt, groaning zombies and crumbling earth |
| `gk_roar_charge` | 3.0 | 대지의 포효 집중 | Low growling rumble from deep underground slowly getting louder, stones trembling and grinding, ominous |
| `gk_roar` | 2.5 | 대지의 포효 터짐 | Monstrous guttural roar of an ancient undead giant combined with a violent ground split and crashing rocks |
| `gk_lantern_raise` | 1.5 | 등불 들기 | Old iron lantern lifted with a creak, then an eerie blue soul flame flares up with a hollow whoosh and a low ghostly hum |
| `gk_lantern_shatter` | 1.0 | 등불을 맞혔을 때 | Glass lantern shattering with a bright crack and a released spirit sigh fading upward |
| `gk_lantern_out` | 1.5 | 죽음의 손길 예고(등불 꺼짐) | Soul flame snuffed out with a soft hiss, followed by a cold hollow silence breath and a distant whisper |
| `gk_burrow` | 1.5 | 땅속으로 들어감 | Large body sinking fast into loose earth, heavy dirt shifting and pouring, muffled thump |
| `gk_underground` | 2.0 | 땅속 이동(대상 밑 흙 움직임) | Muffled deep rumble of something large digging underground, soil churning, continuous and creeping |
| `gk_emerge` | 1.2 | 솟아오름 | Violent eruption of earth as a giant bursts out of the ground, heavy crack and rock spray, hit at the start |
| `gk_idle` ★ | 3.0 | 평소 | Slow raspy breathing of an old undead gravekeeper with a faint chain clink and wind through a graveyard |
| `gk_hurt` ★ | 0.6 | 맞았을 때 | Short pained grunt of an undead giant with a dull bony crack |
| `gk_death` ★ | 3.0 | 처치 | Long dying groan of an ancient undead giant collapsing into the earth, bones clattering and soil settling, ghostly release |

## 잿불 골렘 (`el_`)

| 이름 | 길이 | 쓰는 곳 | 프롬프트 |
| --- | --- | --- | --- |
| `el_fist_slam` ★ | 1.6 | 땅 내려치기(타격 위치 1.32초) | Enormous stone golem arm raised with grinding rock, then a molten fist smashing the ground with a deep boom and sizzling embers |
| `el_spin_slam` | 0.6 | 3페이즈 18연속 한 번 | Quick heavy molten fist strike on stone, short fiery thud with a crackle |
| `el_fireball_cast` | 2.0 | 지옥화염구 집중 | Roaring furnace intake as fire gathers into a glowing core, deep whoomph and crackling flames rising |
| `el_fireball` | 1.0 | 화염구 발사 | Blazing fireball launched with a sharp fiery whoosh and trailing crackle |
| `el_fireball_hit` | 1.2 | 화염구 폭발 | Fiery explosion with a punchy boom, scattering embers and a short burning hiss |
| `el_gaze_charge` | 1.5 | 죽음의 시선 집중 | High-pitched energy charge of a molten eye heating up, rising electric sizzle and a deep hum |
| `el_gaze_beam` | 3.0 | 죽음의 시선 광선(쓸고 지나감) | Searing continuous heat beam, intense roaring flame laser with sizzling and crackling, steady and loopable |
| `el_magma_throw` ★ | 1.0 | 마그마 투척 | Heavy chunk of magma ripped from the ground and hurled with a hot whoosh |
| `el_magma_land` | 1.2 | 마그마가 떨어짐 → 용암 퍼짐 | Molten rock landing with a wet heavy splat, then bubbling lava spreading with hiss and pops |
| `el_pillar_drop` | 2.0 | 천장에서 용암 줄기 | Stream of lava pouring from above, a rushing molten waterfall ending in a heavy splash and sizzle |
| `el_rage_charge` | 8.0 | 3페이즈 돌입 8초 집중 | Volcano building to eruption, deep rumble growing steadily louder with bubbling magma, cracking rock and rising roar, intensity climbing to the end |
| `el_rage_blast` | 3.0 | 3페이즈 돌입 대폭발 | Colossal volcanic explosion, earth-shaking boom with a blast wave, flying rocks and a long burning roar tail, hit at the start |
| `el_leap` | 1.2 | 화염 도약 뛰어오름 | Massive stone golem launching into the air with a heavy grunt, rock crunch and a rising fiery whoosh |
| `el_leap_land` | 2.0 | 화염 도약 착지 | Gigantic molten impact landing, deep crater boom with a fire shockwave and debris rain, hit at the start |
| `el_core_open` ★ | 1.5 | 약점이 열림 | Heavy stone plates grinding apart to reveal a glowing molten core, deep steam hiss and a throbbing hum |
| `el_core_close` ★ | 1.3 | 약점이 닫힘(쾅 위치 0.8초) | Stone plates grinding shut and slamming together with a heavy clang and a burst of steam |
| `el_core_hit` | 0.5 | 약점에 맞음 | Crisp crack on a glowing crystal core with a sizzling spark burst |
| `el_fire_step` | 0.8 | 3페이즈 걷는 자리 불 | Flames igniting on the ground with a soft whoosh and crackle |
| `el_idle` ★ | 3.0 | 평소 | Deep slow breathing of a magma golem, bubbling lava inside a stone body and crackling embers |
| `el_hurt` ★ | 0.6 | 맞았을 때 | Short heavy rock crack with a burst of hissing sparks |
| `el_death` ★ | 4.0 | 처치 | Giant magma golem crumbling apart, rocks breaking and falling, fire dying out with a long cooling hiss and a final heavy thud |

## 공허의 사냥꾼 (`vh_`)

| 이름 | 길이 | 쓰는 곳 | 프롬프트 |
| --- | --- | --- | --- |
| `vh_scythe` ★ | 1.0 | 낫 휘두르기(타격 위치 0.6초) | Huge curved scythe sweeping through the air with a long sharp whoosh and a metallic ring, dark and menacing |
| `vh_blink` | 0.8 | 순간이동 | Warping void teleport, distorted whoosh with a reversed shimmer and a deep pop |
| `vh_dodge` | 0.5 | 원거리 공격 피함 | Quick dark flicker with a glitchy swish, like a shadow slipping sideways |
| `vh_clone` | 2.0 | 공허의 분신 | Body splitting into several shadows, layered echoing whispers spreading apart with a deep void hum |
| `vh_clone_pop` | 0.8 | 분신이 사라짐 | Shadow clone bursting into dark particles with a hollow glassy pop |
| `vh_clone_blast` | 1.2 | 2페이즈 분신 폭발 | Violent void implosion then blast, deep warped boom with crackling dark energy |
| `vh_dash_charge` | 1.0 | 공허 돌진 집중 | Rising dark energy tension, low warped hum tightening into a sharp hiss |
| `vh_dash` ★ | 0.8 | 공허 돌진 | Lightning fast dash through the air, violent rushing wind and a cutting slash at the end |
| `vh_harvest_charge` | 2.5 | 생명 수확 집중 | Ominous choir of whispering souls being drawn in, a deep inhale and a growing dark resonance |
| `vh_harvest` | 1.5 | 생명 수확 베기 | Massive scythe sweep tearing the air with a soul scream and a heavy dark impact, hit at the start |
| `vh_row_strike` | 1.5 | 3페이즈 줄 공격 | Rows of void energy slamming into the ground one after another, sharp dark thuds in quick succession |
| `vh_vex` | 1.0 | 벡스 소환 | Small winged spirits summoned with a high eerie chirp and fluttering wings |
| `vh_darkness` | 1.5 | 맞아서 어둠에 걸림 | Sudden muffled deep boom and a fading heartbeat, the world going dark |
| `vh_wings` | 2.0 | 3페이즈 날기 | Large leathery wings flapping powerfully, steady rhythmic beats with rushing air, loopable |
| `vh_cast` ★ | 2.2 | 시전 공통 | Dark sorcerer casting a void spell, rising warped energy with whispering voices and a resonant release |
| `vh_idle` ★ | 2.5 | 평소 | Low eerie void hum with distant echoing whispers and a soft scythe chain rattle |
| `vh_hurt` ★ | 0.6 | 맞았을 때 | Short distorted hiss of a shadow creature with a glassy crack |
| `vh_death` ★ | 4.0 | 처치 | Void creature torn apart into the darkness, warped scream collapsing inward into a deep implosion and fading echoes |

## 배경음 (효과음 반복)

사용자 결정(2026-12-21 00:01): 곡 대신 ElevenLabs 효과음의 Loop를 켜고 30초짜리 북·드론 반복 소리를 깐다(무료). 곡이라기보다 긴장감을 주는 깔개다.

* 보스마다 1·2페이즈용 1개, 3페이즈용 1개. 페이즈가 바뀌면 2초 동안 겹치며 넘긴다. 처치하면 끊고 `boss_win`을 튼다.
* 클라 모드가 아레나 안에서만 반복해서 틀고, 그동안 바닐라 배경음은 끈다. 크기는 게임의 "음악" 볼륨을 따른다.
* 길이 30초, Loop 켬. 하나씩만 만들면 된다(4개 아님).

| 이름 | 프롬프트 (효과음, Loop, 30초) |
| --- | --- |
| `bgm_gk` | Slow ominous war drums with a deep dark drone, distant ghostly choir hum and faint chains, haunted graveyard tension, steady 100 bpm rhythm |
| `bgm_gk_p3` | Fast pounding war drums with a heavy low drone, urgent ghostly choir and rattling chains, intense graveyard battle, steady 130 bpm rhythm |
| `bgm_el` | Heavy industrial drums with a rumbling volcanic drone, crackling fire and deep metallic hits, fiery battle tension, steady 110 bpm rhythm |
| `bgm_el_p3` | Furious rapid drums with a roaring volcanic drone, blasts of fire and pounding metal hits, intense final battle, steady 140 bpm rhythm |
| `bgm_vh` | Pulsing deep synth drone with sharp metallic percussion and eerie whispering pads, cold void tension, steady 120 bpm rhythm |
| `bgm_vh_p3` | Fast glitchy percussion with an aggressive pulsing bass drone and dissonant whispers, chaotic void battle, steady 150 bpm rhythm |
