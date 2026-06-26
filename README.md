# LegendaryReroll

A standalone Bukkit/Paper plugin for **Pixel Club** Cobblemon server that lets players sacrifice legendary Pokémon to synthesize a new one via a point-bracket system.

---

## Features

- **Point-bracket synthesis** — sacrificed Pokémon are scored by tier; total points determine which reward bracket fires
- **Candidate card preview** — 5 possible outcome Pokémon shown before confirming, weighted by position (35% → 7.5%)
- **Candidate reroll** — pay a flat fee to refresh candidates (configurable max per session)
- **IV inheritance** — each stat is randomly drawn from one of the sacrificed Pokémon; N stats guaranteed at 31
- **Shiny inheritance bonus** — each shiny sacrifice raises output shiny chance (capped via config)
- **Level retention** — output level = average of sacrificed levels (optional)
- **Transaction log** — every synthesis, failure, reroll, and reset is written to `plugins/LegendaryReroll/logs/reroll-transactions.log`
- **PlaceholderAPI support**
- **Vault economy integration**
- **GUI-driven** — full custom inventory UI, resource-pack ready (CustomModelData support per slot)

---

## Requirements

| Dependency | Version | Notes |
|---|---|---|
| Paper / Cardboard | 1.21.1 | Server platform |
| Cobblemon (Fabric) | 1.7.3+ | Must be on classpath |
| Vault | Any | Economy bridge |
| PlaceholderAPI | 2.11+ | Optional |
| Java | 21+ | Required — Cobblemon 1.7.3 compiled with Java 21 |

---

## Installation

1. Drop `LegendaryReroll-1.0.0.jar` into `plugins/`
2. Start the server once to generate `config.yml`
3. Edit `config.yml` to set your Pokémon classification lists, costs, and brackets
4. `/lreroll reload` to hot-reload config without restart

---

## Building

```bash
# Requires JDK 21 and Maven 3.8+
mvn package -DskipTests
# Output: target/LegendaryReroll-1.0.0.jar
```

The Cobblemon dependency must be installed in your local Maven repo first:

```bash
mvn install:install-file \
  -Dfile=cobblemon-fabric-1.7.3.jar \
  -DgroupId=com.cobblemon \
  -DartifactId=cobblemon-fabric \
  -Dversion=1.7.3 \
  -Dpackaging=jar
```

---

## Commands

| Command | Description | Permission |
|---|---|---|
| `/lreroll` | Open the synthesis GUI | *(none)* |
| `/lreroll gui` | Open the synthesis GUI | *(none)* |
| `/lreroll toggle <slot>` | Toggle party slot 0–5 (CLI alternative) | *(none)* |
| `/lreroll execute` | Execute synthesis (CLI alternative) | *(none)* |
| `/lreroll reset` | Clear current selections | *(none)* |
| `/lreroll reload` | Reload config.yml | `legendaryreroll.admin` |

---

## Config Reference

```yaml
enabled: true
required_pokemon_count: 3   # How many Pokémon must be sacrificed

costs:
  money: 50000.0            # Vault economy cost
  item:
    type: "minecraft:nether_star"
    amount: 0               # 0 = disabled
    display_name: "&eNether Star"

points:
  primary_legendary: 40
  secondary_legendary: 30
  mythical: 20
  ultra_beast: 10
  paradox: 5

brackets:
  - min_points: 0
    max_points: 30
    name: "Common Synthesis"
    chances:
      paradox: 60
      ultra_beast: 30
      mythical: 10
      secondary_legendary: 0
      primary_legendary: 0
  # ... more brackets

settings:
  retain_level: true        # Output level = avg of sacrificed levels
  default_level: 70         # Used when retain_level is false
  min_level: 1

  shiny:
    base_chance: 0.001      # 0.1% base shiny rate
    bonus_per_sacrificed_shiny: 0.05  # +5% per shiny sacrifice
    max_chance: 0.20        # Hard cap at 20%

  ivs:
    transfer_ivs: true
    guaranteed_perfect_ivs: 3  # N random stats forced to 31 after inheritance

# Candidate card slot chances (index 0 = highest chance, must be 5 values)
candidate_chances:
  - 35.0
  - 27.5
  - 17.5
  - 12.5
  - 7.5

candidate_reroll:
  flat_cost: 5000.0         # -1 = 10% of main cost
  max_per_session: 5        # 0 = unlimited (not recommended)

announcement:
  broadcast_success: true
  broadcast_message: "&f[&d&lREROLL&f] &a%player% &fhas obtained &e%pokemon%&f!"
  success_commands:
    - "effect give %player% minecraft:hero_of_the_village 10 1"

classification:
  primary_legendary:
    - "mewtwo"
    - "rayquaza"
    # ...
```

