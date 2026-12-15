# Architecture-Aware Multi-Agent System

Ein Multi-Agenten-System zur Untersuchung architekturbewusster
Softwareänderungen im Rahmen einer Bachelorarbeit.

Das Projekt untersucht, wie strukturiertes Wissen über ein Repository
die Planung und Durchführung von Refactoring-Aufgaben beeinflusst.
Verglichen werden ein Agententeam mit Standardwerkzeugen, eine
Erweiterung um Repository Intelligence und eine zusätzliche
Architekturprüfung nach Codeänderungen.

## Zielsetzung

Im Mittelpunkt stehen folgende Fragen:

- Wie beeinflusst Architekturwissen die erfolgreiche Bearbeitung von
  Refactoring-Aufgaben und die Einhaltung von Modulgrenzen?
- Wie verändert sich der Aufwand, insbesondere der Tokenverbrauch,
  die Werkzeugnutzung und der Bedarf an Korrekturen?
- Welchen zusätzlichen Nutzen bietet eine direkte Rückmeldung zu
  Architekturverletzungen nach einer Codeänderung?

Die Untersuchung soll mögliche Vorteile und Grenzen der jeweiligen
Ausbaustufen anhand nachvollziehbarer Aufgaben und Prüfungen sichtbar machen.

## Architektur

Das System trennt modellgestützte Planung und Codebearbeitung von
technischer Ablaufsteuerung und unabhängiger Ergebnisbewertung.

| Komponente | Aufgabe |
|---|---|
| Manager | Untersucht das Projekt und plant die Aufträge für Coder und Tester. Ändert selbst keinen Code. |
| Orchestrator | Prüft den Ausführungsplan und steuert die Teilaufträge unter Berücksichtigung von Abhängigkeiten, Zuständen und Ausführungsgrenzen. |
| Coder | Liest und verändert Code und führt Builds sowie Tests aus. |
| Tester | Führt die vorgesehenen Tests und Architekturtests aus und berichtet die Ergebnisse. Ändert keinen Code. |
| Arbiter | Beantwortet höchstens eine Rückfragerunde des Managers anhand einer festen Entscheidungsregel. Verwendet keine eigene LLM-Instanz. |
| Werkzeugkatalog | Stellt Werkzeuge bereit und begrenzt ihren Zugriff entsprechend der jeweiligen Rolle. |
| Repository Intelligence | Analysiert den Quellcode statisch und liefert strukturierten Projektkontext sowie gezielte Abfragen. |
| Architecture Gate | Prüft nach erfolgreichen Schreibzugriffen des Coders Architekturverletzungen und meldet Veränderungen gegenüber dem Ausgangszustand zurück. |
| Unabhängige Bewertung | Überprüft das Ergebnis außerhalb des Agententeams durch Projekt- und verdeckte Prüfungen. |

Manager, Coder und Tester verwenden dieselbe Agentenlaufzeit mit
getrennten Gesprächen und rollenspezifischen Werkzeugberechtigungen.

## Drei Ausbaustufen

### 1. Baseline

Das Agententeam arbeitet mit Standardwerkzeugen:

- Dateien lesen und Code suchen
- Git-Status und Änderungen einsehen
- Code durch den Coder bearbeiten
- Builds, Tests und Architekturtests durch Coder und Tester ausführen

Repository Intelligence und Architecture Gate sind nicht aktiv.
Die Architekturtests des untersuchten Projekts stehen trotzdem zur Verfügung.

### 2. RI-Manager

Der Manager erhält zusätzlich:

- vorbereiteten, aufgabenbezogenen Projektkontext
- Abfragen zu Modulen, Abhängigkeiten und Schnittstellen
- Informationen zu Methoden, Aufrufbeziehungen und relevanten Tests
- Informationen zu erkannten Architekturverletzungen

Coder und Tester verwenden weiterhin ihre Standardwerkzeuge.
Der Manager kann gewonnene Erkenntnisse über den Aufgabenplan weitergeben.

### 3. RI-Manager mit Architecture Gate

Zusätzlich zur Repository Intelligence für den Manager wird nach
erfolgreichen Schreibzugriffen des Coders eine Architekturprüfung ausgeführt.

Der Coder erhält Rückmeldungen zu neuen, verbleibenden und behobenen
Verstößen und kann Architekturverletzungen gezielt abfragen.
Er erhält dadurch keinen allgemeinen Zugriff auf alle RI-Abfragen.

Das Gate nimmt Änderungen nicht automatisch zurück.
Der Tester arbeitet weiterhin mit Standardwerkzeugen.

## Ablauf einer Aufgabe

1. Eine Aufgabenbeschreibung und eine vorbereitete Projektkopie
   bilden den Ausgangspunkt.
2. Der Manager untersucht das Projekt und erstellt einen Plan.
3. Offene Rückfragen werden gegebenenfalls einmal durch den Arbiter
   beantwortet.
4. Der Plan wird technisch geprüft. Ungültige Pläne werden innerhalb
   des verfügbaren Budgets zur Korrektur zurückgegeben.
