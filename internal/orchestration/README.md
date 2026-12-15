# Orchestrierung: öffentliche Go-Schnittstellen

Dieses Paket führt einen vorgegebenen Aufgabenplan über die Agentenlaufzeit
aus. Es erstellt selbst keinen Plan und ruft keinen Manager auf. Manuell
gesetzter Aufgabenkontext und Resultate direkter Abhängigkeiten werden an
die jeweilige Aufgabe weitergegeben. Automatische Kontextvorbereitung und
Repository Intelligence sind in diesem Stand nicht angebunden.

## Dateien und Ablauf

| Datei | Aufgabe |
|---|---|
| [plan.go](plan.go) | Aufgabenplan, Validierung und Teamprüfung |
| [policy.go](policy.go) | Rollenbudgets, Gesamtbudget, Parallelität und Wiederholungen |
| [orchestrator.go](orchestrator.go) | Aufgaben starten, Zustandswechsel und Ergebnisse verarbeiten |
| [run.go](run.go) | Lauf-/Aufgabenstatus und Speicherschnittstelle |

1. `ExecutionPlan.Validate` prüft den Plan, bevor irgendeine Aufgabe startet.
2. Bei `Policy.FixedTeam` folgt die Prüfung auf einen Coder-Auftrag und einen davon abhängigen Tester-Auftrag.
3. Startbereite Aufgaben erhalten ein Budget, ihre Fakten und Ergebnisse ihrer direkten Abhängigkeiten.
4. Ein Worker bearbeitet jede gestartete Aufgabe. Schreibende oder ausführende Rollen laufen einzeln.
5. Fehlgeschlagene oder blockierte Aufgaben führen zum Überspringen ihrer abhängigen Aufgaben.
6. Der Orchestrator liefert den Lauf mit Zuständen, letzten Ergebnissen und gesamtem gemeldetem Tokenverbrauch.

## Orchestrator und Worker

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `orchestration.New` | `New(worker Worker, roles []agents.Role, policy Policy, store Store) *Orchestrator`: registriert Rollen nach Namen; doppelte Namen werden durch den letzten Eintrag ersetzt. `MaxParallel < 1` wird auf 1 gesetzt. `store` darf nil sein; der Worker muss verwendbar sein. |
| `orchestration.Orchestrator.Run` | `Run(ctx context.Context, plan ExecutionPlan) (Run, error)`: validiert und führt den Plan aus. Ungültige Pläne starten keine Aufgaben. Ein Fehler beim Speichern wird mit dem bis zum Ende bearbeiteten Lauf zurückgegeben. |
| `orchestration.Orchestrator.Policy` | `Policy() Policy`: gibt die konfigurierte Policy als Wert zurück; enthaltene Maps werden nicht tief kopiert. |
| `orchestration.Orchestrator.Roles` | `Roles() map[string]agents.Role`: liefert die interne Rollenmap, keine Kopie. Nicht während eines Laufs verändern. |
| `orchestration.Worker.Run` | `Run(ctx context.Context, task agents.Task) agents.Outcome`: bearbeitet eine Aufgabe. `*agents.Runtime` implementiert die Schnittstelle. |

`orchestration.Orchestrator` besitzt diese öffentlichen Felder:

| Feld | Bedeutung |
|---|---|
| `OnTask func(task TaskRun)` | Optionaler synchroner Callback nach einem Zustandswechsel und dem zugehörigen Speicherversuch. |
| `ArchitectureTests []string` | Optional benannte Testklassen des Projekts; werden jeder Agentenaufgabe übergeben. Dies aktiviert keine Architekturanalyse. |

Die Konfiguration während eines Laufs nicht ändern. Die Exklusivität gilt
innerhalb eines einzelnen `Run`-Aufrufs, nicht über mehrere gleichzeitig
gestartete Läufe auf demselben Projekt hinweg.

## Aufgabenpläne

