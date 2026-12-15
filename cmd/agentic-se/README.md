# agentic-se: Baseline-Team starten

Dieser Programmeinstieg adaptiert die Verdrahtung aus `multi_agent/cmd/agentic-se`
für die vorhandenen Baseline-Pakete. Er verbindet den Anthropic-Adapter,
Werkzeuge, Agentenlaufzeit, Manager, Orchestrator und Runstore.

Der Manager plant, der Coder bearbeitet das Projekt, der Tester führt die
geplanten Prüfungen aus. Standardmäßig darf der Manager eine Reparatur planen.

## Voraussetzungen und Start

- Go gemäß der `go.mod` des Hauptprojekts.
- Ein Anthropic-API-Schlüssel in `ANTHROPIC_API_KEY`.
- Ein Modellname, auf den dein Anthropic-Konto Zugriff hat.
- Eine vorbereitete Kopie des Projekts sowie dessen Build-Voraussetzungen.

Der CLI-Aufruf arbeitet direkt auf dem angegebenen Projekt. Er erstellt selbst
keine Kopie und nimmt Änderungen bei Fehlern nicht zurück.
Führe ihn auf einer Projektkopie mit einem geeigneten Arbeitsbranch aus.

Aus dem Stammordner dieses Go-Projekts:

```powershell
go run ./cmd/agentic-se -help

# ANTHROPIC_API_KEY vorher in dieser Sitzung setzen.
# <MODEL_ID> und Projektpfad durch deine Werte ersetzen.
go run ./cmd/agentic-se -project "D:\Experimente\projekt-kopie" -model "<MODEL_ID>" -task "Die konkret beschriebene Änderung durchführen und prüfen." -runs ".\runs"
```

`-help` benötigt weder Schlüssel noch Projekt und startet kein Modell.
Ein regulärer Aufruf verwendet die Anthropic-API und kann kostenpflichtige
Modellaufrufe auslösen. Es gibt hier keinen automatischen Commit oder Push;
die bestehenden Ausführungswerkzeuge können jedoch beliebige Projektbefehle
ausführen. Die Rollenberechtigungen sind keine vollständige Prozess-Sandbox.

## Argumente

| Argument | Bedeutung |
|---|---|
| `-project` | Erforderlich: Projektkopie, die das Team bearbeiten darf. |
| `-task` | Erforderlich: konkrete Aufgabe für das Team. |
| `-model` | Erforderlich: Anthropic-Modell-ID; kein voreingestelltes Modell. |
| `-runs` | Ergebnisordner, standardmäßig `runs` relativ zum aktuellen Arbeitsverzeichnis. |
| `-timeout` | Gesamtzeitlimit für die Teambearbeitung, standardmäßig `1h`; positive Dauer wie `30m`. |
| `-max-repairs` | Höchstens so viele Reparaturrunden, standardmäßig `1`; `0` deaktiviert sie. |
| `-architecture-tests` | Optionale, durch Kommas getrennte Namen vorhandener Projekt-Architekturtests. Standardmäßig leer. |
| `-help` | Hilfe anzeigen. |

Die übrigen Budgets stammen aus `manager.DefaultConfig` und
`orchestration.DefaultPolicy`. Das Gesamtzeitlimit umfasst Planung und Worker;
die abschließende Speicherung erfolgt auch nach einer Zeitüberschreitung.
`Strg+C` signalisiert den Abbruch über den Context.

Der Ergebnisordner muss außerhalb des untersuchten Projekts liegen, damit die
Agenten ihre eigenen Berichte nicht als Projektquellen lesen.
Bereits vorhandene Symlinks in Ergebnis-Pfaden werden beim Prüfen aufgelöst.
Wenn du `-project .` angibst, musst du deshalb auch einen Ergebnisordner
außerhalb dieses Verzeichnisses wählen.

Go-Projekte werden anhand ihres Buildsystems erkannt. Maven und Gradle sowie
unbekannte Buildsysteme verwenden die strengere Prüfung von Java-Testnamen.
Die tatsächliche Ausführung benötigt ein von den Werkzeugen unterstütztes
Buildsystem. Architekturtestnamen werden an Manager und Worker weitergegeben.
Repository Intelligence, Architecture Gate, Benchmark-Auswertung und Telemetrie
sind in diesem Einstieg nicht angebunden.

## Fortschritt und Ergebnis

Die Ausgabe zeigt:

- den Ergebnisordner und die Pläne;
- Aufgabenstatus von Coder und Tester;
- Modellschritte mit den Namen angeforderter Werkzeuge;
- Abschlussstatus, Tokenzahlen, Probleme und offene Fragen;
- den Pfad des gespeicherten Gesamtberichts.