5. Der Orchestrator startet den Coder.
6. Nach erfolgreichem Coder-Auftrag führt der Tester die vorgesehenen
   Prüfungen aus.
7. Bei Bedarf kann der Manager höchstens eine Reparaturrunde auf dem
   aktuellen Projektstand planen.
8. Status, Änderungen und Berichte werden festgehalten.
9. Soweit das Ergebnis prüfbar ist, erfolgt die unabhängige Bewertung.

Für den gesamten Ablauf gelten feste Grenzen für Modellaufrufe,
Tokenverbrauch und Bearbeitungsdauer. Abbrüche werden protokolliert.

## Evaluation

Die Ausbaustufen werden unter vergleichbaren Bedingungen untersucht.
Modell, Rollen, Prompts, Ausführungsgrenzen, Arbiter, Reparaturregel
und Bewertung bleiben innerhalb eines Vergleichs gleich.

Betrachtet werden insbesondere:

- erfolgreich gelöste Aufgaben
- bestandene Verhaltens- und Architekturprüfungen
- Tokenverbrauch und Modellaufrufe
- Werkzeugnutzung und Bearbeitungsdauer
- erforderliche Korrekturen und Fehlerursachen

Die abschließende Bewertung erfolgt durch technische Prüfungen,
nicht durch ein LLM. Ein abgeschlossener Agentenlauf allein gilt
noch nicht als erfolgreich gelöste Aufgabe.

## Technische Grundlage

Die Systemimplementierung basiert auf Go. Sprachmodelle werden über
eine gemeinsame Schnittstelle angebunden. Repository-Analyse,
Werkzeuge, Agentenlaufzeit, Orchestrierung und Bewertung sind als
getrennte Komponenten organisiert.




## Voraussetzungen und Projektstruktur

Das Go-Modul verwendet Go 1.27 und den Modulnamen `multi_agent`.
Der Modulname bleibt erhalten, damit die internen Importpfade beim
schrittweisen Uebernehmen der Pakete zusammenpassen.

Der aktuelle Stand enthält die LLM-Schnittstelle mit Anthropic-Adapter,
elf allgemeine Werkzeuge, das Hilfsprogramm `toolcall`, die gemeinsame
Agentenlaufzeit und den Baseline-Ablauf Manager → Coder → Tester.
Der Manager erstellt und validiert Pläne, wertet Tester-Berichte aus und
kann standardmäßig eine Reparaturrunde planen. Die Orchestrierung steuert
die Worker; der Runstore speichert ihre Läufe und Gespräche.

Der Programmeinstieg `agentic-se` startet das Baseline-Team mit einer
Aufgabenbeschreibung und speichert den Gesamtbericht sowie Planungsgespräche.
Argumente und Beispiele stehen in der [CLI-README](cmd/agentic-se/README.md).
`toolcall` startet weiterhin einzelne Werkzeuge.
Repository Intelligence, Architecture Gate und unabhängige Bewertung
gehören weiterhin zum oben beschriebenen Zielbild.

Planung, Konfiguration, Reparaturen und Ergebnisberichte beschreibt die
[Manager-README](internal/manager/README.md).

Aufgabenpläne, Abhängigkeiten und Ausführungsgrenzen beschreibt die
[Orchestrierungs-README](internal/orchestration/README.md).

Speicherformat und Verwendung stehen in der [Runstore-README](internal/persistence/runstore/README.md).

Verwendung, Ergebnisformate, Budgets und Berechtigungsgrenzen beschreibt
die [Agenten-README](internal/agents/README.md).

Werkzeuge ohne Modellaufruf ausprobieren:

```powershell
go run ./cmd/toolcall -list
go run ./cmd/toolcall -project . -tool list_files
go run ./cmd/toolcall -project . -tool git_status
```

Argumente, Beispiele und öffentliche Schnittstellen stehen in der
[Tools-README](internal/tools/README.md).

Die Go-Pakete prüfen:

```powershell
go test ./...
go vet ./...
```

| Ordner | Zweck |
|---|---|
| `cmd/` | Programmeinstiege fuer Anwendung und Hilfsprogramme |
| `internal/` | Interne Implementierung der Systemkomponenten |
| `benchmark/` | Aufgaben, Pruefungen und Versuchsskripte |
| [`experiments/`](experiments/README.md) | 540 Versuchsläufe mit Laufdaten und Ergebnisberichten (360 Z, 180 Y) |
| `docs/` | Architektur und weitere Projektdokumentation |
| `test-projects/` | Ausgangsprojekte fuer Tests und Experimente |

Die Java-Testprojekte besitzen eigene Build-Voraussetzungen.
Ihre Herkunft und Verwendung beschreibt [test-projects/README.md](test-projects/README.md).

Die lokale Go-Einrichtung kann im Stammordner geprueft werden:

```powershell
go version
go env GOMOD
```

Lokale IDE-Einstellungen, ausfuehrbare Dateien, Laufprotokolle und
`.env`-Dateien werden durch die `.gitignore` ausgeschlossen.