`orchestration.ExecutionPlan` besitzt `Summary string` und
`Tasks []PlannedTask`. Die Zusammenfassung wird gespeichert, aber nicht
als zusätzliche Aufgabenanweisung ausgewertet.

`orchestration.PlannedTask` enthält:

| Feld | Typ und Bedeutung |
|---|---|
| `ID`, `Role`, `Goal` | `string`: eindeutige Kennung, registrierter Rollenname und Auftrag. |
| `Context` | `string`: optionaler Aufgabenkontext. |
| `DependsOn` | `[]string`: Kennungen der Aufgaben, deren Bearbeitung zuerst erfolgreich abgeschlossen sein muss. |
| `Facts` | `agents.Facts`: Dateien, Aufrufer, Schnittstellen und relevante Tests. |
| `ExpectedOutput` | `agents.ExpectedOutput`: erwartete Tests für den Agenten. Keine unabhängige Ergebnisverifikation. |

| Methode | Signatur und Verhalten |
|---|---|
| `orchestration.ExecutionPlan.Validate` | `Validate(roles map[string]bool) error`: prüft mindestens eine Aufgabe, vorhandene/eindeutige IDs, bekannte Rollen, nicht-leere Ziele, existierende Abhängigkeiten und Selbstabhängigkeiten. Gibt gesammelte Probleme zurück; erst ohne diese Probleme folgt die Zyklusprüfung. |
| `orchestration.ExecutionPlan.CheckTeam` | `CheckTeam(coder, tester string) error`: verlangt genau eine Aufgabe jeder der beiden Rollen und eine direkte Abhängigkeit des Testers vom Coder. Andere Rollen werden durch diese Prüfung nicht ausgeschlossen. Sie ersetzt `Validate` nicht. |

Die Reihenfolge im Plan muss nicht bereits der Abhängigkeitsreihenfolge
entsprechen. Startbereite Aufgaben werden in Planreihenfolge betrachtet.
Eine wegen Exklusivität wartende Aufgabe kann dabei spätere Aufgaben
ebenfalls warten lassen. Ergebnisse direkter Abhängigkeiten werden als
JSON-Text zum Kontext hinzugefügt; transitiv abhängige Ergebnisse werden
nicht automatisch vollständig zusammengetragen.

## Policy und Grenzen

`orchestration.Policy` besitzt:

| Feld | Bedeutung |
|---|---|
| `Budgets map[string]agents.Budget` | Budget je Rollenname. |
| `DefaultBudget agents.Budget` | Budget für Rollen ohne eigenen Eintrag. |
| `MaxRunTokens int` | Bei positivem Wert Gesamtbudget für neue Eingabe- und Ausgabetokens. Bereits gemeldeter Verbrauch verringert das Budget weiterer Aufgaben; ohne Rest werden sie übersprungen. |
| `MaxParallel int` | Höchstzahl gleichzeitig laufender Aufgaben ohne `write`-/`execute`-Fähigkeit. Mindestens 1 nach Konstruktion. |
| `Retries int` | Anzahl zusätzlicher Versuche bei `agents.StatusFailed`. Andere Endzustände und blockierte Resultate werden nicht wiederholt. |
| `FixedTeam bool` | Aktiviert die Coder-/Tester-Teamprüfung. |
| `CoderRole`, `TesterRole` | Namen der Teamrollen; leer verwendet die Namen aus `agents.Coder` und `agents.Tester`. |

`orchestration.Policy.Team() (coder, tester string)` liefert die
konfigurierten beziehungsweise standardmäßigen Teamrollennamen.

`orchestration.DefaultPolicy` ist eine exportierte Variable:

| Einstellung | Standard |
|---|---|
| Coder-Budget | 40 Schritte, 150.000 Tokens, 30 Minuten |
| Tester-Budget | 25 Schritte, 100.000 Tokens, 30 Minuten |
| Sonstige Rollen | 20 Schritte, 100.000 Tokens, 20 Minuten |
| Gesamtbudget | 500.000 Tokens |
| Parallelität | 2 |
| Wiederholungen | 1 zusätzlicher Versuch |
| Festes Team | aktiviert, Coder und Tester |

