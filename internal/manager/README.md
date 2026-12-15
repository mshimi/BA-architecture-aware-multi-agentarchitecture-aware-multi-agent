# Manager: Planung, Coder und Tester

Das Paket `internal/manager` verbindet die vorhandene Agentenlaufzeit mit der
Orchestrierung. Es übernimmt und adaptiert die Manager-Implementierung aus
`multi_agent` für den Baseline-Ablauf.

## Ablauf

1. `Handle` erstellt einen Planungsauftrag für den Manager.
2. Der Manager darf mit den allgemeinen Lesewerkzeugen Dateien untersuchen,
   suchen und Git-Informationen lesen. Er hat weder Schreib- noch Ausführungsrechte.
3. Sein `finish`-Ergebnis wird durch JSON-Schema und fachliche Prüfungen validiert.
   Fehler erhält das Modell innerhalb seines Planungsbudgets zur Korrektur zurück.
4. Der Orchestrator führt den Coder aus und danach den abhängigen Tester.
   Dateien, Kontext, erwartete Tests und Coder-Ergebnis werden weitergegeben.
5. Der Manager bewertet die Aufgabenstatus und die strukturierten Testberichte.
   Ein abgeschlossener Tester-Auftrag mit Status `failed` gilt als Reparaturbedarf.
6. Standardmäßig ist eine Reparaturrunde erlaubt. Sie arbeitet auf dem bereits
   veränderten Projektstand. Änderungen werden nicht zurückgenommen.

Die Rollen Coder und Tester kommen aus `internal/agents`; sie werden hier
nicht dupliziert. Details stehen in der [Agenten-README](../agents/README.md)
und der [Orchestrierungs-README](../orchestration/README.md).

## Öffentliche Schnittstellen

| Schnittstelle | Verwendung |
|---|---|
| `RoleName` | Rollenname `manager`, etwa für rollenabhängige Modelleinstellungen. |
| `Mode`, `ModeBaseline` | Kennzeichnen den unterstützten Modus `baseline`. Andere Werte werden vor der Planung abgelehnt. |
| `UserTask` | Enthält `ID` und die Aufgabenbeschreibung `Description`. |
| `Runner.Run(ctx, task) agents.Outcome` | Führt einen Planungsauftrag aus. `*agents.Runtime` implementiert diesen Port. |
| `Executor.Run(ctx, plan) (orchestration.Run, error)` | Führt den geprüften Arbeitsplan aus. |
| `Executor.Roles() map[string]agents.Role` | Liefert die verfügbaren Worker-Rollen für Planung und Validierung. |
| `Executor.Policy() orchestration.Policy` | Liefert die Teamstruktur und Ausführungsbudgets. |
| `New(runner, executor, config) *TeamManager` | Verbindet Manager-Laufzeit, Executor und Konfiguration. |
| `TeamManager.Handle(ctx, task) Report` | Plant, führt aus, bewertet und repariert bis zur konfigurierten Grenze. |
| `TeamManager.OnPlan func(PlanResponse)` | Optionaler Callback vor jeder Planausführung, etwa für eine Anzeige. |
| `Project.Java() bool` | Aktiviert die Prüfung vollständig qualifizierter Java-/Kotlin-Testnamen. |
| `Project.IsFile(path) (found bool, refused string)` | Prüft Existenz und Zulässigkeit eines relativen Dateipfads. |
| `Report.PlannedFiles() []string` | Listet die in allen Plänen genannten Dateipfade und Verschiebeziele; Duplikate bleiben erhalten. |
| `Prompts() []agents.Prompt` | Gibt Anweisungen, Entscheidungsregel, Beispielnachrichten und Planschema zur Einsicht zurück. |

`*orchestration.Orchestrator` implementiert `Executor`.
Runner und Executor müssen gültige Instanzen sein. Ein eigener Runner muss wie
die Agentenlaufzeit das Ergebnisschema und `Role.Check` anwenden, bevor er einen
Plan als abgeschlossen zurückgibt. `New` ergänzt keine fehlenden Standardwerte;
für die übliche Konfiguration eine Kopie von `DefaultConfig` verwenden.

## Konfiguration

