# surf-duels – Design

Stand: 2026-12-05

## 1. Worum es geht

surf-duels ist ein PvP-Duel-Spielmodus für Paper. Spieler stehen in einer PvP-Lobby, fordern sich gegenseitig heraus
oder spielen über Warteschlangen Ranked und Unranked. Wer Ranked spielt, steigt in Tiers auf (LT3 … HT1). Die Tiers
werden im TAB angezeigt, Bestenlisten auf Scoreboards in der Lobby. Spieler bauen sich in einer Creative-Zone eigene
Kits und speichern sie auf Slots (3 Free, 10 Premium). Arenen sind voll zerstörbar (Abbauen, Bauen, TNT, Crystals),
aber nur innerhalb der Arena; jede Runde läuft in einer frischen Kopie der Arena.

Die Code-Struktur folgt surf-core (Modulaufteilung, Service-Pattern, Microservice mit DB, RabbitMQ).

## 2. Ziele, Nicht-Ziele, Anti-Ziele

**Ziele**
- 1v1-Duels über Herausforderung (Rechtsklick auf Spieler in der Lobby oder `/duel <spieler>`) mit Kit-Auswahl im GUI.
- Ranked- und Unranked-Queue pro Modus. Unranked nutzt eine versteckte Elo (MMR), damit Neulinge nicht gegen starke
  Spieler gematcht werden.
- Tiers LT3, LT2, LT1, MT3, MT2, MT1, HT3, HT2, HT1 aus konfigurierbaren Elo-Schwellen.
- Eigene Kits über eine Creative-Zone, gespeichert in der DB, Slot-Anzahl über LuckPerms.
- Zerstörbare Arenen, Reset durch eine neue Kopie pro Runde (Polar über surf-polar-paper).
- MiniPlaceholders für TAB (Tier, Elo) und Scoreboards (Top 1–10 in mehreren Kategorien).
- Extras: Spectaten, Match-Historie, Post-Match-Inventar, Rematch-Button.

**Nicht-Ziele (erste Version)**
- 2v2, Parties, Team-Queues. Matches werden intern aber als Teams modelliert, damit das später ohne Umbau geht.
- Mehrere Server, serverübergreifendes Matchmaking.
- Saisons, Soft-Resets, manuell vergebene Tiers.
- Eigene Kits in Queues. Queues spielen nur Server-Kits.

**Anti-Ziele (wäre ein Fehlschlag, auch wenn es technisch läuft)**
- Blöcke außerhalb einer Arena lassen sich verändern (Explosion, Wasser, Kolben, Feuer …).
- Items aus der Creative-Zone landen im Lobby-Inventar oder in einer Queue.
- Neue Spieler landen in Unranked dauernd gegen sehr starke Spieler.
- Ranked-Elo geht durch Server-Crash oder Bugs verloren bzw. wird falsch verrechnet.
- Arena-Welten bleiben nach Matches oder Crashes geladen oder im Storage liegen.

## 3. Rahmenbedingungen

- Ein einziger Paper-Server: Lobby, Kit-Zone und alle Arenen laufen dort. Der Server hängt im Netzwerk mit surf-core
  (Proxy, `surf-core-paper` installiert). `surf-core-paper` ist Pflicht-Dependency; Spielernamen (auch offline, für
  Bestenlisten) kommen aus dem `SurfPlayerService` von surf-core. Lobby-Schutz, Spawn und Join-Handling der
  Duels-Lobby baut surf-duels selbst.
- DB-Zugriff nur über einen eigenen Microservice (wie surf-core); Paper spricht mit ihm per RabbitMQ.
- Kotlin, JVM-Toolchain 25, surf-api-Gradle-Plugins, MCCoroutine (`SuspendingJavaPlugin`), CommandAPI-DSL,
  Sponge-Configurate über `surfConfigApi`, Adventure-Texte über `sendText { … }` (deutsch, hart codiert wie surf-core).
- Arenen über surf-polar-paper, das dafür erweitert wird (Abschnitt 6).
- Folia-Support ist nicht nötig (`foliaSupported(false)`), Schedulers trotzdem wie in surf-core über Bukkit-APIs.

## 4. Ansätze

**Arena-Reset** (entschieden: A)
- **A – surf-polar-paper erweitern (gewählt).** Neue API für temporäre Welten ohne Lock und Storage sowie Export der
  Template-Bytes. Schnell, nichts wird pro Match geschrieben, nach Crash bleibt nichts liegen. Kostet einen PR in
  surf-polar-paper.
