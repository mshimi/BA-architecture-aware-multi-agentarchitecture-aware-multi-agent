# Agentenlaufzeit: öffentliche Go-Schnittstellen

Dieses Paket verbindet eine `llm.LLM`-Implementierung mit dem Werkzeugkatalog.
Es führt einzelne Aufgaben mit Coder-, Tester- oder selbst definierten Rollen
aus. Modellantworten, Werkzeugergebnisse und das abschließende `finish` bilden
einen fortlaufenden Gesprächsverlauf.

Dieses Paket enthält keine Repository Intelligence und kein Architecture
Gate. Mehrere Aufgaben mit Abhängigkeiten können über
[orchestration](../orchestration/README.md) ausgeführt werden. `Task.Context` kann
manuell vorbereiteten Text enthalten. Benannte Architekturtests eines
Testprojekts können über das vorhandene `run_tests` ausgeführt werden;
die Laufzeit analysiert dadurch selbst keine Architektur.

## Dateien und Ablauf

| Datei | Aufgabe |
|---|---|
| [runtime.go](runtime.go) | Konstruktor, Laufzeitkonfiguration und Schnittstellen |
| [task.go](task.go) | Rollen, Aufgaben, Budgets und Ergebnisse |
| [loop.go](loop.go) | Modellschleife, Werkzeugausführung, Abschluss und Ausgabelimits |
| [toolcalls.go](toolcalls.go) | Werkzeugdefinitionen für Modellanfragen |
| [callinfo.go](callinfo.go) | Aufgabeninformationen und Testlaufregeln im Kontext |
| [roles.go](roles.go) | Coder und Tester mit Ergebnisformaten |
| [facts.go](facts.go) | Strukturierte Aufgabeninformationen und erwartete Tests |
| [result.go](result.go) | Ergebnisstatus und Zusammenfassung auslesen |
| [continue.go](continue.go) | Gespräche nach einem abgegebenen Ergebnis fortsetzen |
| [prompts.go](prompts.go) | Anweisungen und Beispieltexte als benannte Vorlagen |

1. Die Anwendung erzeugt mit `agents.New` eine Laufzeit für Modell und Katalog.
2. `Runtime.Run` baut aus Rolle, Aufgabe, Kontext und Budget eine Modellanfrage.
3. Das Modell erhält die Werkzeuge seiner Fähigkeiten sowie das besondere Werkzeug `finish`.
4. Werkzeugaufrufe werden nacheinander ausgeführt; ihre Ergebnisse gehen in die nächste Modellanfrage ein.
5. Ein akzeptiertes `finish` beendet die Aufgabe. Andernfalls läuft sie bis zu einem Abbruch oder einer Budgetgrenze weiter.

Ein akzeptierter Abschluss prüft das Ergebnisformat und optional `Role.Check`.
Er beweist nicht, dass Änderungen korrekt sind oder Tests tatsächlich bestanden haben.

## Laufzeit und Werkzeugschnittstelle

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `agents.New` | `New(model llm.LLM, toolSet Tools) *Runtime`: erzeugt eine Laufzeit. Modell und Werkzeugschnittstelle müssen für einen Lauf verwendbar und nicht nil sein; der Konstruktor validiert sie nicht. |
| `agents.Runtime.Run` | `Run(ctx context.Context, task Task) Outcome`: führt eine Aufgabe synchron aus und liefert Status, Ergebnis und Nutzungsdaten. Pro Aufruf entstehen eigene Aufgabenstatistik und Testlaufzähler. |
| `agents.LLMTools` | `LLMTools(definitions []tools.Definition) []llm.Tool`: überträgt Name, Beschreibung und Eingabeschema in Modell-Werkzeugdefinitionen; die Reihenfolge bleibt erhalten. |

`agents.Runtime` enthält folgende öffentliche Konfiguration:

| Feld | Typ und Bedeutung |
|---|---|
| `OnStep` | `func(taskID string, step Step)`: optionaler Callback nach jeder ohne Go-Fehler empfangenen Modellantwort. |
| `Tracer` | `agents.Tracer`: optionaler Empfänger der Laufereignisse; keine Dateispeicherung eingebaut. |
| `Efforts` | `map[string]string`: gewünschte Reasoning-Einstellung pro Rollenname, direkt in `llm.Request.Effort` übernommen. |
| `ClientEffort` | `string`: dokumentierter Standardwert im Ergebnis, wenn für die Rolle keine Einstellung vorliegt. Konfiguriert den Modellclient nicht selbst. |

