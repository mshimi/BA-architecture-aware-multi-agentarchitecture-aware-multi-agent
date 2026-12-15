# Laufspeicherung: öffentliche Go-Schnittstellen

Quelle: [runstore.go](runstore.go). Import:
`multi_agent/internal/persistence/runstore`.

Das Paket speichert den aktuellen Zustand eines Orchestrierungslaufs
und die Gespräche seiner Aufgaben als JSON-Dateien. Es implementiert
`orchestration.Store`. Es erzeugt keine Aufgaben und führt sie nicht aus.

## Öffentliche API

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `runstore.Store` | Speichert intern den Zielordner; keine exportierten Felder. Implementiert `orchestration.Store`. |
| `runstore.New` | `New(folder string) *Store`: erzeugt einen Store. Prüft den Ordner nicht und legt ihn noch nicht an. Relative Pfade beziehen sich bei Verwendung auf das aktuelle Arbeitsverzeichnis. |
| `runstore.Store.Save` | `Save(run orchestration.Run) error`: legt den Laufordner an, schreibt zuerst `run.json` und danach vorhandene Aufgabengespräche. Gibt den ersten Fehler zurück. |
| `runstore.Store.Load` | `Load(runID string) (orchestration.Run, error)`: liest und dekodiert `run.json`. Lädt die separaten Gesprächsdateien nicht. Dateifehler werden direkt, JSON-Dekodierungsfehler mit Laufkennung zurückgegeben. |

`Load` prüft keine fachliche Gültigkeit des Plans oder seiner Ergebnisse.
Bei einem Fehler ist der zurückgegebene Lauf nicht als vollständig geladen
zu behandeln. Fehlende JSON-Felder behalten ihre Nullwerte.

## Dateiformat

Beispiel bei `runstore.New("runs")`:

```text
runs/
└── <Lauf-ID>/
    ├── run.json
    ├── <Aufgaben-ID>.messages.json
    └── …
```

- `run.json` enthält den serialisierten `orchestration.Run`: Plan, Aufgabenstatus, letzte Ergebnisse, Versuche, Budgets, Tokenverbrauch und Zeitangaben.
- `<Aufgaben-ID>.messages.json` enthält `[]llm.Message` aus `TaskRun.Outcome.Messages`. Nur Aufgaben mit nicht-nil `Outcome` und einem nicht-leeren Gespräch werden geschrieben.
- Gespräche sind über das bestehende JSON-Tag aus `Outcome` und damit aus `run.json` ausgeschlossen.

Erneutes Speichern derselben Kennungen überschreibt die jeweiligen Dateien.
Es entsteht keine Versionshistorie. Eine ältere Gesprächsdatei wird nicht
gelöscht, wenn ein späterer Aufgabenzustand kein Gespräch mehr enthält.
Die Dateien enthalten Gesprächsinhalte einschließlich der darin vorhandenen
Werkzeugantworten; der Store nimmt keine zusätzliche Filterung vor.

Die Implementierung setzt vertrauenswürdige, dateinamengeeignete Lauf- und
Aufgabenkennungen voraus. Sie prüft weder leere Kennungen noch Pfadseparatoren
oder `..`-Segmente. Die Kennungen daher nicht als beliebige Pfade verwenden.

## Schreibverhalten und Grenzen

JSON wird eingerückt formatiert. Jede Datei wird zunächst als `<Datei>.tmp`
geschrieben und anschließend mit `os.Rename` auf den Zielnamen umbenannt.
Der gesamte Lauf wird dabei nicht als gemeinsame Transaktion gespeichert:
Scheitert beispielsweise eine Gesprächsdatei, kann `run.json` bereits
aktualisiert sein. Es gibt weder Rollback noch eine Zusicherung gegen
Datenverlust bei Stromausfall. Bei Schreib-/Umbenennungsfehlern können
temporäre Dateien übrig bleiben.

Der Store synchronisiert keine parallelen Schreibzugriffe auf denselben
Lauf. Dafür verwenden Aufrufe dieselben Dateinamen und `.tmp`-Pfade.
Ein Store ersetzt auch keine automatische Wiederaufnahme: `Load` liefert
Daten, setzt aber weder Agentengespräche noch den Scheduler fort.

## Anbindung an die Orchestrierung

Mit einem bereits erzeugten Worker und einem Aufgabenplan:

```go
store := runstore.New("runs")
runner := orchestration.New(
    worker, []agents.Role{agents.Coder, agents.Tester},
    orchestration.DefaultPolicy, store,
)
run, err := runner.Run(ctx, plan)
if err != nil {
    return err
}
saved, err := store.Load(run.ID)
// err, saved.Status und die Ergebnisberichte der Aufgaben auswerten.
```

Zusätzlich importieren: `multi_agent/internal/agents` und
`multi_agent/internal/orchestration`. Die Speicherung erfolgt durch den
Orchestrator am Anfang, nach Zustandswechseln und am Ende. Speicherfehler
stoppen dort nicht die Aufgabenbearbeitung; der erste Fehler wird am Ende
zusammen mit dem Lauf zurückgegeben.

Die CLI `cmd/toolcall` verwendet diesen Store nicht automatisch.
Der Ordner `/runs/` im Repository-Stamm ist bereits durch `.gitignore`
ausgeschlossen. Andere Speicherorte fallen nicht automatisch unter
diese Regel.

## Prüfung

```powershell
go test ./internal/persistence/runstore -count=1 -v
go test ./...
go vet ./...
```

Der unverändert übernommene [Test](runstore_test.go) verwendet `t.TempDir()`.
Er prüft wiederholtes Speichern, Laden von Laufdaten, die separate
Gesprächsdatei und das Fehlen von `run.json.tmp` nach erfolgreichem Speichern.
Er prüft keine parallelen Zugriffe, Fehler beim Schreiben oder Wiederaufnahme.
Es werden weder vorhandene Laufdaten übernommen noch Modell-APIs aufgerufen.