### Success Command Placeholders

| Placeholder | Value |
|---|---|
| `%player%` | Player name |
| `%pokemon%` | Output species name |
| `%level%` | Output level |
| `%shiny%` | `true` / `false` |

---

## GUI Layout

```
[ 0–8  ] Top row — Status book | Title | Rates info
[ 9–17 ] Party slots (10,11,12 | filler | 14,15,16)
[18–26 ] Sacrifice preview (20, 22, 24)
[27–35 ] Candidate cards (29,30,31,32,33)
[36–44 ] Action row — Reset | Reroll Cands | Execute | Close
```

All slots support `material` and `custom_model_data` overrides in `gui.items` config for resource-pack texture injection.

---

## Transaction Log

Written to `plugins/LegendaryReroll/logs/reroll-transactions.log` automatically.

```
[2026-06-26 19:45:32] [SUCCESS] Player=Kraus (...uuid...) | Bracket=Epic Synthesis | Sacrificed=rayquaza(Lv59,pts=40,ivs=28/31/25/20/31/18)+kartana(Lv52,pts=10,ivs=20/31/31/15/8/31)+rayquaza(Lv59,pts=40,ivs=31/29/25/31/24/19) | Output=zekrom Lv59 ivs=31/31/25/31/24/18 | Cost=$50000
[2026-06-26 19:45:35] [CANDIDATE_REROLL] Player=Kraus (...uuid...) | Cost=$5000 | Attempt=1/5
[2026-06-26 19:46:01] [FAILURE] Player=Kraus (...uuid...) | Reason=removePokemonFromParty failed — rollback applied, no payment taken
[2026-06-26 19:47:10] [RESET] Player=Kraus (...uuid...) | Reset selections
```

---

## Architecture

```
src/main/java/com/pixelclub/reroll/
├── LegendaryRerollPlugin.java   — Plugin entry point, command handler, Vault init
├── RerollConfig.java            — Config loader (all settings, brackets, pools)
├── RerollManager.java           — Core logic: selection, scoring, synthesis, rollback
├── RerollLogger.java            — Transaction file logger
├── CobblemonBridge.java         — Reflection bridge to Cobblemon Fabric API
│                                  (party read/write, IV access, Pokémon creation)
├── CobblemonIconBridge.java     — Converts Cobblemon Pokémon to Bukkit ItemStack icon
├── RerollPlaceholders.java      — PlaceholderAPI expansion
└── inventory/
    ├── CustomGui.java           — Generic slot-callback inventory holder
    ├── GuiListener.java         — InventoryClickEvent / CloseEvent handler
    └── RerollGUI.java           — GUI layout builder (54-slot)
```

### Key Design Notes

**CobblemonBridge isolation** — All Cobblemon API calls go through `CobblemonBridge`. It uses reflection for party store access (required for Bukkit↔Fabric bridge compatibility) and direct API calls for Pokémon creation/IV manipulation. If direct API fails, `createAndAddToParty` falls back to a `pokegive` console command.

**Atomic synthesis order** — Removal happens *before* payment. Each removal is verified; if any fails, already-removed Pokémon are immediately re-added (rollback) and no payment is taken.

**Candidate normalization** — If fewer than 5 candidate slots can be filled (small tier pool), chances are re-normalized to sum to 100% so no slot is artificially over-represented.

**IV inheritance** — For each of the 6 stats independently, a random donor is picked from the sacrificed Pokémon's pre-removal IV snapshots. After inheritance, N stats are upgraded to 31 (`guaranteed_perfect_ivs`).

---

## Known Limitations

- **Party swap exploit window** — there is a small window between the player selecting Pokémon and clicking execute where party order could be rearranged externally. The plugin re-validates species eligibility at execute time to mitigate this, but cannot fully prevent it on a hybrid server where Cobblemon party management is independent of the Bukkit inventory lock.
- **Cobblemon API surface** — `CobblemonBridge` is tested against Cobblemon 1.7.3. Minor method signature changes in future Cobblemon versions may require updating the reflection calls in `getPartyStore()` or the `IVs.set()` invocation.
- **No persistence** — Selections and candidate caches are in-memory only. A server restart or plugin reload clears all open sessions (by design — prevents stale state).

---

## Changelog

### 1.0.0
- Initial release
- Point-bracket synthesis system
- 5-candidate preview with weighted draw
- IV inheritance from sacrificed Pokémon
- Shiny inheritance bonus with configurable cap
- Candidate reroll with session limit
- Transaction log file
- Full QA pass: dupe exploit fix, payment order fix, chance normalization, LinkedHashSet ordering, shiny cap