`New` setzt nicht automatisch die komplette `DefaultPolicy` ein: Für
diese Vorgaben muss sie ausdrücklich übergeben werden. Eine Kopie der
Policy teilt zunächst die `Budgets`-Map; vor Änderungen an einer
unabhängigen Konfiguration eine eigene Map anlegen.

Das Gesamtbudget ist keine harte Obergrenze: Verbrauch wird erst beim
Abschluss eines Workers angerechnet. Gleichzeitig laufende Aufgaben können
denselben verbleibenden Spielraum erhalten. Auch die Agentenlaufzeit prüft
Tokens erst nach Modell- und Werkzeugaufrufen. Für Rollenbudgets gilt
`MaxTokens == 0` als unbegrenzt beziehungsweise durch das Gesamtbudget
begrenzt; negative Werte werden hier nicht korrigiert.

Wiederholungen starten die Aufgabe neu, ohne Gesprächsfortsetzung. Bereits
geschriebene Dateien werden nicht zurückgesetzt. Frühere Versuche zählen
weiter zum Gesamtverbrauch; `TaskRun.Outcome` enthält nur den letzten Versuch.
Bei einem erneuten Start kann dieser Eintrag bis zum nächsten Abschluss
noch das vorige Ergebnis enthalten.

## Parallelität und Abbruch

Rollen mit `agents.Role.ChangesProject() == true` (Fähigkeit `write` oder
`execute`) laufen innerhalb des Plans exklusiv. Somit laufen auch Coder
und Tester nacheinander. Benutzerdefinierte Leserollen müssen explizite
`read`-Fähigkeiten erhalten: Eine leere Fähigkeitsliste bedeutet im
Werkzeugkatalog alle Werkzeuge, wird vom Scheduler aber nicht als
schreibend oder ausführend erkannt.

Bei abgebrochenem Kontext startet der Scheduler keine weiteren Aufgaben.
Er wartet auf die bereits laufenden Worker und markiert ausstehende Aufgaben
als abgebrochen. Worker müssen den Kontext selbst beachten; ignorieren sie
ihn, kann `Run` weiter warten. Es gibt keinen zusätzlichen Gesamtzeit-Timer.

## Lauf- und Aufgabenstatus

`orchestration.Run` enthält `ID string`, `Plan ExecutionPlan`,
`Status RunStatus`, `Tasks []TaskRun`, `Usage llm.Usage`,
`Started time.Time` und `Ended time.Time`. Aufgaben bleiben in Planreihenfolge.
Die ID wird aus der lokalen Uhrzeit mit Millisekunden erzeugt und ist
keine garantierte global eindeutige Kennung.

| `orchestration.RunStatus`-Konstante | Bedeutung |
|---|---|
| `orchestration.RunRunning` | `running`: Lauf wird bearbeitet. |
| `orchestration.RunSucceeded` | `succeeded`: alle Aufgaben sind als abgeschlossen eingestuft. |
| `orchestration.RunIncomplete` | `incomplete`: mindestens eine Aufgabe fehlgeschlagen oder übersprungen. |
| `orchestration.RunCancelled` | `cancelled`: der Laufkontext wurde abgebrochen. |

`orchestration.TaskRun` enthält `ID string`, `Role string`,
`State TaskState`, `Reason string`, `Attempts int`,
`Budget agents.Budget`, `Outcome *agents.Outcome`,
`Started time.Time` und `Ended time.Time`. Budget und Zeiten beziehen sich
auf den zuletzt gestarteten beziehungsweise abgeschlossenen Versuch.