- B – API wie sie ist: pro Match `createWorld` + `deleteWorld`. Sofort nutzbar, aber jedes Match schreibt die
  komplette Arena in den Storage und setzt einen Lock, nach Crash bleiben verwaiste Welten, und Template-Bytes lassen
  sich nicht auslesen.
- C – polarpaper direkt in surf-duels. Verworfen: baut Storage/Template-Logik doppelt.
- Ebenfalls verworfen: Schematics pasten (FAWE, begrenzte Plätze) und Block-Änderungen tracken (fehleranfällig bei
  Physik und Explosionen).

**Datenhaltung** (entschieden: Microservice wie surf-core). Die Alternative wäre surf-database direkt im Plugin
gewesen; der Microservice ist mehr Code, hält aber die Architektur einheitlich.

**Kits in Queues** (entschieden: nur Server-Kits). Spieler dürfen nur das Layout eines Server-Kits umsortieren.

## 5. Modulaufbau

Analog zu surf-core (`settings.gradle.kts` mit `dev.slne.surf.api.gradle.settings`, Version aus `gradle.properties`,
Gruppe `dev.slne.surf.duels`).

| Modul | Plugin-ID | Inhalt |
|---|---|---|
| `surf-duels-api` | `dev.slne.surf.api.gradle.core` | Öffentliche Typen und Events für andere Plugins (`DuelMatchEndEvent`, `Tier`, Lesezugriff auf Ratings) |
| `surf-duels-core:surf-duels-core-common` | `…core` | Domänenmodelle, RabbitMQ-Pakete, Elo-Berechnung, Tier-Logik, Service-Interfaces |
| `surf-duels-core:surf-duels-core-client` | `…core` | Service-Implementierungen, die per RabbitMQ den Microservice ansprechen, plus Caches |
| `surf-duels-paper` | `dev.slne.surf.api.gradle.paper-plugin` | Das Plugin: Lobby, Kit-Zone, Queues, Matches, Arenen, GUIs, Commands, Placeholders |
| `surf-duels-microservice` | `dev.slne.surf.api.gradle.standalone` / Microservice-Plugin | Tabellen, Repositories, Request-Handler, Elo-Verbuchung, Leaderboards |

Pakete: `dev.slne.surf.duels.api`, `.core.common`, `.core.client`, `.paper`, `.microservice`.

Patterns wie in surf-core:
- Services: Interface in core-common mit `requiredService<X>()` und `companion object : X by service`, Implementierung
  mit `@AutoService`.
- `PaperMain : SuspendingJavaPlugin`, `PaperBootstrap : PluginBootstrap`; top-level `val plugin`.
- Commands als top-level `commandTree`-Funktionen, Logik in `*CommandHandler`-Objekten, Permissions in einer
  `PermissionRegistry`.
- Listener als `object X : Listener`, registriert mit `.register()`.
- Microservice: `object XTable : …IdTable`, Repository-Objekte mit `suspendTransaction`, Request-Handler über
  `rabbitApi.registerRequestHandler`.
- `surfPaperPluginApi { serverDependencies { registerRequired("LuckPerms"); registerRequired("surf-polar-paper");
  registerRequired("MiniPlaceholders"); registerRequired("surf-rabbitmq-paper"); registerRequired("surf-core-paper") } }`.

## 6. Arenen

### 6.1 Erweiterung surf-polar-paper (eigener PR)

Zwei neue Funktionen in `SurfPolarPaperApi`:

```kotlin
/** Lädt eine Welt nur in den Speicher: kein Lock, kein Storage, keine Autosaves.
 *  unloadWorld/close verwerfen sie immer ohne zu speichern; save() wirft. */
suspend fun createTemporaryWorld(
    gameModeIdentifier: String,
    polarBytes: ByteArray,
    worldVersion: Int? = null
): SurfWorld

/** Liefert die gespeicherten Polar-Bytes einer Welt aus dem Storage (Template-Export). */
suspend fun readWorldBytes(worldUuid: UUID, gameModeIdentifier: String): ByteArray
```

`SurfWorld` bekommt `val temporary: Boolean`. Beim Schließen der Instanz und beim Server-Stop werden temporäre Welten
nur entladen, nie gespeichert. Der PR enthält Tests im bestehenden Integration-Test-Modul.

### 6.2 Templates und Metadaten