Die Konfiguration während eines Laufs nicht verändern. Ein gemeinsam
verwendeter Katalog sammelt zusätzlich laufübergreifende Statistik.
Die Laufzeit garantiert keine sichere parallele Dateibearbeitung.

`agents.Tools` wird vom vorhandenen `*tools.Catalog` implementiert:

| Methode | Signatur und Vertrag |
|---|---|
| `agents.Tools.Definitions` | `Definitions(capabilities ...tools.Capability) []tools.Definition`: sichtbare Werkzeuge der Rolle. |
| `agents.Tools.Call` | `Call(ctx context.Context, name string, args json.RawMessage, capabilities ...tools.Capability) tools.Result`: Werkzeug aufrufen und Fähigkeiten prüfen. |
| `agents.Tools.Capability` | `Capability(name string) (tools.Capability, bool)`: Fähigkeit eines Werkzeugnamens ermitteln. |

## Rollen und Berechtigungen

`agents.Role` beschreibt eine Rolle:

| Feld | Typ und Bedeutung |
|---|---|
| `Name`, `Description`, `Instructions` | `string`: Rollenname, Kurzbeschreibung und Systemanweisung. |
| `Capabilities` | `[]tools.Capability`: erlaubte Fähigkeitsgruppen. Beim vorhandenen Katalog bedeutet eine leere Liste **alle Werkzeuge**, nicht keine Werkzeuge. Für eigene Rollen explizit setzen. |
| `MaxTestRuns` | `int`: bei positivem Wert Budget für `run_tests` pro Aufgabenversuch; zusätzlich nur benannte Tests zulassen. |
| `Result` | `tools.Schema`: gefordertes JSON-Format für `finish`. |
| `Check` | `func(result json.RawMessage) string`: optionale Zusatzprüfung nach erfolgreicher Schemaprüfung; leer akzeptiert, sonst wird die Begründung zur Korrektur zurückgegeben. |

| Methode | Signatur und Verhalten |
|---|---|
| `agents.Role.ChangesProject` | `ChangesProject() bool`: wahr bei `write` oder `execute`; dies ist eine Einordnung, keine Sperre oder Isolation. |
| `agents.Role.Without` | `Without(capability tools.Capability) Role`: Rollenkopie mit neuer Fähigkeitsliste ohne die angegebene Fähigkeit; andere referenzierte Felder werden nicht tief kopiert. Eine dadurch leere Liste hat die oben beschriebene Katalogsemantik. |

`agents.Coder` und `agents.Tester` sind exportierte Rollenvariablen:

- `agents.Coder`: `read`, `write`, `execute`; bis zu fünf gezählte `run_tests`-Aufrufe pro Versuch.
- `agents.Tester`: `read`, `execute`; `run_tests` wird auf geplante beziehungsweise zusätzlich benannte Architekturtests eingeschränkt.
- `agents.OneStepRule`: gemeinsame Anweisung, unabhängige Werkzeuganfragen in einer Modellantwort zu bündeln. Die Laufzeit führt diese Aufrufe weiterhin nacheinander aus.

**Grenze der Tester-Rolle:** Sie erhält keine Werkzeuge mit Fähigkeit
`write`, aber durch `execute` auch `run_command`. Erlaubte Befehle,
Buildskripte und Tests können Dateien verändern. Auch `run_tests`-
Beschränkungen gelten nicht automatisch für einen `go test`-Aufruf über
`run_command`. Die Rolle ist damit nicht technisch schreibgeschützt,
und ihr Laufbudget begrenzt nur `run_tests`.

## Aufgaben, Fakten und Budgets

`agents.Task` enthält:

| Feld | Typ und Bedeutung |
|---|---|
| `ID`, `Goal` | `string`: Aufgabenkennung und Arbeitsauftrag. |
| `Role` | `agents.Role`: Anweisungen, Werkzeuge und Ergebnisformat. |
| `Context` | `string`: optionaler, manuell übergebener Projektkontext. |
| `Budget` | `agents.Budget`: Grenzen dieses Laufs. |
| `Facts` | `agents.Facts`: strukturierte Ausgangsinformationen für die erste Nachricht. |
| `ExpectedOutput` | `agents.ExpectedOutput`: erwartete Tests; keine automatische Verifikation beim Abschluss. |
| `ArchitectureTests` | `[]string`: Namen bereits existierender Architekturtestklassen für Aufgabenbeschreibung und Testlaufregeln. |
| `Continue` | `[]llm.Message`: früheres Gespräch; wenn gesetzt, wird dieses verwendet und `Goal` an dessen letzte Nutzernachricht angehängt beziehungsweise als neue Nachricht ergänzt. Die normale erste Aufgabenbeschreibung entfällt dann. |

`agents.Facts` besitzt `Files []FileFact`, `Callers []string`,
`NamedInterfaces []string` und `TestsReaching []string`.
`agents.FileFact` besitzt `Path string`, `Role string` und `To string`
(Zielpfad beim Verschieben). Die Konstanten `agents.FileEdit`,
`agents.FileNew`, `agents.FileDelete` und `agents.FileMove` bezeichnen
`edit`, `new`, `delete` und `move`. Diese Angaben beschreiben die Aufgabe;
sie erzwingen keine Beschränkung auf bestimmte Dateien.

`agents.ExpectedOutput` besitzt `Tests []string` und `ModularityTests bool`.
Bei gesetztem `ModularityTests` nennt die Aufgabenbeschreibung die
`ArchitectureTests` beziehungsweise allgemein die Architekturtests.
Die Freigabe über `CallInfo.ArchitectureTests` wird unabhängig von diesem
Darstellungsflag aus `Task.ArchitectureTests` übernommen.

`agents.Budget` besitzt:

| Feld | Bedeutung |
|---|---|
| `MaxSteps int` | Höchstens so viele erfolgreich beantwortete Modellaufrufe. Bei Werten <= 0 gilt `agents.DefaultMaxSteps` = 30. |
| `MaxTokens int` | Grenze für neue Eingabe- plus Ausgabetokens; gecachte Eingabetokens zählen nicht. Nur positive Werte aktivieren die Grenze. |
| `Timeout time.Duration` | Bei positivem Wert wird ein Kontext mit dieser Frist erzeugt. Eine frühere Frist des Elternkontexts bleibt wirksam. |

Die Tokengrenze wird nach einer Modellantwort und deren Werkzeugaufrufen
geprüft; sie kann deshalb überschritten werden. Ein gültiges `finish`
hat in dieser Reihenfolge Vorrang vor der anschließenden Budgetprüfung.
Das Budget setzt nicht `llm.Request.MaxTokens` pro Antwort.
Zeitgrenzen hängen von der Kontextbeachtung durch Modell und Werkzeuge ab;
eine einzelne Operation wird nicht durch einen eigenen Laufzeitprozess isoliert.
Ein expliziter Kontextabbruch wird bei einem entsprechenden Modellfehler
als `failed` gemeldet; einen eigenen Status `canceled` gibt es nicht.

Für `run_tests` setzt die Laufzeit `tools.CallInfo`: Rollen mit
`execute` ohne `write` bekommen `OnlyPlannedTests`; `MaxTestRuns` stammt
aus der Rolle. Jeder `Run`-Aufruf erhält einen neuen Counter.
Ausschließlich benannte Architekturtests werden vom bestehenden
Testwerkzeug nicht auf dieses Laufbudget angerechnet.

## Abschlüsse und Ergebnisdaten

`agents.Status` ist ein Stringtyp mit diesen Konstanten:

| Konstante | Wert und Bedeutung |
|---|---|
| `agents.StatusFinished` | `finished`: ein formal gültiges Ergebnis wurde abgegeben. Auch ein Rollenresultat `blocked` kann so enden. |
| `agents.StatusOutOfSteps` | `out_of_steps`: Schrittgrenze erreicht. |
| `agents.StatusOutOfTokens` | `out_of_tokens`: Tokengrenze erreicht. |
| `agents.StatusTimeout` | `timeout`: Kontextfrist abgelaufen und von der Laufzeit erkannt. |
| `agents.StatusRefused` | `refused`: Modell meldet Verweigerung. |
| `agents.StatusFailed` | `failed`: Modellaufruf liefert einen Fehler; Einzelheiten in `Outcome.Error`. |