| `orchestration.TaskState`-Konstante | Bedeutung |
|---|---|
| `orchestration.TaskPending` | `pending`: wartet auf Start oder Wiederholung. |
| `orchestration.TaskRunning` | `running`: Worker läuft. |
| `orchestration.TaskSucceeded` | `succeeded`: Worker meldet `finished` und kein Rollenresultat `blocked`. |
| `orchestration.TaskFailed` | `failed`: Worker blockiert, scheitert oder endet durch Verweigerung/eine Grenze. |
| `orchestration.TaskSkipped` | `skipped`: Abhängigkeit nicht erfolgreich oder Gesamtbudget verbraucht. |
| `orchestration.TaskCancelled` | `cancelled`: durch den Laufkontext abgebrochen. |

**Abgeschlossen bedeutet nicht fachlich erfolgreich:** Ein Tester mit
`Outcome.Status == agents.StatusFinished` und Rollenresultat
`status: failed` wird als `TaskSucceeded` eingestuft. Der Bericht bleibt
unverändert erhalten, und nachfolgende Aufgaben dürfen starten.
Testergebnisse deshalb zusätzlich über `agents.ResultStatus`,
`agents.ResultFailures` und den Bericht auswerten.

## Speicherung

`orchestration.Store.Save(run Run) error` ist die optionale Schnittstelle
zum Speichern. `nil` im Konstruktor deaktiviert Speicherung.
Die konkrete JSON-Dateispeicherung implementiert
[runstore](../persistence/runstore/README.md). Dazu
`runstore.New("runs")` als Store an den Konstruktor übergeben.

Gespeichert wird am Anfang, nach Aufgaben-Zustandswechseln und am Ende.
Der erste Speicherfehler wird vermerkt und am Ende zurückgegeben; die
Aufgabenbearbeitung läuft weiter. Der übergebene Wert enthält weiterhin
Slices, Maps und Zeiger auf Laufdaten. Ein Store, der spätere unabhängige
Snapshots im Speicher behalten möchte, muss sie selbst kopieren oder
serialisieren. Das Interface allein bietet keinen Wiederaufnahme-Mechanismus.

## Beispiel

Mit einem bereits konfigurierten Modell und einem Workspace:

```go
runtime := agents.New(model, toolset.ForProject(workspace))
runner := orchestration.New(
    runtime, []agents.Role{agents.Coder, agents.Tester},
    orchestration.DefaultPolicy, nil,
)
plan := orchestration.ExecutionPlan{
    Summary: "Änderung bearbeiten und prüfen",
    Tasks: []orchestration.PlannedTask{
        {ID: "code", Role: "coder", Goal: "Bearbeite die konkret beschriebene Änderung."},
        {ID: "test", Role: "tester", Goal: "Prüfe die Änderung.", DependsOn: []string{"code"},
            ExpectedOutput: agents.ExpectedOutput{Tests: []string{"OrderTest"}}},
    },
}
run, err := runner.Run(ctx, plan)
// err, run.Status und die einzelnen Outcome.Result-Berichte prüfen.
```

Die Importe lauten `multi_agent/internal/agents`,
`multi_agent/internal/tools/toolset` und `multi_agent/internal/orchestration`.
Der Testname muss zum jeweiligen Projekt passen. Diese Bibliotheksanbindung
zeigt einen direkt vorgegebenen Plan. Für die modellgestützte Planung und
Reparatur verbindet der [Manager](../manager/README.md) diese Orchestrierung
mit der vorhandenen Agentenlaufzeit.

## Prüfung

```powershell
go test ./internal/orchestration/... -count=1 -v
go test ./...
go vet ./...
```

Tests verwenden simulierte Worker und Modellantworten. Sie prüfen unter
anderem Planvalidierung, Teamstruktur, Reihenfolge, Kontext-/Faktenübergabe,
übersprungene Abhängigkeiten, Wiederholungen, Budgets, Parallelität,
Abbruch, Speicherfehler und die Anbindung an die echte Agentenlaufzeit.
Der simulierte Modelllauf testet die Übergabe und Ergebnisverarbeitung;
er führt keine tatsächliche Codeänderung oder Projektprüfung durch.