- Jede Arena ist eine normale Polar-Welt im Gamemode `duels-arena-template` (in surf-polar-paper gespeichert).
- Metadaten liegen in der DB (`duels_arena`): ID, Anzeigename, Icon, Template-World-UUID, Spawn 1, Spawn 2,
  Zuschauer-Spawn, Bounds (Cuboid), Mindest-Y (darunter = Tod), Tags (z.B. `crystal`, `build`, `sword`), aktiviert,
  `templateRevision`.
- Admin-Workflow: `/duels arena create <id>` erzeugt eine leere Template-Welt bzw. `…import` aus einer
  vorhandenen Polar-Datei; `/duels arena edit <id>` lädt die Template-Welt, Builder bauen;
  `setspawn 1|2|spectator`, `pos1`/`pos2` (Bounds), `minY`, `tags add|remove`, `save` (speichert Welt + erhöht
  `templateRevision`), `enable|disable`.
- Template-Bytes werden in surf-duels pro Arena im RAM gecacht (Schlüssel: Arena-ID + `templateRevision`) und erst
  beim ersten Match geladen.

### 6.3 Arena pro Runde

1. Match fordert eine Arena an (gemäß Tags des Modus oder Auswahl im Challenge-GUI, sonst zufällig).
2. `createTemporaryWorld("duels-arena", bytes)` erzeugt eine Kopie; die Welt bekommt Gamerules aus dem Modus.
3. Nach der Runde: Spieler raus, `unloadWorld`. Für die nächste Runde wird eine neue Kopie erzeugt.
4. Ein Watchdog-Task entlädt temporäre Arena-Welten ohne aktives Match (Absicherung gegen Bugs).

Gleichzeitig laufende Matches sind nur durch RAM/CPU begrenzt; ein konfigurierbares Maximum (`maxConcurrentMatches`)
lässt überzählige Spieler in der Queue warten.

### 6.4 Schutz innerhalb der Arena

Die Kopie ist eine eigene Welt, trotzdem gilt alles nur innerhalb der Bounds:
- Abbauen/Bauen nur innerhalb der Bounds und nur, wenn der Modus es erlaubt (`allowBuild`, `allowBreak`). Optional
  nur selbst platzierte Blöcke abbaubar (`breakOnlyPlaced`, für Modi wie Sword).
- Explosionen (`EntityExplodeEvent`, `BlockExplodeEvent`): Blockliste auf Bounds filtern; `allowExplosions` pro Modus.
- Flüssigkeiten (`BlockFromToEvent`), Kolben (`BlockPistonExtend/RetractEvent`), Feuer (`BlockSpreadEvent`,
  `BlockBurnEvent`), Wachstum und Ähnliches werden außerhalb der Bounds gecancelt.
- Spieler unter `minY` oder außerhalb der Bounds: unter `minY` zählt als Tod, seitlich wird zurückgesetzt.

## 7. Modi und Server-Kits

Ein Modus (`DuelMode`) ist ein Server-Kit mit Regeln, verwaltet in der DB und per Admin-Command editierbar:
- ID, Anzeigename, Icon, Kit-Inhalt (Inventar, Rüstung, Offhand, Effekte), `rankedEnabled`, `unrankedEnabled`.
- Regeln: `allowBuild`, `allowBreak`, `breakOnlyPlaced`, `allowExplosions`, `naturalRegeneration`, `hunger`,
  Arena-Tags, `roundsToWin` (Default 1, z.B. 3 für First-to-3), Rundenzeitlimit (Default 10 min, danach gewinnt, wer
  mehr Leben hat).
- Admin: `/duels mode create <id>`, `/duels mode setkit <id>` (übernimmt das eigene Inventar), `/duels mode rule <id>
  <regel> <wert>`, `enable|disable`.

**Kit-Layout:** Spieler können pro Modus die Anordnung umsortieren (GUI mit dem Server-Kit, Items verschieben,
speichern). Gespeichert wird nur die Permutation der Slots; ändert ein Admin das Kit, verfällt das Layout
(Abgleich über eine `kitRevision`).

## 8. Eigene Kits und Kit-Zone

- Die Kit-Zone ist ein Cuboid in der Lobby-Welt (Config). Beim Betreten: Inventar leeren, Creative.
  Beim Verlassen, Disconnect oder Queue-Beitritt: Inventar leeren, Lobby-Hotbar neu setzen (Abschnitt 16),
  Adventure-Modus.
- In der Zone: kein Droppen, keine Item-Entities, keine Container-Interaktion, keine Spawn-Eggs-Nutzung; Herausfordern
  und Queues sind aus der Zone heraus gesperrt.
