# Machine Registry — Warium 1.3.12

Все ID ниже проверены по `CrustyChunksModEntities` из предоставленного Warium JAR.
Namespace всех сущностей: `crusty_chunks`.

| Игровое имя | Registry ID | Игровая роль по описанию пользователя |
|---|---|---|
| Breacher | `breacher` | Камикадзе / прорыв |
| Striker | `striker` | Лёгкий двуногий стрелок |
| Hunter | `hunter` | Воздушная ракетно-пулемётная угроза |
| Rifler | `rifler` | Пехотный стрелок |
| Mortarer | `mortarer` | Артиллерия |
| Commander | `commander` | Наземная разведка / координация |
| CIWS | `ciws` | Зенитная установка |
| Assassin | `assassin` | Снайперская единица |
| Scout | `scout` | Воздушный разведчик / маркировка |
| Worker | `worker` | Четвероногая рядовая машина |
| Reaper | `reaper` | Истребитель |
| Eradicator | `eradicator_hull` | Тяжёлая четвероногая машина |
| Decimator | `decimator_hull` | Сверхтяжёлая шагающая машина |

Дополнительные части составных машин, также зарегистрированные Warium:

- `raidscout`
- `eradicator_turret`
- `eradicator_tank_turret`
- `decimator_ifv_turret`
- `decimator_flamer_turret`
- `decimator_support_turret`

`Eradicator` и `Decimator` состоят из нескольких сущностей-компонентов. Основные корпуса — `eradicator_hull` и `decimator_hull`. Не следует считать каждую турель отдельной полноценной машиной при расчёте популяции.

Патрульные кандидаты 0.3.0: `commander`, `raidscout`, `worker`, `rifler`, `striker`.
Воздушный `scout`, `hunter` и `reaper` не включены в наземный PatrolGoal.

## Дополнение 0.4.0

* Принадлежность к Warium определяется по тегу `crusty_chunks:robot` (в нём есть `prototype_hull`, которого нет в таблице выше) либо по неймспейсу `crusty_chunks`.
* Прячутся от трипода (наземные): commander, raidscout, worker, rifler, striker, assassin, mortarer, breacher. Патрулируют: commander, raidscout, worker, rifler, striker.
* Не прячутся: scout, hunter, reaper (воздух), ciws, все турели и корпуса eradicator/decimator/prototype.