Der CLI-Status `done` folgt der Bewertung durch den Manager. Er ist keine
unabhängige Qualitätsbewertung. `OwnFiles` bleibt ungesetzt: alle gemeldeten
Testfehler zählen, auch solche aus neu erstellten Tests.

Exitcodes des gebauten Programms:

| Code | Bedeutung |
|---|---|
| `0` | Erfolgreicher Abschluss oder Hilfe. |
| `1` | Fehler, Eskalation, Zeitüberschreitung oder fehlgeschlagene Speicherung/Ausgabe. |
| `2` | Ungültige Argumente oder fehlender API-Schlüssel. |
| `130` | Abbruch über den Context, normalerweise durch `Strg+C`, nach Speicherung des verfügbaren Berichts. |

Ein Speicher- oder Ausgabefehler hat Vorrang vor dem Abbruchcode.
`go run` kann einen von null verschiedenen Programmcode als eigenen Exitcode
`1` weitergeben. Wenn du den genauen Code in PowerShell brauchst:

```powershell
go build -o agentic-se.exe ./cmd/agentic-se
.\agentic-se.exe -help
$LASTEXITCODE
```

## Gespeicherte Dateien

Jeder Aufruf erhält einen eigenen Ordner mit Zeitstempel und Zufallssuffix:

```text
runs/
  task-<zeitstempel>-<suffix>/
    report.json
    plan.messages.json
    plan-arbiter.messages.json       # nur nach einer Rückfragerunde
    repair-1.messages.json          # nur bei einer Reparatur
    runs/
      <lauf-id>/
        run.json
        <coder-aufgaben-id>.messages.json
        <tester-aufgaben-id>.messages.json
```

`report.json` enthält den vollständigen Manager-Bericht einschließlich Plänen,
Worker-Ergebnissen und Tokenzahlen. Die Planungsgespräche werden separat
gespeichert, da sie in den JSON-Outcomes nicht enthalten sind.
Auch fehlgeschlagene oder eskalierte Bearbeitungen erhalten einen Bericht;
bei Abbruch wird nach Rückkehr der laufenden Komponenten gespeichert.
Ein erzwungenes Beenden des Prozesses kann diese Speicherung verhindern.

Die Dateiablage schreibt einzelne Dateien über temporäre Dateien und Umbenennen.
Die gesamte Dateigruppe ist keine Transaktion; ein Fehler kann einen teilweise
gespeicherten Bericht hinterlassen. Es gibt keine automatische Wiederaufnahme.
Die API-Konfiguration und der API-Schlüssel werden nicht mitgespeichert.
Gespräche können Aufgabenbeschreibungen und gelesene Projektinhalte enthalten.

Die Bibliotheksanbindung und Einschränkungen erläutern die
[Manager-README](../../internal/manager/README.md) und die
[Runstore-README](../../internal/persistence/runstore/README.md).

## Dateien und Funktionen

Der Programmeinstieg exportiert keine eigene Go-Bibliotheks-API.

| Datei | Funktionen und Aufgabe |
|---|---|
| `main.go` | `main` behandelt Interrupts; `parseConfig` prüft Argumente; `run` steuert den Aufruf und Exitcodes; `contextExit` unterscheidet Abbruch und Zeitüberschreitung. |
| `wire.go` | `buildTeam` verbindet bestehende Komponenten und Fortschritts-Callbacks. |
| `project.go` | `newProject`, `project.Java` und `project.IsFile` liefern die Manager-Projektsicht. `destination` löst Ergebnispfade auf; `newRunFolder` prüft und erstellt einen eigenen Ausgabeordner; `taskID` liefert dessen Namen. |
| `report.go` | `showReport` zeigt den Abschluss; `saveReport` speichert Bericht und Planungsgespräche; `writeJSON` schreibt eine JSON-Datei. `output.Write` und `output.Err` synchronisieren Fortschrittsausgaben und merken Schreibfehler. |

`run` bekommt Umgebungszugriff und Modellkonstruktor als Parameter, sodass Tests
den gesamten CLI-Ablauf ohne externen Modellaufruf prüfen können.
Der normale Programmeinstieg verwendet `os.Getenv` und `anthropic.New`.

## Prüfung

```powershell
go test ./cmd/agentic-se -count=1 -v
go test ./...
go vet ./...
```

Die Tests prüfen Eingaben, Projektpfade, Teamstart, Fortschritt, eindeutige
Ausgabeordner, Abbruch, Zeitüberschreitung, Modellfehler, Rückfragen sowie
gespeicherte Berichte und Gespräche.

Der Erfolgstest bearbeitet eine temporäre Go-Datei und führt den zugehörigen
Go-Test tatsächlich aus. Nur die Modellantworten werden simuliert.
Der Symlink-Test wird auf Systemen übersprungen, die keine Symlinks erlauben.