- Speichern: `/kit save <slot> [name]` oder ein GUI-Item ("Kit speichern") in der Zone, das die Slots zeigt. Laden zum
  Bearbeiten: `/kit load <slot>`, Löschen und Umbenennen im GUI.
- Ein eigenes Kit hat einen Basis-Modus. Der legt Regeln und Arena-Tags fest (z.B. "Crystal" → Explosionen erlaubt,
  Crystal-Arenen). Wird beim Speichern im GUI gewählt.
- Prüfung beim Speichern (nur vanilla-legal): keine Verzauberungen über Vanilla-Maximum, keine unpassenden
  Verzauberungen, keine Custom-Attribute/-NBT/Custom-Namen mit Formatierung, Stack-Größen ≤ Vanilla, Blacklist aus der
  Config (Command-Blöcke, Barrier, Structure-Blöcke, Spawn-Eggs, Debug-Stick, Knowledge-Book …). Verstöße werden
  aufgelistet, das Kit wird nicht gespeichert.
- Items werden mit Paper `ItemStack.serializeAsBytes` gespeichert (versionssicher über den DataFixer).
- Slot-Anzahl: höchste Zahl `n` aus `surf.duels.kits.slots.<n>`, Default 3 (Config). Sinkt die Anzahl (Premium
  abgelaufen), bleiben die Kits erhalten, aber Slots über dem Limit sind gesperrt (nicht wählbar, nicht
  überschreibbar, löschbar).

## 9. Rating, Tiers, Matchmaking

### 9.1 Werte pro Spieler und Modus
- `rankedElo` (sichtbar, Start 1000), `rankedGames`, `rankedWins`, `rankedLosses`.
- `hiddenMmr` für Unranked (Start 1000), unsichtbar.
- Winstreak: aktuelle und beste, nur Ranked, global und pro Modus.

### 9.2 Berechnung
Standard-Elo mit Erwartungswert `1 / (1 + 10^((Rb - Ra)/400))`. K-Faktor 40 während der Placement-Matches (erste 5
Ranked-Matches pro Modus), danach 24 (beides Config). Die Berechnung passiert im Microservice in einer Transaktion
zusammen mit dem Match-Eintrag, damit nichts doppelt oder halb verbucht wird. Unranked aktualisiert nur `hiddenMmr`
nach derselben Formel. Herausforderungen ändern weder Elo noch MMR (nur Statistik "Duels gespielt").

### 9.3 Tiers
Schwellen in der Config, z.B. LT3 < 900 ≤ LT2 < 1000 ≤ LT1 < 1100 ≤ MT3 < 1250 ≤ MT2 < 1400 ≤ MT1 < 1550 ≤ HT3 < 1750
≤ HT2 < 2000 ≤ HT1. Während der Placement-Matches gilt "Unplatziert". Es gibt ein Tier pro Modus und ein globales Tier
aus der globalen Elo (Durchschnitt der Ranked-Elo aller platzierten Modi).

### 9.4 Matchmaking
- Eine Queue pro Modus und Typ (Ranked/Unranked). Ein Spieler ist in höchstens einer Queue.
- Suchradius um die eigene Elo/MMR: Start ±50, alle 5 s +25, Ranked maximal ±400, Unranked nach 60 s unbegrenzt
  (Config).
- Gleiche Gegner direkt hintereinander in Ranked werden vermieden, solange andere passen (letzter Gegner gesperrt).
- Queue-Beitritt über Lobby-Hotbar-Items (GUI mit Modi) oder `/queue <modus> [ranked|unranked]`, `/queue leave`.

## 10. Herausforderungen

- Rechtsklick auf einen Spieler in der Lobby (nicht in der Kit-Zone) oder `/duel <spieler>` öffnet das GUI:
  1. Kit wählen: Server-Modi und die eigenen Kits.
  2. Optional Runden (1/3/5) und Arena (zufällig oder eine passende).
  3. Senden.
- Der Herausgeforderte bekommt eine Chat-Nachricht mit klickbarem [Annehmen]/[Ablehnen] (`/duel accept|deny
  <spieler>`), gültig 60 s. Bei eigenem Kit kann er vorher den Kit-Inhalt per Hover/Klick ansehen.
- Pro Paar gibt es höchstens eine offene Herausforderung; Spieler in Match/Queue/Kit-Zone können nicht herausgefordert
  werden. `/duel toggle` schaltet Herausforderungen ab.

## 11. Match-Ablauf