| Feld | Bedeutung und Standard |
|---|---|
| `Mode` | `ModeBaseline`. |
| `Budget` | Pro Planung: 25 Modellaufrufe, 100.000 gezählte Tokens, 15 Minuten. |
| `MaxRepairs` | `1`; `0` deaktiviert Reparaturen, negative Werte sind ungültig. |
| `ArbiterAllowance` | Nach einer Rückfragerunde zusätzlich 5 Modellaufrufe und 20.000 Tokens; Zeitlimit 5 Minuten. |
| `Project` | Optionaler Adapter zur Prüfung von Dateien und Tests; siehe unten. |
| `ArchitectureTests` | Namen vorhandener Architekturtests des untersuchten Projekts. Keine Architekturwerkzeuge. |
| `OwnFiles` | Optionaler Callback für vom Team neu erstellte Dateien; standardmäßig `nil`, jede gemeldete Testfehlfunktion zählt. |

Ein Reparaturplan erhält ein neues Planungsbudget; seine Worker erhalten die
Budgets der Orchestrierung. Es gibt hier kein zusätzliches gemeinsames Tokenlimit
über sämtliche Planungen und Reparaturrunden. Ein äußerer Context kann den
Gesamtvorgang zeitlich begrenzen. `Report.Usage` summiert Planung, Arbiter-Fortsetzung
und Worker. Die Grenzen der Agentenbudgets sind in der Agenten-README beschrieben.

`OwnFiles` übernimmt die optionale Auswertungsregel des Quellprojekts:
Fehlgeschlagene Tests, deren einfacher Klassenname zu einer genannten neuen Datei
passt, werden unter `OwnTestFailures` vermerkt und lösen keine Reparatur aus.
Dadurch kann `done` trotz solcher Fehler entstehen. Ohne diesen Callback zählt
jeder gemeldete Fehler. Der Namensabgleich ist für Testklassen ausgelegt und ist
kein allgemeiner Nachweis der Herkunft eines Go-Tests.

## Plan und Validierung

`PlanResponse` enthält `Interpretation`, das eingebettete `Impact`,
`Tasks`, `Assumptions` und `UnresolvedQuestions`.
Die Impact-Felder `modules`, `files` und `tests` liegen im JSON auf der obersten
Ebene. `modules` ist erforderlich; fehlende Datei- und Testlisten werden aus
den Aufgaben abgeleitet.

Jeder `PlannedTask` trägt `ID`, `Role`, `Goal`, optional `Context`,
`DependsOn`, `Facts` und `ExpectedOutput`.
Die Fakten beschreiben Dateien samt Operation, Aufrufer, Schnittstellen und
erreichende Tests. `ExpectedOutput` nennt Tests und die Anforderung
`ModularityTests`.

Geprüft werden unter anderem:

- bekannte Rollen, eindeutige Aufgaben und gültige, kreisfreie Abhängigkeiten;
- mit `DefaultPolicy.FixedTeam`: genau ein Coder-Auftrag und ein davon abhängiger
  Tester-Auftrag; die vorhandene Teamprüfung verbietet zusätzliche andere Rollen nicht;
- benannte Coder-Dateien und erwartete Tester-Prüfungen;
- relative Einzelpfade, passende Verschiebeziele und, mit Project-Adapter,
  vorhandene Dateien beziehungsweise noch nicht vorhandene Neuanlagen;
- vollständig qualifizierte Java-Testklassen oder Go-Testfunktionen.

Ohne `Project` wird keine Dateiexistenz geprüft und für Testnamen Java angenommen.
Für Go daher einen Adapter mit `Java() == false` übergeben.
Der Adapter sollte Pfade über `tools.Workspace.Resolve` prüfen und Dateifehler
über `refused` zurückgeben; die reine Planform-Prüfung ersetzt diese Prüfung nicht.
Ein Beispieladapter steht in `integration_test.go`.

`ArchitectureTests` erkennt konfigurierte Klassennamen in Testlisten und faltet
sie in `ModularityTests`. Dieselben Namen müssen auch auf
`orchestrator.ArchitectureTests` gesetzt werden, damit Worker sie erhalten.
Repository Intelligence, vorbereitete RI-Kontexte und Architecture Gate sind
in dieser Paketversion nicht angebunden.

## Rückfragen und Arbiter

Enthält der erste Plan keine Aufgaben, muss er offene Fragen nennen.
Der Arbiter ist eine feste Textantwort mit derselben Entscheidungsregel, die
bereits in den Manager-Anweisungen steht. Er ruft kein eigenes Modell auf.
Der Manager setzt sein Gespräch mit Restbudget plus `ArbiterAllowance` fort.