`agents.Outcome` enthält:

| Felder | Bedeutung |
|---|---|
| `TaskID string`, `Status Status`, `Result json.RawMessage`, `Error string` | Aufgabenkennung, Laufstatus, akzeptiertes Rollenresultat und Fehlertext. |
| `Steps int`, `Usage llm.Usage`, `CallUsage []llm.Usage`, `Duration time.Duration` | Zahl empfangener Modellantworten, Tokenverbrauch insgesamt/pro Antwort und Laufdauer. Fehlgeschlagene Modellaufrufe werden nicht als erfolgreiche Schritte gezählt. |
| `ToolCalls map[string]int` | Aufrufzahlen einschließlich `finish` und abgewiesener Aufrufe. |
| `FinishRefusals int` | Wegen Schema oder `Role.Check` abgewiesene Abschlussresultate. Ein mit anderen Werkzeugen gemischtes `finish` wird hier nicht mitgezählt. |
| `Tools tools.Snapshot` | Eigene Werkzeugstatistik dieser Aufgabe, ohne `finish`. |
| `Effort string` | Rollenbezogene Einstellung beziehungsweise hinterlegter Clientstandard. |
| `Messages []llm.Message` | Gesprächsverlauf; bei JSON-Serialisierung von `Outcome` ausgelassen. Keine automatische Speicherung. |

Die Ergebnisformate der Rollen sind:

- `agents.CoderResult`: `Status string`, `Summary string`, `ChangedFiles []string`, optional `OpenQuestions []string`. Pflichtfelder im Schema: `status`, `summary`, `changed_files`.
- `agents.TestReport`: `Status string`, `Summary string`, `TestsRun []string`, optional `Failures []string`. Pflichtfelder im Schema: `status`, `summary`, `tests_run`.

Die Konstanten `agents.ResultDone`, `agents.ResultBlocked`,
`agents.ResultPassed` und `agents.ResultFailed` stehen für `done`,
`blocked`, `passed` und `failed`. Coder akzeptiert `done`/`blocked`,
Tester akzeptiert `passed`/`failed`/`blocked`.

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `agents.ResultStatus` | `ResultStatus(result json.RawMessage) string`: Feld `status` auslesen. |
| `agents.ResultSummary` | `ResultSummary(result json.RawMessage) string`: Feld `summary` auslesen. |
| `agents.ResultFailures` | `ResultFailures(result json.RawMessage) []string`: Feld `failures` auslesen. |
| `agents.Outcome.Blocked` | `Blocked() bool`: prüft ausschließlich, ob das Rollenresultat `status: blocked` enthält. |
| `agents.ResultAnswered` | `ResultAnswered(messages []llm.Message, text string) []llm.Message`: ersetzt in der letzten Nachricht Werkzeugantworten mit Inhalt `result accepted` durch `text`; kopiert den Nachrichten-Slice und die betroffenen Werkzeugantworten. Für eine spätere `Task.Continue`. |

Die Auslesefunktionen validieren nicht das Gesamtergebnis; sie ignorieren
JSON-Dekodierungsfehler. Fehlende Felder ergeben Nullwerte, bei teilweise
dekodierbaren Daten können einzelne Werte erhalten bleiben.

`finish` ist kein Katalogwerkzeug. Die Laufzeit prüft seine Argumente mit
`tools.Validate`, versucht gegebenenfalls `tools.RecoverMarkup` und ruft
anschließend `Role.Check` auf. Zusammen mit anderen Werkzeugen angefordert,
wird `finish` abgewiesen, während die anderen Aufrufe weiterlaufen.
Bei ausschließlich mehreren `finish`-Aufrufen gewinnt das erste gültige;
spätere werden beantwortet, aber nicht erneut als Ergebnis geprüft.

## Fortschritt, Ereignisse und Promptvorlagen

`agents.Step` besitzt `Number int`, `StopReason llm.StopReason`,
`Usage llm.Usage`, `Text string`, `ToolCalls []llm.ToolCall`,
`Started time.Time` und `Duration time.Duration`. Dauer und Start beziehen
sich auf den Modellaufruf, nicht auf die nachfolgenden Werkzeugaufrufe.