1. Match erstellen (Teams mit je einem Spieler), Arena-Kopie laden, Spieler aus der Queue nehmen.
2. Teleport zu den Spawns, Inventar = Kit (mit Spieler-Layout), voller Hunger/HP, Effekte gelöscht. Countdown 3 s mit
   Bewegungssperre.
3. Kampf. Tod = `PlayerDeathEvent` (Paper, cancellable) wird abgefangen: Runde verloren, Spieler wird Zuschauer bis
   Rundenende. Totems funktionieren normal. Kills durch Explosion, Fall, Void unter `minY` zählen.
4. Rundenende: Snapshot (Inventar, HP, Hunger, Effekte, Tränke übrig) beider Spieler. Bei `roundsToWin` > 1 neue
   Arena-Kopie, nächste Runde ab Schritt 2.
5. Matchende: Paper schickt das Ergebnis (Match-UUID, Typ, Modus, Teilnehmer, Gewinner-Team, Rundenstand) an den
   Microservice. Der Microservice ist maßgeblich: er rechnet Elo/MMR, verbucht alles in einer Transaktion und gibt
   die neuen Werte zurück. Die Match-UUID ist der Idempotenz-Schlüssel (doppelt gesendet = einmal verbucht). Ist der
   Microservice nicht erreichbar, legt Paper das Ergebnis in eine Outbox-Datei im Plugin-Ordner und sendet sie mit
   Backoff erneut (auch nach Neustart), bis sie bestätigt ist; der Spieler sieht "Elo wird nachgetragen". Chat-Nachricht mit Gewinner,
   Elo-Änderung, HP des Gewinners, klickbar [Inventar ansehen] je Spieler und [Rematch].
6. Spieler zurück in die Lobby (Lobby-Inventar), Arena entladen.

Sonderfälle:
- Disconnect oder `/leave` während des Matches = Aufgabe, zählt als Niederlage (Ranked mit Elo).
- Server-Stop/Crash: laufende Matches werden nicht gewertet.
- Unentschieden (Zeitlimit und gleiche HP, oder beide gleichzeitig tot): Runde wird wiederholt.

## 12. Extras

- **Spectaten:** `/spectate <spieler>` in Spectator-Mode in die Arena; die Spieler sehen eine Nachricht. Bei neuer
  Runde wird man mitgenommen, bei Matchende zurück in die Lobby. Permission-frei, abschaltbar pro Match über
  `/duel toggle spectate`.
- **Post-Match-Inventar:** Snapshots bleiben 5 Minuten im RAM. Klick öffnet ein Read-only-GUI (Inventar, Rüstung, HP,
  Hunger, Effekte, Restanzahl Heiltränke/Pearls). Nicht in der DB.
- **Match-Historie:** `/duels history [spieler]` zeigt die letzten 20 Matches im GUI: Gegner, Modus/Kit, Ranked/Unranked,
  Ergebnis, Runden, Elo-Änderung, Datum.
- **Rematch:** [Rematch] in der Endnachricht, 30 s gültig, schickt eine Herausforderung mit denselben Einstellungen.
  Gilt auch nach Queue-Matches, ist dann aber eine normale (ungewertete) Herausforderung.

## 13. Placeholders (MiniPlaceholders)

Audience-Placeholders (für TAB und Scoreboard):
- `<duels_tier>` / `<duels_tier:<modus>>` – formatiertes Tier (global bzw. pro Modus), z.B. farbiges `HT2`.
- `<duels_elo>` / `<duels_elo:<modus>>`, `<duels_wins>` / `<duels_wins:<modus>>`, `<duels_winstreak>`,
  `<duels_best_winstreak>`.

Globale Placeholders (Bestenlisten):
- `<duels_top_name:<kategorie>:<platz>>`, `<duels_top_value:<kategorie>:<platz>>`, Platz 1–10.
- Kategorien: `elo_global`, `elo_<modus>`, `wins`, `wins_<modus>`, `winstreak`, `best_winstreak`.
- Leere Plätze liefern einen konfigurierbaren Platzhalter (z.B. `-`).

Spielerwerte werden beim Join geladen und nach jedem Match aktualisiert; Bestenlisten werden alle 60 s vom
Microservice geholt (Config).

## 14. Daten (Microservice)