Fragt er erneut ohne Aufgaben, endet der Bericht als `escalated`.
Fragen ohne Aufgaben während einer Reparatur führen zu `failed`.
Enthält ein Plan Aufgaben und zusätzliche Fragen, läuft er; die Fragen werden
als `OpenQuestions` protokolliert. Das Paket bietet keine interaktive
Freigabeoberfläche. Auch `OnPlan` ist ein Benachrichtigungs-Callback.

## Ergebnisbericht und Speicherung

| Status | Bedeutung |
|---|---|
| `StatusDone` / `done` | Der letzte Lauf ist abgeschlossen und meldet keine gezählten Testfehler. |
| `StatusFailed` / `failed` | Planung, Ausführung oder Speicherung scheiterte, wurde abgebrochen oder blieb nach den Reparaturen erfolglos. |
| `StatusEscalated` / `escalated` | Nach der einmaligen Arbiter-Antwort liegen weiterhin nur Fragen vor. |

`Report` enthält `Task`, `Mode`, `Status`, `Plans`, `Planning`, `Runs`,
`Questions`, `Arbitrated`, `Arbitration`, `OpenQuestions`, `Problem`,
`Usage` und `OwnTestFailures`.
`QuestionRound` ordnet eine Fragenliste ihrer Runde zu.

Fehler des Executors werden im Bericht erhalten und lösen keine neue
Code-Reparatur aus. Ein bereits ausgeführter Lauf bleibt im Bericht, auch wenn
seine Speicherung fehlschlug. Ein Executor ohne Lauf und ohne Fehler wird als
fehlerhaft behandelt.

`done` bewertet die Worker-Berichte; es ist keine unabhängige Prüfung, dass das
Modell alle erforderlichen Tests tatsächlich ausgeführt hat.
Die Tester-Rolle besitzt keine direkten Schreibwerkzeuge, kann über ihre
Ausführungsrechte jedoch schreibende Befehle ausführen. Sie ist keine
schreibgeschützte Sandbox.

Der vorhandene [Runstore](../persistence/runstore/README.md) speichert die
Orchestrierungsläufe und Worker-Gespräche, wenn er dem Orchestrator übergeben wird.
Der gesamte Manager-Bericht und seine Planungsgespräche werden dadurch nicht
automatisch gespeichert. Dafür müsste der Aufrufer eine Speicherung ergänzen.
`Handle` startet jedes Mal eine neue Bearbeitung; es setzt keinen gespeicherten
Lauf fort.

## Verwendung

Mit bereits konfiguriertem Modell, Workspace und Project-Adapter:

```go
runtime := agents.New(model, toolset.ForProject(workspace))
executor := orchestration.New(
    runtime,
    []agents.Role{agents.Coder, agents.Tester},
    orchestration.DefaultPolicy,
    runstore.New("runs"),
)
config := manager.DefaultConfig
config.Project = projectAdapter
team := manager.New(runtime, executor, config)

report := team.Handle(ctx, manager.UserTask{
    ID: "task-1",
    Description: "Die konkret beschriebene Änderung durchführen und prüfen.",
})
// report.Status, report.Problem und die Worker-Berichte auswerten.
```

Importpfade: `multi_agent/internal/agents`, `multi_agent/internal/manager`,
`multi_agent/internal/orchestration`, `multi_agent/internal/tools/toolset`
und `multi_agent/internal/persistence/runstore`.
`model`, `workspace`, `projectAdapter` und `ctx` stellt der Aufrufer bereit.
Das Beispiel verbindet Go-Pakete. Der [CLI-Einstieg](../../cmd/agentic-se/README.md)
startet diese Komponenten gemeinsam und speichert zusätzlich den Manager-Bericht
und die Planungsgespräche. `cmd/toolcall` bleibt ein Werkzeugprogramm.

## Prüfung

```powershell
go test ./internal/manager -count=1 -v
go test ./...
go vet ./...
```

Die Pakettests prüfen Planung, Validierung, Rückfragen, Reparaturgrenzen,
Ergebnisberichte und Fehlerweitergabe.
Der Integrationstest verbindet echten Manager, Agentenlaufzeit, Werkzeugkatalog,
Orchestrator und Runstore mit vorgegebenen Modellantworten.
Er bearbeitet eine temporäre Go-Datei und führt den vorhandenen Test wirklich
aus: einmal direkt erfolgreich und einmal mit fehlgeschlagenem Test und
anschließender Reparatur. Die Tests verwenden keine Modell-API.
