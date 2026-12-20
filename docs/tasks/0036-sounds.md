# #36 보스 기획 3차 소리·배경음 목록 (확정)

기획 3차 패턴에 쓸 소리 목록이다. 사용자가 프롬프트를 줄여서 확정했다(2026-12-21 00:24 전달). 프롬프트는 사용자가 가진 파일에 있고 여기에는 이름과 쓰는 곳만 적는다. 사용자가 소리를 만들어 wav로 올리면 ogg로 바꿔 `client-mod/src/main/resources/assets/pyundlekit/sounds/boss/`에 넣는다.

* 확정 47종 + 배경음 6개였고, 2026-12-21 01:05 사용자 정리로 43종이 되었다. `cm_life_lost`, `vh_dodge`(순간이동 소리로 충분), `el_pillar_fall`(용암 소리로 충분)을 빼고, `el_fireball_boom`은 바닐라 화염구 폭발, `cm_boss_burst`는 바닐라 엔더 드래곤 죽음 소리로 바꾼다.
* 1차 소리는 사용자가 "다 좋음"이라 그대로 쓴다: gk·el·vh의 idle·hurt·death·step, `gk_chain`, `gk_lantern`, `gk_shovel_slam`, `el_fist_slam`, `el_magma_throw`, `el_core_open`·`el_core_close`, `vh_cast`. 3페이즈 삽 9연타도 `gk_shovel_slam`을 쓴다.
* 2026-12-21 01:25 2차 팩을 넣었다(효과음 144개, 배경음 6개). 무덤지기·공통 소리와 배경음은 연결했고, 잿불·공허는 파일만 있다. 배경음은 클라 모드가 아레나 안에서만 반복한다. `cm_victory`는 없고, `cm_defeat`는 일단 실패 때 나온다.
* 다시 만드는 1차 소리는 `vh_scythe`, `vh_dash` 둘뿐이다. 공허 순간이동은 바닐라 엔더맨 소리를 쓴다.
* 사용자가 뺀 것(바닐라나 기존 소리로 채움): 로딩 소리, UI 소리 전부, 안전칸·부활·시간 경고·공통 페이즈 폭음, 무덤지기 삽 치켜들기·휘두르기, 잿불 레이저 충전·발밑 불·용암 퍼짐, 공허 넓은 낫·돌진 준비·출혈·비행·분신 사라짐.

## 공통 (9)

| 이름 | 쓰는 곳 |
| --- | --- |
| `cm_arena_enter` | 아레나 입장 |
| `cm_telegraph` | 바닥 영역 표시 |
| `cm_instakill_warn` | 즉사기 집중 시작 |
| `cm_focus_block` | 정신 집중 무적 중 맞음 |
| `cm_quake` | 땅 흔들림 |
| `cm_vision_close` | 시야 축소 |
| `cm_boss_burst` | 처치 빛줄기 연출. 바닐라 엔더 드래곤 죽음 소리로 대체(2026-12-21 01:05 사용자) |
| `cm_victory` | 처치. 넣을지 미정(사용자가 필요성 물음) |
| `cm_defeat` | 실패. 사용자가 하나 골랐고, 넣을지는 미정 |

## 무덤지기 (11)

| 이름 | 쓰는 곳 |
| --- | --- |
| `gk_guard_charge` | 무덤 수호 집중 |
| `gk_guard_burst` | 무덤 수호 터짐 |
| `gk_summon` | 좀비 한꺼번에(1·2페이즈) |
| `gk_zombie_rise` | 3페이즈 매초 좀비 |
| `gk_roar_charge` | 대지의 포효 집중 |
| `gk_roar_quake` | 대지의 포효 터짐 |
| `gk_lantern_hit` | 등불 맞힘 |
| `gk_lantern_out` | 죽음의 손길 예고(등불 꺼짐) |
| `gk_burrow` | 손길: 땅속으로 숨음 |
| `gk_emerge` | 손길: 솟아오름 |
| `gk_phase` | 페이즈 포효 |

## 잿불 골렘 (11)

| 이름 | 쓰는 곳 |
| --- | --- |
| `el_slam_quick` | 3페이즈 18연속 한 번 |
| `el_weak_hit` | 약점 맞음 |
| `el_fireball_charge` | 지옥화염구 집중 |
| `el_fireball_shoot` | 화염구 발사 |
| `el_beam` | 죽음의 시선 |
| `el_pillar_charge` | 마그마 기둥 집중(6초) |
| `el_nova_charge` | 3페이즈 돌입 집중(8초) |
| `el_nova_boom` | 3페이즈 돌입 대폭발 |
| `el_leap` | 화염 도약 점프 |
| `el_land` | 화염 도약 착지 |
| `el_phase` | 페이즈 전환 |

## 공허의 사냥꾼 (12)

| 이름 | 쓰는 곳 |
| --- | --- |
| `vh_scythe` | 낫 휘두르기(다시 만듦) |
| `vh_dash` | 공허 돌진(다시 만듦, 더 날카롭고 빠르게 다시 뽑음) |
| `vh_clone_appear` | 분신 나타남 |
| `vh_clone_break` | 분신 깨짐 |
| `vh_clone_boom` | 2페이즈 분신 폭발 |
| `vh_heal` | 분신 동안 회복(반복) |
| `vh_harvest_charge` | 생명 수확 집중 |
| `vh_harvest` | 생명 수확 베기(빠르고 날카롭게 다시 뽑음) |
| `vh_grid_slash` | 3페이즈 줄 공격 |
| `vh_blind` | 암흑 걸림 |
| `vh_vex_summon` | 벡스 소환 |
| `vh_phase` | 페이즈 전환 |

## 배경음 (6, 효과음 30초 Loop)

사용자 결정(2026-12-21 00:01): 곡 대신 ElevenLabs 효과음의 Loop를 켜고 30초짜리 북·드론 반복 소리를 깐다(무료).

| 이름 | 쓰는 곳 |
| --- | --- |
| `bgm_gk` | 무덤지기 1·2페이즈 |
| `bgm_gk_p3` | 무덤지기 3페이즈 |
| `bgm_el` | 잿불 골렘 1·2페이즈 |
| `bgm_el_p3` | 잿불 골렘 3페이즈 |
| `bgm_vh` | 공허의 사냥꾼 1·2페이즈 |
| `bgm_vh_p3` | 공허의 사냥꾼 3페이즈 |

* 클라 모드가 아레나 안에서만 반복해서 튼다. 그동안 바닐라 배경음은 끄고, 크기는 게임의 "음악" 볼륨을 따른다.
* 3페이즈가 되면 곡을 바꾼다.
* 뽑은 배경음은 소리가 커서 넣을 때 크기를 낮춰 맞춘다(사용자 2026-12-21 01:05). `bgm_vh_p3`는 패턴이 아주 빡셀 때 어울리는 곡이라, 공허 3페이즈 패턴 강도와 함께 다시 본다.