| Tabelle | Inhalt |
|---|---|
| `duels_mode` | Modus-Definition, Kit-Bytes, `kitRevision`, Regeln (JSON), Flags |
| `duels_arena` | Arena-Metadaten (6.2) |
| `duels_rating` | Spieler × Modus: Ranked-Elo, Spiele, Siege, Niederlagen, Hidden-MMR, Streak aktuell/beste |
| `duels_player_stats` | Spieler: globale Streak aktuell/beste, Duels gespielt, Toggles (Herausforderungen, Spectate) |
| `duels_custom_kit` | Spieler × Slot: Name, Icon, Basis-Modus, Item-Bytes, erstellt/geändert |
| `duels_kit_layout` | Spieler × Modus: Slot-Permutation, `kitRevision` |
| `duels_match` | ID, Typ (ranked/unranked/challenge), Modus bzw. Kit-Referenz, Arena, Start, Ende, Gewinner-Team, Rundenstand |
| `duels_match_participant` | Match × Spieler: Team, Elo vorher/nachher, MMR vorher/nachher |

RabbitMQ-Pakete (Request/Response, in core-common): Spielerdaten laden (Ratings, Stats, Kits, Layouts), Kit
speichern/löschen, Layout speichern, Match-Ergebnis verbuchen (liefert neue Werte zurück), Leaderboard abfragen,
Historie abfragen, Modi/Arenen laden und speichern.

## 15. Commands und Permissions

Spieler: `/duel <spieler>`, `/duel accept|deny <spieler>`, `/duel toggle [spectate]`, `/queue …`, `/leave`,
`/kit save|load|delete|list`, `/spectate <spieler>`, `/duels stats [spieler]`, `/duels history [spieler]`.

Admin (`surf.duels.admin.*`): `/duels mode …`, `/duels arena …`, `/duels reload`, `/duels rating reset <spieler>
[modus]`, `/duels match end <spieler>`.

Kit-Slots: `surf.duels.kits.slots.<n>`.

## 16. Lobby

- Eigene Welt, Adventure-Modus, kein Schaden, kein Hunger, Void → Spawn.
- Das Lobby-Inventar enthält nur Plugin-Items und wird nie gesichert, sondern immer neu aufgebaut: beim Join, beim
  Verlassen der Kit-Zone und nach jedem Match wird das Inventar geleert und die Hotbar neu gesetzt. Dadurch landen auch
  nach einem Crash keine Creative- oder Kit-Items in der Lobby.
- Hotbar: Ranked-Queue, Unranked-Queue, Kit-Layouts, eigene Kits, Stats/Historie. Während der Queue: "Queue verlassen".
- Rechtsklick auf Spieler = Herausforderung (Abschnitt 10).

## 17. Dem Builder überlassen

- GUI-Bibliothek: das, was surf-api bzw. die anderen surf-Paper-Plugins schon nutzen.
- Genaue Texte, Farben, Icons der GUIs und Nachrichten.
- Ob Caches in core-client Caffeine oder einfache Maps sind.
- Aufteilung der Admin-Commands in Unterbefehle im Detail.
- Reihenfolge: PR surf-polar-paper zuerst oder parallel; surf-duels kann bis dahin gegen die API mit einem
  Fallback (Option B) entwickelt werden, wenn das hilft.

## 18. Meine Entscheidungen (zur Prüfung)

Diese Punkte habe ich festgelegt, ohne dass wir sie besprochen haben:
1. Eigene Kits haben einen Basis-Modus, der Regeln und Arena-Pool bestimmt.
2. Herausforderungen ändern weder Elo noch Hidden-MMR.
3. Winstreak und "Siege"-Bestenliste zählen nur Ranked.
4. Globale Elo = Durchschnitt der platzierten Modi; TAB zeigt standardmäßig das globale Tier.
5. Elo-Formel (Start 1000, K 40/24, 5 Placements) und Matchmaking-Radius wie in 9.
6. Disconnect = Niederlage mit Elo-Verlust; Crash = keine Wertung.
7. Kits über dem Slot-Limit bleiben erhalten, sind aber gesperrt.
8. Post-Match-Inventar nur 5 Minuten im RAM, nicht in der DB.
9. Rundenzeitlimit 10 Minuten, Gleichstand → Runde wiederholen.
10. Der Microservice rechnet Elo; Match-UUID als Idempotenz-Schlüssel; Outbox-Datei auf Paper bei Ausfall.
11. Lobby-Inventar wird nie gesichert, sondern immer neu aufgebaut.
12. Bei Herausforderungen mit eigenem Kit bekommen beide Spieler exakt das Kit des Herausforderers, ohne Layout.
    Bei Server-Modi gilt jeweils das eigene Layout.