`agents.Tracer` verlangt diese vier Methoden:

| Methode | Signatur und Zeitpunkt |
|---|---|
| `agents.Tracer.TaskStarted` | `TaskStarted(task Task, request llm.Request)`: vor dem ersten Modellaufruf. |
| `agents.Tracer.ModelCalled` | `ModelCalled(taskID string, step Step)`: nach einer ohne Go-Fehler empfangenen Modellantwort. |
| `agents.Tracer.ToolCalled` | `ToolCalled(taskID string, step int, call llm.ToolCall, result llm.ToolResult, classes []tools.TestClass, duration time.Duration)`: nach jedem Werkzeugaufruf einschließlich `finish`; Klassenmetadaten können leer sein. |
| `agents.Tracer.TaskEnded` | `TaskEnded(taskID string, outcome Outcome)`: bei den regulären Rückgabepfaden der Laufzeit. |

Callbacks werden synchron aufgerufen. Die Anwendung muss eine etwaige
Speicherung und bei gemeinsamem Einsatz die Synchronisierung bereitstellen.

`agents.Prompt` besitzt `Name string` und `Text string`.
`agents.Prompts() []Prompt` liefert Rollenbeschreibungen, Anweisungen,
Ergebnisschemata, Beispiel-Aufgabenbeschreibungen, Budgethinweise und
Schleifenerinnerungen als benannte Vorlagen. Es liest keine Dokumentdateien
und führt keine Modellanfragen aus.

## Werkzeugausgabe und Grenzen

Die Laufzeit begrenzt die im nächsten Modellschritt sichtbaren
Leseergebnisse über `tools.StepMaxBytes` (48 KiB). Passt ein weiteres
Leseergebnis nicht mehr, ersetzt sie es durch einen Hinweis zum erneuten
Aufruf. Weitere Leseergebnisse dieses Schritts werden ebenfalls zurückgehalten.
Das erste Ergebnis sowie Fehler-, Schreib- und Ausführungsergebnisse
bleiben sichtbar; 48 KiB sind daher keine harte Grenze der Gesamtausgabe.

Die Werkzeuge sind zu diesem Zeitpunkt bereits gelaufen. Zurückhalten
spart die Modellübertragung, nicht die Ausführung. Beim Ersetzen entfallen
in der aufgabenbezogenen Statistik auch die ursprünglichen Datei-Lesemetadaten;
die Katalogstatistik erfasst dagegen das ursprüngliche Werkzeugergebnis.
Werkzeugfehler beenden den Agentenlauf nicht automatisch: Das Modell erhält
die Fehlermeldung und kann reagieren.

## Verwendung und Prüfung

Beispiel mit einem bereits konfigurierten Modellclient:

```go
package example

import (
    "context"

    "multi_agent/internal/agents"
    "multi_agent/internal/llm"
    "multi_agent/internal/tools"
    "multi_agent/internal/tools/toolset"
)

func RunTask(ctx context.Context, model llm.LLM, projectPath string) (agents.Outcome, error) {
    workspace, err := tools.NewWorkspace(projectPath)
    if err != nil {
        return agents.Outcome{}, err
    }
    runtime := agents.New(model, toolset.ForProject(workspace))
    outcome := runtime.Run(ctx, agents.Task{
        ID: "task-1", Role: agents.Coder,
        Goal: "Bearbeite die konkret beschriebene Änderung.",
        Budget: agents.Budget{MaxSteps: 5, MaxTokens: 10000},
    })
    return outcome, nil // Outcome.Status und Outcome.Result separat prüfen.
}
```

Dies ist eine Bibliotheksanbindung. `cmd/toolcall` führt weiterhin einzelne
Werkzeuge aus und startet keinen Agenten.

```powershell
go test ./internal/agents/... -count=1 -v
go test ./...
go vet ./...
```

Die Agententests verwenden simulierte Modellantworten, einen kontextsensitiven
Timeout-Test und temporäre Projekte. Sie prüfen unter anderem Rollen,
Ergebnisprüfung, Fortsetzung, Testlaufkontext, Budgetgrenzen, Fortschrittsereignisse
und einen Ablauf mit dem echten Werkzeugkatalog. Es werden keine echten
Modell-APIs aufgerufen.
