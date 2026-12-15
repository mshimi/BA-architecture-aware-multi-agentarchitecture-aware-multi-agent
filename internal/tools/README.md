# Werkzeuge: öffentliche Go-Schnittstellen

Diese README dokumentiert die aktuell vorhandenen exportierten Funktionen,
Methoden, Typen und Konstanten in `internal/tools`, `filesystem`, `search`, `git`, `build`, `shell`, `testing`, `toolset` und
`toolstest`. Exportierte Go-Namen beginnen mit einem Großbuchstaben.
Aufgrund des Verzeichnisses `internal` sind die Pakete für die Verwendung
innerhalb dieses Projekts bestimmt; sie bilden keine HTTP-API.

Lesende Werkzeuge sind `list_files`, `read_file`, `search_code`, `git_status` und `git_diff`.
Die ausführenden Werkzeuge `build_validate`, `run_command` und `run_tests` kompilieren Projekte, starten erlaubte Programme und führen Tests aus.
Die schreibenden Werkzeuge `apply_patch`, `move_file` und `delete_file` ändern, erstellen, verschieben und löschen Dateien.
Weitere Fähigkeiten sind bereits als Konstanten definiert, aber dadurch noch
nicht als konkrete Werkzeuge implementiert.

## Übersicht und Aufrufweg

| Paket / Datei | Verantwortung |
|---|---|
| [port.go](port.go) | Werkzeugvertrag, Fähigkeiten und Ergebnisse |
| [schema.go](schema.go) | Beschreibung von Eingaben |
| [validate.go](validate.go) | Eingabeprüfung und Wiederherstellung bestimmter Markup-Fehler |
| [registry.go](registry.go) | Registrierung, Auswahl und Aufruf von Werkzeugen |
| [limit.go](limit.go) | Ausgabebegrenzung an Zeilengrenzen |
| [stats.go](stats.go) | Erfassung von Nutzung und Ergebnismetadaten |
| [call.go](call.go) | Aufrufkontext und Zähler für Testlaufregeln |
| [testing/run.go](testing/run.go) / [testing/args.go](testing/args.go) | Tests auswählen und ausführen |
| [testing/results.go](testing/results.go) | JUnit-XML und Go-Testereignisse auswerten |
| [testing/classes.go](testing/classes.go) / [testing/class.go](testing/class.go) / [testing/failedclasses.go](testing/failedclasses.go) | Ergebnisse je Testklasse abfragen |
| [testing/methods.go](testing/methods.go) / [testing/method.go](testing/method.go) | Ergebnisse je Testmethode abfragen |
| [testing/guard.go](testing/guard.go) | Geplante Testauswahl und Laufbudget prüfen |
| [workspace.go](workspace.go) | Projektordner, Pfadauflösung und Dateiprüfungen |
| [text.go](text.go) | Aufteilung von Text in Zeilen |
| [command.go](command.go) | Programme ausführen, Laufzeit und Ausgabe begrenzen |
| [command_windows.go](command_windows.go) / [command_unix.go](command_unix.go) | Betriebssystemspezifisches Beenden von Prozessen |
| [filesystem/files.go](filesystem/files.go) | Dateien auflisten und lesen |
| [filesystem/patch.go](filesystem/patch.go) | Textdateien ändern und erstellen |
| [filesystem/move.go](filesystem/move.go) | Einzelne Dateien verschieben oder umbenennen |
| [filesystem/delete.go](filesystem/delete.go) | Einzelne Dateien löschen |
| [filesystem/tree.go](filesystem/tree.go) | Interne Ordnerdarstellung; keine exportierten Funktionen |
| [search/search.go](search/search.go) | Text- und Regex-Suche im Projekt |
| [git/git.go](git/git.go) | Git-Status und Unterschiede anzeigen |
| [build/build.go](build/build.go) | Buildsystem erkennen und ausführen; Ausgabe aufbereiten |
| [build/compiler.go](build/compiler.go) | Compilerfehler erkennen und darstellen |
| [build/validate.go](build/validate.go) | Haupt- und Testcode kompilieren |
| [shell/run.go](shell/run.go) / [shell/rules.go](shell/rules.go) | Erlaubte Programme und Argumente prüfen und ausführen |
| [toolset/toolset.go](toolset/toolset.go) / [toolset/definitions.go](toolset/definitions.go) / [toolset/limits.go](toolset/limits.go) | Gemeinsamer Katalog, Definitionen und Ausgabelimits |
| [toolstest/toolstest.go](toolstest/toolstest.go) | Hilfen für Tests mit temporären Projekten |

Der übliche Ablauf ist:

1. Mit `NewWorkspace` einen bestehenden Projektordner öffnen.
2. Konkrete Werkzeuge mit diesem Workspace erstellen.
3. Werkzeuge mit `NewCatalog` registrieren.
4. Über `Catalog.Definitions` die Beschreibungen für erlaubte Fähigkeiten abfragen.
5. Über `Catalog.Call` einen Werkzeugaufruf ausführen.
6. `Result.IsError` prüfen und bei Bedarf `Catalog.Stats` auslesen.

Ein direkter Aufruf der `Call`-Methode eines konkreten Werkzeugs umgeht die
Berechtigungsprüfung, die nachgelagerte Begrenzung und die Statistik des Katalogs.

## Werkzeugvertrag und Ergebnisse

Quelle: [port.go](port.go).

### `tools.Tool`

Jedes Werkzeug implementiert diese fünf Methoden:

| Methode | Parameter und Rückgabe | Bedeutung |
|---|---|---|
| `tools.Tool.Name` | `Name() string` | Eindeutiger Name für den Katalog, etwa `read_file`. |
| `tools.Tool.Description` | `Description() string` | Beschreibung des Werkzeugs für das Modell. |
| `tools.Tool.Schema` | `Schema() Schema` | Schema der erwarteten JSON-Argumente. |
| `tools.Tool.Capability` | `Capability() Capability` | Fähigkeitsgruppe für die Auswahl und Zugriffskontrolle. |
| `tools.Tool.Call` | `Call(ctx context.Context, args json.RawMessage) Result` | Führt den Aufruf aus. `ctx` ist der Ausführungskontext; seine Beachtung hängt vom konkreten Werkzeug ab. Fehler werden über `Result` gemeldet. |

### Ergebnistypen

| Typ | Felder und Bedeutung |
|---|---|
| `tools.Result` | `Content`: Ergebnistext; `IsError`: Fehlerkennzeichen; `Truncated`: vom Katalog gekürzt; `Classes` und `Seconds`: Testmetadaten; `Reads` und `Writes`: Dateizugriffe. Die Metadaten mit `json:"-"` werden bei normaler JSON-Serialisierung ausgelassen. |
| `tools.TestClass` | `Class`: Klassenname; `Tests`: Anzahl Tests; `Failed`: Anzahl fehlgeschlagener Tests. |
| `tools.FileRead` | `Path`: relativer Dateipfad; `Lines`: Anzahl gelesener Zeilen. |
| `tools.FileWrite` | `Path`: relativer Dateipfad; `Added` und `Removed`: geschriebene beziehungsweise entfernte Zeilen. |
| `tools.Capability` | Zeichenkettentyp für eine Fähigkeitsgruppe. |

`Truncated == false` bedeutet nicht, dass das Ergebnis vollständig ist:
Ein Werkzeug kann seine Ausgabe selbst begrenzen und dies in `Content` erklären.

### `tools.ErrorResult(message string) Result`

Erstellt ein Ergebnis mit `Content = message` und `IsError = true`.
Es wird keine Go-Exception ausgelöst und kein separater `error` zurückgegeben.

### Fähigkeitskonstanten

| Konstante | Wert | Vorgesehener Zweck |
|---|---|---|
| `CapabilityRead` | `read` | Lesen, Auflisten und Suchen |
| `CapabilityWrite` | `write` | Dateien verändern |
| `CapabilityExecute` | `execute` | Builds und Tests ausführen |
| `CapabilityRepositoryIntelligence` | `repository_intelligence` | Strukturierte Repository-Abfragen |
| `CapabilityArchitecture` | `architecture` | Architekturverletzungen abfragen |

Die Namen definieren keine Vererbung: Der Katalog vergleicht Fähigkeiten exakt.
Eine Rolle muss alle benötigten Fähigkeiten explizit erhalten.

## Eingabeschemas

Quelle: [schema.go](schema.go).

`tools.Schema` beschreibt einen begrenzten Ausschnitt von JSON Schema:
`Type`, `Description`, `Properties`, `Required`, `Items`, `Enum`,
`Minimum` und `AdditionalProperties`. Es ist kein vollständiger JSON-Schema-Standardvalidator.

Alle folgenden Konstruktoren geben einen `Schema`-Wert zurück und führen
selbst noch keine Prüfung von Eingabedaten durch.

| Funktion | Parameter und Verhalten |
|---|---|
| `tools.Object(properties map[string]Schema, required ...string) Schema` | Definiert ein Objekt. `properties` ordnet Namen ihren Schemas zu; `required` nennt Pflichtfelder. Zusätzliche Eigenschaften werden verboten. Bei `nil` wird eine leere Properties-Map angelegt. |
| `tools.String(description string) Schema` | Definiert eine Zeichenkette mit Beschreibung. |
| `tools.Integer(description string, minimum int) Schema` | Definiert eine Ganzzahl mit inklusivem Mindestwert. |
| `tools.Boolean(description string) Schema` | Definiert einen booleschen Wert. |
| `tools.Enum(description string, values ...string) Schema` | Definiert eine Zeichenkette aus den erlaubten Werten. Eine leere Werteliste schränkt die Zeichenkette nicht ein. |
| `tools.Array(description string, items Schema) Schema` | Definiert eine Liste, deren Elemente dem Schema `items` entsprechen sollen. |

## Argumente prüfen und dekodieren

Quellen: [validate.go](validate.go), [registry.go](registry.go).

### `tools.Validate(schema Schema, data json.RawMessage) string`

Prüft JSON-Daten gegen das angegebene Schema. Rückgabe:

- `""`: keine von dieser Implementierung erkannte Abweichung.
- Anderer Text: Beschreibung der Probleme für den Aufrufer.

Geprüft werden Objekte, Pflichtfelder, unbekannte Eigenschaften geschlossener
Objekte, Listen und deren Elemente, Zeichenketten, Enum-Werte, Zahlen,
Ganzzahlen, Mindestwerte und boolesche Werte. Mehrere Objektfehler werden
zusammen gemeldet; bei Listen wird der erste fehlerhafte Eintrag gemeldet.

Bei bestimmten Markup-Fragmenten in obersten String-Feldern wird ein Hinweis
ergänzt, sofern zusätzlich ein Schemafehler besteht. Gültiger Text darf solche
Fragmente enthalten.

Grenzen: Nicht unterstützte Schemaeigenschaften werden nicht geprüft.
Die Funktion dekodiert einen JSON-Wert, prüft aber nicht gesondert, ob danach
weitere Werte folgen. Sie ersetzt keine fachliche Prüfung, etwa ob ein Dateipfad existiert.

### `tools.RecoverMarkup(data json.RawMessage) (json.RawMessage, bool)`

Versucht, bestimmte als Text ausgegebene Werkzeugargumente wieder in
JSON-Felder zu überführen, etwa `<parameter name="files">...` und
`<item>...`-Listen innerhalb eines String-Feldes.

- Eingabe: JSON eines Objekts.
- Erste Rückgabe: reparierte Daten oder die unveränderte Eingabe.
- Zweite Rückgabe: `true`, wenn eine Bearbeitung vorgenommen wurde.

Bereits vorhandene Zielfelder werden nicht durch herausgelöste Parameter
überschrieben. Die Funktion ist eine Heuristik für bestimmte Formen und kein
allgemeiner XML-Parser. Eine Reparatur garantiert keine fachlich oder nach Schema
gültigen Argumente; die Daten müssen anschließend geprüft werden.
Der Katalog ruft diese Funktion nicht automatisch auf.

### `tools.DecodeArguments(args json.RawMessage, target any) (string, bool)`

Dekodiert Argumente in `target`, normalerweise einen Zeiger auf eine Struktur
mit JSON-Tags.

- Erfolg: `("", true)`; `target` enthält die dekodierten Werte.
- Fehler: `(Fehlerbeschreibung, false)`.

Bei Strukturzielen werden unbekannte JSON-Felder zurückgewiesen. Die Funktion
prüft keine Schema-Pflichtfelder, Mindestwerte oder Enum-Listen. Auch hier wird
nur ein JSON-Wert dekodiert, ohne anschließende EOF-Prüfung.

## Werkzeugkatalog

Quelle: [registry.go](registry.go).

`tools.Catalog` speichert Werkzeuge nach Namen und führt eine eigene
Nutzungsstatistik. Mit `NewCatalog` initialisieren; der Nullwert ist nicht für
Registrierungen vorgesehen. Werkzeuge dürfen nicht `nil` sein.

`tools.Definition` enthält `Name`, `Description` und `InputSchema` als
Beschreibung eines Werkzeugs für das Modell.

| Funktion / Methode | Parameter, Rückgabe und Verhalten |
|---|---|
| `tools.NewCatalog(tools ...Tool) *Catalog` | Erstellt den Katalog, initialisiert die Statistik und registriert die übergebenen Werkzeuge. |
| `tools.Catalog.Register(tool Tool)` | Fügt ein Werkzeug hinzu. Ein gleichnamiges Werkzeug wird ersetzt; bisherige Statistikwerte werden dabei nicht zurückgesetzt. |
| `tools.Catalog.Definitions(capabilities ...Capability) []Definition` | Gibt passende Beschreibungen nach Namen sortiert zurück. Ohne Fähigkeiten werden alle Werkzeuge geliefert. |
| `tools.Catalog.Call(ctx context.Context, name string, args json.RawMessage, capabilities ...Capability) Result` | Sucht das Werkzeug, prüft die angegebene Fähigkeitsauswahl und Argumentnamen/Pflichtfelder, führt es aus, begrenzt seine Ausgabe und erfasst das Ergebnis. Leere Argumente werden zu `{}`. |
| `tools.Catalog.Capability(name string) (Capability, bool)` | Liefert die Fähigkeitsgruppe und `true`; bei unbekanntem Werkzeug `("", false)`. |
| `tools.Catalog.Limits() map[string]Limit` | Liefert pro Werkzeug das eigene Limit oder `DefaultLimit`. |
| `tools.Catalog.Stats() Snapshot` | Liefert eine Kopie der bisher erfassten Nutzungszahlen. |

Wichtige Aufrufregeln:

- Ohne `capabilities` schränkt `Call` den Zugriff nicht ein.
- Unbekannte oder nicht erlaubte Werkzeuge ergeben ein Fehler-`Result`.
- Auch abgelehnte Aufrufe werden gezählt.
- `Catalog.Call` ruft **nicht** `Validate` auf. Seine interne Prüfung kontrolliert
  Argumentnamen und Pflichtfelder. Typdekodierung und fachliche Prüfungen
  erfolgen im konkreten Werkzeug.
- Die Katalog-Map besitzt keine Sperre. Registrierung und Aufrufe dürfen nicht
  unkoordiniert gleichzeitig auf dieselbe Map zugreifen. Die separate Statistik
  ist mit einem Mutex geschützt.

## Ausgabebegrenzung

Quelle: [limit.go](limit.go).

| Typ / Wert | Bedeutung |
|---|---|
| `tools.Side` | Auswahl, welcher Teil einer Ausgabe erhalten bleibt. |
| `KeepHead` | Anfang behalten, beispielsweise für Dateiinhalte. |
| `KeepTail` | Ende behalten, beispielsweise für Zusammenfassungen. |
| `tools.Limit` | `MaxBytes`: Umfang; `Keep`: Seite; `Notice`: Hinweis zur Fortsetzung oder Eingrenzung. |
| `DefaultLimit` | Änderbare Variable: standardmäßig 20 × 1024 Bytes, `KeepHead` und ein Eingrenzungshinweis. |
| `StepMaxBytes` | 48 × 1024 Bytes als vorgesehene Gesamtgrenze pro Modellschritt. Der Katalog erzwingt diese Gesamtgrenze nicht; die Agentenlaufzeit ist noch nicht Teil dieses Stands. |

### `tools.Limited.Limit() Limit`

Optionale zusätzliche Methode eines Werkzeugs, definiert durch das Interface
`tools.Limited`. Der Katalog verwendet das zurückgegebene Limit statt
`DefaultLimit`. Bei `MaxBytes <= 0` nimmt der Katalog keine Kürzung vor.

### `tools.CutLines(text string, maxBytes int, keep Side) (kept string, leftOut int)`

Behält Anfang oder Ende des Textes an Zeilengrenzen bei.

- `text`: Ausgangstext.
- `maxBytes`: nichtnegative Zielgröße für den behaltenen Text.
- `keep`: `KeepHead` oder `KeepTail`.
- `kept`: beibehaltener Text.
- `leftOut`: Anzahl ausgelassener Bytes.

Diese Funktion fügt keinen Kürzungshinweis hinzu und setzt kein
`Result.Truncated`. Das übernimmt bei Katalogaufrufen die interne
Ergebnisbehandlung.

Es handelt sich nicht um eine ausnahmslos harte Byte-Grenze: Fehlt eine passende
Zeilengrenze, kann der gesamte Text erhalten bleiben. Kürzungshinweise des
Katalogs kommen zusätzlich zur Zielgröße hinzu. Für direkte Aufrufe von `CutLines` eine positive Grenze verwenden;
die explizite Sonderbehandlung von `Limit.MaxBytes <= 0` liegt im Katalog.
Negative Grenzen sind kein unterstützter Aufruf.

## Nutzungsstatistik

Quelle: [stats.go](stats.go).

`tools.Stats` zählt Werkzeugaufrufe und Metadaten. Mit `NewStats` initialisieren.
Seine öffentlichen Methoden synchronisieren Zugriffe über einen Mutex.

| Funktion / Methode | Parameter, Rückgabe und Verhalten |
|---|---|
| `tools.NewStats() *Stats` | Erstellt leere Zähler und Maps. |
| `tools.Stats.Record(tool string, capability Capability, result Result)` | Erfasst einen Aufruf, Fehlerstatus, Kürzung, Ausgabeumfang und Dateimetadaten. `capability == ""` zählt nicht zu einer Fähigkeitsgruppe. |
| `tools.Stats.RecordWithheld(tool string)` | Zählt ein zurückgehaltenes Ergebnis. Verhindert selbst weder Aufruf noch Ausgabe und erhöht nicht `TotalCalls`. |
| `tools.Stats.Snapshot() Snapshot` | Liefert eine unabhängige Kopie der Zähler mit sortierten Dateilisten. |

### `tools.Snapshot`

| Felder | Bedeutung |
|---|---|
| `Calls`, `ByCapability`, `Errors`, `TotalCalls` | Aufrufe je Werkzeug/Fähigkeit, Fehler je Werkzeug und Summe der Aufrufe |
| `Characters` | Tatsächlich die Summe von `len(Result.Content)`, also Bytes der Go-Strings, keine Token- oder Unicode-Zeichenzahl |
| `FileReads`, `UniqueFiles`, `DuplicateReads`, `LinesRead`, `Files` | Gemeldete Leseereignisse, unterschiedliche Pfade, wiederholte Leseereignisse, Zeilensumme und sortierte Pfade |
| `FilesWritten`, `LinesAdded`, `LinesRemoved` | Gemeldete Schreibpfade und Zeilensummen |
| `Truncated`, `Withheld` | Anzahl gekürzter beziehungsweise zurückgehaltener Ergebnisse |

Die Werte hängen von den Metadaten ab, die die Werkzeuge melden. Sie sind keine
unabhängige Überwachung aller Dateisystemzugriffe.

## Workspace und Texthilfen

Quellen: [workspace.go](workspace.go), [text.go](text.go).

`tools.Workspace` hält den absoluten, bei der Initialisierung aufgelösten
Projektpfad. Einen gültigen Workspace über `NewWorkspace` erzeugen.

| Funktion / Methode | Parameter, Rückgabe und Verhalten |
|---|---|
| `tools.NewWorkspace(root string) (*Workspace, error)` | Öffnet einen bestehenden Ordner. Löst absoluten Pfad und Symlinks auf; meldet Fehler bei nicht auflösbarem Pfad oder einer Datei statt eines Ordners. Erstellt keinen Ordner. |
| `tools.Workspace.Resolve(path string) (string, string)` | Prüft einen modellseitigen relativen Pfad. Liefert bei Erfolg den absoluten Pfad und `""`; bei Ablehnung `""` und eine Fehlermeldung. Leerzeichen außen werden entfernt; leer und `.` meinen die Wurzel. |
| `tools.Workspace.Relative(absolute string) string` | Wandelt einen Pfad relativ zur Wurzel um und verwendet `/`. Gibt bei einem Fehler den Eingabepfad zurück. Prüft nicht selbst, ob das Ergebnis innerhalb des Projekts liegt. |
| `tools.Workspace.Root() string` | Gibt den absoluten Projektordner zurück. |
| `tools.SkippedFolder(name string) bool` | Prüft einen einzelnen Ordnernamen gegen die Ausschlussliste; kein vollständiger Pfad und keine Auswertung von `.gitignore`. |
| `tools.IsBinary(content []byte) bool` | Liefert `true`, wenn in den ersten höchstens 8000 Bytes ein Nullbyte vorkommt. Das ist eine Heuristik, keine Zeichensatzprüfung. |
| `tools.SplitLines(text string) []string` | Normalisiert CRLF zu LF, entfernt genau einen abschließenden Zeilenumbruch und trennt die Zeilen. Leerer Text ergibt `[]string{""}`. |

`Resolve` weist absolute Pfade, Volumenangaben, lexikalische Ausbrüche aus
dem Workspace und ausgeschlossene Ordner zurück. Kann ein bestehender Pfad
vollständig über Symlinks aufgelöst werden und zeigt er nach außerhalb, wird
er ebenfalls abgelehnt. Ein erfolgreicher Aufruf garantiert nicht, dass der
Pfad existiert. Fehler bei der Symlink-Auflösung werden hier nicht als
eigenständige Ablehnung behandelt. Die Prüfung ist keine Betriebssystem-Sandbox.

Ausgeschlossene Ordnernamen sind `.git`, `target`, `build`, `node_modules`,
`.idea`, `vendor`, `.gradle`, `out`, `dist` und `.vscode`.
Der Namensvergleich erfolgt exakt.

`MaxFileSize = 2 << 20` entspricht 2 MiB. `ReadFile` lehnt größere Dateien ab;
der Workspace selbst liest oder begrenzt keine Dateien.

## Dateien auflisten: filesystem.ListFiles

Quelle: [filesystem/files.go](filesystem/files.go).

`filesystem.ListFiles` besitzt das Feld `Workspace *tools.Workspace`.
Vor dem Aufruf mit einem gültigen Workspace initialisieren.

| Methode | Signatur und Rückgabe |
|---|---|
| `filesystem.ListFiles.Name` | `Name() string` liefert `list_files`. |
| `filesystem.ListFiles.Description` | `Description() string` erklärt Auflistung, Filterung und Ordnerübersicht. |
| `filesystem.ListFiles.Schema` | `Schema() tools.Schema` liefert die unten beschriebenen Argumente. |
| `filesystem.ListFiles.Capability` | `Capability() tools.Capability` liefert `CapabilityRead`. |
| `filesystem.ListFiles.Limit` | `Limit() tools.Limit` verwendet `DefaultLimit.MaxBytes`, `KeepHead` und einen Hinweis auf Pfad-/Mustereingrenzung. |
| `filesystem.ListFiles.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` liefert eine sortierte Liste oder bei vielen Treffern eine Ordnerübersicht. Fehler stehen in `Result`. |

### JSON-Argumente

| Name | Typ | Bedeutung / Standard |
|---|---|---|
| `path` | String | Relativer Ordner; leer bedeutet Projektwurzel. |
| `pattern` | String | Optionales Glob-Muster auf dem Dateinamen, etwa `*.go`. |
| `recursive` | Boolean | `false`: direkte Einträge; `true`: Dateien unterhalb des Ordners. |
| `max_results` | Integer | Schema-Mindestwert 1; zur Laufzeit bei Werten <= 0 Standard 200. Über 400 wird auf 400 begrenzt und ein Hinweis ausgegeben. |

Alle Argumente sind optional. Ohne rekursive Suche werden Unterordner mit
abschließendem `/` angezeigt, sofern kein Muster angegeben ist.
Bei mehr als 400 Treffern wird eine komprimierte Ordnerübersicht statt einer
einfach abgeschnittenen Pfadliste erstellt. Diese Übersicht zählt Dateien
pro Ordner; sie wird intern in `tree.go` aufgebaut.

Ungültige Muster, unzulässige Pfade, fehlende Ordner und Dateipfade anstelle von
Ordnern ergeben Fehler. Einzelne Fehler während der Verzeichnisaufzählung werden
aktuell nicht vollständig als Fehlerergebnis weitergegeben. Eine abgebrochene
rekursive Aufzählung kann ein Teilergebnis liefern.

Beispielargumente:

```json
{"path":"internal","pattern":"*.go","recursive":true,"max_results":50}
```

## Dateien lesen: filesystem.ReadFile

Quelle: [filesystem/files.go](filesystem/files.go).

`filesystem.ReadFile` besitzt ebenfalls das Feld `Workspace *tools.Workspace`.

| Methode | Signatur und Rückgabe |
|---|---|
| `filesystem.ReadFile.Name` | `Name() string` liefert `read_file`. |
| `filesystem.ReadFile.Description` | `Description() string` erklärt zeilenweises Lesen und Fortsetzung. |
| `filesystem.ReadFile.Schema` | `Schema() tools.Schema` liefert Dateipfad und optionale Zeilengrenzen. |
| `filesystem.ReadFile.Capability` | `Capability() tools.Capability` liefert `CapabilityRead`. |
| `filesystem.ReadFile.Limit` | `Limit() tools.Limit` liefert 21 KiB, `KeepHead` und einen Fortsetzungshinweis als zusätzliche Katalogbegrenzung. |
| `filesystem.ReadFile.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` liefert Kopfzeile, nummerierte Textzeilen, gegebenenfalls einen Fortsetzungshinweis sowie `Reads`-Metadaten. Der Kontext wird in dieser Implementierung nicht aktiv ausgewertet. |

### JSON-Argumente

| Name | Typ | Bedeutung / Standard |
|---|---|---|
| `path` | String, Pflichtfeld | Relativer Pfad einer Textdatei; darf nicht leer sein. |
| `start_line` | Integer | Erste Zeile, ab 1. Werte unter 1 werden auf 1 gesetzt. |
| `end_line` | Integer | Letzte Zeile einschließlich; Standard ist Start + 399. Wird auf Dateiende und maximal 400 Zeilen begrenzt. |

Ein Aufruf liest höchstens 400 Zeilen und zielt auf ungefähr 20 KiB
nummerierten Text. Die erste angeforderte Zeile wird auch dann ausgegeben,
wenn sie allein dieses Budget überschreitet. Zusammen mit den Regeln der
Katalogkürzung ist dies keine harte Obergrenze für jede denkbare Datei.

Abgelehnt werden unter anderem unzulässige oder fehlende Pfade, Ordner,
Dateien über 2 MiB, erkannte Binärdateien und Startzeilen hinter dem Dateiende.
Die Reihenfolge `end_line >= start_line` sollte der Aufrufer sicherstellen;
der aktuelle Code meldet einen umgekehrten Bereich nicht als eigenen Fehler.

Beispielargumente:

```json
{"path":"internal/tools/schema.go","start_line":1,"end_line":30}
```

## Dateien ändern: filesystem.ApplyPatch

Quelle: [filesystem/patch.go](filesystem/patch.go).

`filesystem.ApplyPatch` verändert Textdateien durch exakte Textersetzungen.
Es verarbeitet ein eigenes JSON-Format, keine Unified-Diff-Datei.

| Feld | Bedeutung |
|---|---|
| `Workspace *tools.Workspace` | Gültiger Workspace für die Auflösung der relativen Dateipfade. |
| `AfterChange func()` | Optionaler Callback; wird einmal nach erfolgreichem Schreiben aller vorbereiteten Dateien aufgerufen. |

| Methode | Signatur und Rückgabe |
|---|---|
| `filesystem.ApplyPatch.Name` | `Name() string` liefert `apply_patch`. |
| `filesystem.ApplyPatch.Description` | `Description() string` erklärt eindeutige Textersetzung und Dateierstellung. |
| `filesystem.ApplyPatch.Schema` | `Schema() tools.Schema` beschreibt die Liste `edits` und ihre Pflichtfelder. |
| `filesystem.ApplyPatch.Capability` | `Capability() tools.Capability` liefert `CapabilityWrite`. |
| `filesystem.ApplyPatch.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` bereitet Änderungen vor, schreibt die Dateien und liefert Bericht sowie `Writes`-Metadaten. Der Kontext wird nicht aktiv ausgewertet. |

Das Werkzeug implementiert keine eigene `Limit`-Methode; der Katalog
verwendet `DefaultLimit`. Direkte Aufrufe umgehen diese Katalogbegrenzung
und die Fähigkeitsprüfung.

### JSON-Argumente

`edits` ist eine erforderliche Liste mit 1 bis 50 Änderungen. Jedes Element
beschreibt folgende Felder:

| Name | Typ | Bedeutung |
|---|---|---|
| `path` | String, laut Schema Pflichtfeld | Nicht leerer relativer Dateipfad im Workspace. |
| `old_text` | String, laut Schema Pflichtfeld | Exakt zu ersetzender Text. Muss im aktuellen Inhalt genau einmal vorkommen. Leer bedeutet: neue Datei erstellen. |
| `new_text` | String, laut Schema Pflichtfeld | Ersatztext oder Inhalt einer neuen Datei. Leer entfernt den gefundenen Text, löscht aber nicht die Datei selbst. |

Die Schema-Pflichtfelder innerhalb der Liste werden nicht automatisch durch
die oberste Argumentnamenprüfung des Katalogs kontrolliert. Bei der
Dekodierung fehlende String-Felder erhalten den Go-Nullwert `""`.
Aufrufer sollten alle drei Felder ausdrücklich übergeben und bei Bedarf
vorher `tools.Validate` verwenden.

### Ablauf und Ergebnisse

1. Argumente dekodieren und Anzahl der Änderungen prüfen.
2. Alle Änderungen in Listenreihenfolge im Speicher vorbereiten.
3. Weitere Änderungen derselben Datei auf deren bereits vorbereiteten Inhalt anwenden.
4. Bei einem Vorbereitungsfehler abbrechen, ohne Dateien zu schreiben.
5. Die vorbereiteten Dateien nacheinander schreiben und bei Bedarf Elternordner anlegen.
6. Nach vollständigem Erfolg `AfterChange` aufrufen und einen nach Dateipfad sortierten Bericht liefern.

Ein erfolgreicher Bericht enthält beispielsweise
`changed src/A.java: +1 -1 lines` oder `created src/B.java: +3 -0 lines`.
`Result.Writes` enthält die relativen Pfade und die gezählten hinzugefügten
beziehungsweise entfernten Zeilen. Gemeinsame Kontextzeilen werden nach
Möglichkeit nicht mitgezählt. Bei sehr großen Textvergleichen zählt die
Implementierung stattdessen alle alten und neuen Zeilen.

### Fehlerfälle und Grenzen

- Nicht passende oder mehrdeutige `old_text`-Angaben führen zu einem Vorbereitungsfehler.
- Eine bestehende Datei kann nicht mit leerem `old_text` überschrieben werden.
- Ordner, erkannte Binärdateien, vorhandene Dateien über `MaxFileSize` und vom Workspace abgelehnte Pfade werden zurückgewiesen.
- Bei bestehenden CRLF-Dateien werden die übergebenen Ersatztexte auf CRLF normalisiert. Neue Dateien erhalten die übergebenen Inhalte.
- Die Vorbereitung ist gemeinsam: Passt eine Änderung nicht, wird keine der vorbereiteten Dateien geschrieben. Das Schreiben selbst ist jedoch **keine atomare Transaktion**. Scheitert ein späterer Schreibzugriff, können vorherige Dateien bereits geändert sein; ein Rollback ist nicht implementiert.
- Bei einem Schreibfehler wird ein Fehlerergebnis ohne vollständige Schreibmetadaten zurückgegeben und der Callback nicht ausgeführt.
- Die Größenprüfung bezieht sich auf bereits vorhandene Dateien, nicht auf die Gesamtgröße aller neuen Inhalte.

### Beispiele

Eine eindeutige Textstelle ändern:

```json
{
  "edits": [
    {
      "path": "src/A.java",
      "old_text": "return 0;",
      "new_text": "return 1;"
    }
  ]
}
```

Eine neue Datei erstellen:

```json
{
  "edits": [
    {
      "path": "src/B.java",
      "old_text": "",
      "new_text": "class B {}\n"
    }
  ]
}
```

Mit einem gültigen Workspace registrieren:
`catalog.Register(filesystem.ApplyPatch{Workspace: workspace})`.
Der Aufruf über `Catalog.Call` benötigt bei expliziter Fähigkeitsauswahl
`tools.CapabilityWrite`.



## Dateien verschieben: filesystem.MoveFile

Quelle: [filesystem/move.go](filesystem/move.go).

`filesystem.MoveFile` verschiebt oder benennt eine einzelne Datei um.
Das Feld `Workspace *tools.Workspace` muss gesetzt sein.
Der optionale Callback `AfterChange func()` wird nach erfolgreichem
Verschieben einmal aufgerufen.

| Methode | Signatur und Rückgabe |
|---|---|
| `filesystem.MoveFile.Name` | `Name() string` liefert `move_file`. |
| `filesystem.MoveFile.Description` | `Description() string` erklärt Verschieben ohne Inhaltsänderung. |
| `filesystem.MoveFile.Schema` | `Schema() tools.Schema` beschreibt die Pflichtfelder `from` und `to`. |
| `filesystem.MoveFile.Capability` | `Capability() tools.Capability` liefert `CapabilityWrite`. |
| `filesystem.MoveFile.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` prüft die Pfade, erstellt fehlende Zielordner und verschiebt mit `os.Rename`. Fehler werden als `Result` zurückgegeben. |

### Argumente und Verhalten

- `from`: nicht leerer relativer Pfad einer vorhandenen Datei.
- `to`: nicht leerer relativer Zielpfad. Ein bereits existierendes Ziel wird vor dem Verschieben zurückgewiesen.
- Beide Pfade werden mit `Workspace.Resolve` geprüft.
- Ordner können nicht als Ganzes verschoben werden.
- Der Dateiinhalt bleibt unverändert. Paketdeklarationen und Imports werden nicht angepasst.
- Vor dem Verschieben wird die gesamte Quelldatei für die Zeilenzählung gelesen. Eine eigene Größen- oder Binärdateiprüfung gibt es hier nicht.
- Scheitert `os.Rename`, gibt es keinen Ersatz durch Kopieren und Löschen. Bereits angelegte Zielordner können bestehen bleiben.
- Der Erfolgstext lautet beispielsweise `moved src/A.java to src/api/A.java (3 lines)`.
- `Writes` meldet entfernte Zeilen am alten Pfad und hinzugefügte Zeilen am neuen Pfad.

Der Kontext wird nicht aktiv ausgewertet. Das Werkzeug besitzt keine eigene
`Limit`-Methode; für seinen Bericht gilt im Katalog `DefaultLimit`.
Zielprüfung und Verschieben sind getrennte Dateisystemoperationen.

```json
{"from":"src/A.java","to":"src/api/A.java"}
```

Registrierung:
`catalog.Register(filesystem.MoveFile{Workspace: workspace})`.
Bei expliziter Fähigkeitsauswahl wird `tools.CapabilityWrite` benötigt.

## Dateien löschen: filesystem.DeleteFile

Quelle: [filesystem/delete.go](filesystem/delete.go).

`filesystem.DeleteFile` entfernt eine einzelne Datei. Das Feld
`Workspace *tools.Workspace` muss gesetzt sein; der optionale Callback
`AfterChange func()` wird nach erfolgreichem Löschen einmal aufgerufen.

| Methode | Signatur und Rückgabe |
|---|---|
| `filesystem.DeleteFile.Name` | `Name() string` liefert `delete_file`. |
| `filesystem.DeleteFile.Description` | `Description() string` erklärt das Löschen einzelner Dateien. |
| `filesystem.DeleteFile.Schema` | `Schema() tools.Schema` beschreibt das Pflichtfeld `path`. |
| `filesystem.DeleteFile.Capability` | `Capability() tools.Capability` liefert `CapabilityWrite`. |
| `filesystem.DeleteFile.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` prüft den Pfad, liest die Datei für die Zeilenzählung und entfernt sie mit `os.Remove`. Fehler werden als `Result` zurückgegeben. |

### Argumente und Verhalten

- `path`: nicht leerer relativer Pfad einer vorhandenen Datei.
- Der Pfad wird mit `Workspace.Resolve` geprüft.
- Ordner, fehlende Dateien sowie nicht lesbare oder nicht löschbare Dateien werden zurückgewiesen.
- Der Inhalt wird vollständig gelesen; eine eigene Größen- oder Binärdateiprüfung gibt es hier nicht.
- Der Erfolgstext lautet beispielsweise `deleted src/A.java (3 lines)`.
- `Writes` enthält den relativen Pfad und die Anzahl entfernter Zeilen.
- Es wird weder geprüft, ob andere Dateien die gelöschte Datei noch verwenden, noch eine Sicherung oder Wiederherstellung angelegt.

Der Kontext wird nicht aktiv ausgewertet. Eine eigene `Limit`-Methode
existiert nicht; für den Bericht gilt im Katalog `DefaultLimit`.

```json
{"path":"src/Unused.java"}
```

Registrierung:
`catalog.Register(filesystem.DeleteFile{Workspace: workspace})`.
Bei expliziter Fähigkeitsauswahl wird `tools.CapabilityWrite` benötigt.

Beide Werkzeuge verwenden die interne Zeilenzählung aus `patch.go`.
Ihre Tests verwenden zusätzlich eine Hilfsfunktion aus `patch_test.go`.



## Code durchsuchen: search.Code

Quelle: [search/search.go](search/search.go).

`search.Code` besitzt das Feld `Workspace *tools.Workspace`. Vor dem Aufruf
mit einem gültigen Workspace initialisieren. Das Werkzeug durchsucht
Textdateien nach einem wörtlichen Suchtext oder einem regulären Ausdruck.

| Methode | Signatur und Rückgabe |
|---|---|
| `search.Code.Name` | `Name() string` liefert `search_code`. |
| `search.Code.Description` | `Description() string` erklärt Textsuche, Ausgabeformat und Zusammenfassung großer Treffermengen. |
| `search.Code.Schema` | `Schema() tools.Schema` liefert die unten beschriebenen Argumente. |
| `search.Code.Capability` | `Capability() tools.Capability` liefert `CapabilityRead`. |
| `search.Code.Limit` | `Limit() tools.Limit` verwendet `DefaultLimit.MaxBytes`, `KeepHead` und einen Hinweis auf Eingrenzung durch Suchtext, Pfad oder Dateimuster. |
| `search.Code.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result` liefert passende Zeilen oder eine Zusammenfassung je Datei. Fehler stehen in `Result`. |

### JSON-Argumente

| Name | Typ | Bedeutung / Standard |
|---|---|---|
| `query` | String, Pflichtfeld | Nicht leerer Suchtext beziehungsweise regulärer Ausdruck. |
| `regex` | Boolean | `false`: wörtliche Suche; `true`: regulärer Ausdruck nach Go-Syntax. |
| `case_sensitive` | Boolean | Standard `false`: Groß-/Kleinschreibung ignorieren. |
| `path` | String | Optionaler relativer Datei- oder Ordnerpfad; leer bedeutet Projektwurzel. |
| `file_pattern` | String | Optionales Glob-Muster auf dem Dateinamen, etwa `*.go`. |
| `max_results` | Integer | Schema-Mindestwert 1; zur Laufzeit bei Werten <= 0 Standard 50. Werte über 200 werden auf 200 begrenzt und mit einem Hinweis gemeldet. |

### Ergebnisse und Grenzen

- Gezählt werden passende **Zeilen**, nicht einzelne Vorkommen innerhalb einer Zeile.
- Bis einschließlich 200 passenden Zeilen lautet die Ausgabe `datei:zeile: text`, nach Dateipfad und innerhalb einer Datei nach Zeilennummer geordnet. `max_results` begrenzt die angezeigten Zeilen, nicht die gesamte Suche.
- Bei mehr als 200 passenden Zeilen erscheint eine Zusammenfassung je Datei: absteigend nach Trefferzahl, bei Gleichstand nach Dateipfad. Sie zeigt höchstens 400 Dateien und nennt weitere ausgelassene Dateien.
- Der angezeigte Zeilentext wird außen getrimmt und nach 200 **Bytes** mit ` ...` gekürzt. Diese Kürzung berücksichtigt keine UTF-8-Zeichengrenzen.
- Ausgeschlossene Ordner, Dateien über `MaxFileSize`, erkannte Binärdateien und nicht lesbare Dateien werden während der Suche ausgelassen.
- Ein leerer Suchtext, ungültige reguläre Ausdrücke oder Dateimuster sowie ein unzulässiger oder fehlender Startpfad führen zu einem Fehlerergebnis.
- Der Kontext wird beim Durchlaufen der Einträge geprüft. Abbruch und einzelne Lesefehler können ein Teilergebnis ergeben; sie werden nicht durchgehend als Fehlerergebnis gemeldet.
- Die Suche meldet keine `Reads`-Metadaten. Der Katalog zählt den Werkzeugaufruf, aber die intern durchsuchten Dateien erhöhen `FileReads` nicht.
- Eigene Zeilenkürzungen und Zusammenfassungen setzen `Result.Truncated` nicht. Dieses Feld kennzeichnet weiterhin eine nachgelagerte Kürzung durch den Katalog.

### Beispiele

Wörtliche Suche in Go-Dateien:

```json
{"query":"NewWorkspace","path":"internal","file_pattern":"*.go","case_sensitive":true}
```

Suche nach Funktionsdeklarationen mit regulärem Ausdruck:

```json
{"query":"^func ","regex":true,"path":"internal/tools","file_pattern":"*.go","max_results":20}
```

Registrierung an einem bereits erzeugten Katalog und Workspace:
`catalog.Register(search.Code{Workspace: workspace})`.
Dafür `multi_agent/internal/tools/search` importieren. Anschließend über
`catalog.Call` mit dem Namen `search_code` und `tools.CapabilityRead` aufrufen.



## Prozessausführung

Quellen: [command.go](command.go), [command_windows.go](command_windows.go)
und [command_unix.go](command_unix.go).

Diese gemeinsame Grundlage führt Programme für spätere Git-, Build- und
Testwerkzeuge aus. Sie implementiert selbst kein Werkzeug für den Katalog.

### `tools.Command`

| Feld | Typ | Bedeutung |
|---|---|---|
| `Dir` | `string` | Arbeitsverzeichnis des Programms. Leer übernimmt das aktuelle Arbeitsverzeichnis. |
| `Name` | `string` | Programmname oder Pfad zur ausführbaren Datei. |
| `Args` | `[]string` | Einzelne Argumente; keine gesamte Befehlszeile. |
| `Timeout` | `time.Duration` | Zeitlimit. Es gibt keinen Standardwert; bei null oder negativem Wert ist die Frist sofort abgelaufen. Eine frühere Frist des übergebenen Kontexts gilt weiterhin. |
| `MaxOutput` | `int` | Maximale gespeicherte Bytes jeweils für stdout und stderr. Einen positiven Wert setzen; null bewahrt keine Ausgabe auf. |
| `KeepLast` | `bool` | `false` bewahrt den Anfang, `true` das Ende der Ausgabe auf. |

### `tools.Command.Run(ctx context.Context) (tools.CommandResult, error)`

Startet das Programm und wartet auf dessen Ende. Die Ausführung erfolgt mit
`exec.CommandContext` ohne Shell: Pipes, Umleitungen und Variablen in
Argumenten werden nicht als Shell-Syntax ausgewertet. Die Methode prüft
weder eine Programmliste noch Workspace-Grenzen; aufrufende Werkzeuge müssen
die zulässigen Programme, Argumente und das Arbeitsverzeichnis bestimmen.

Die Umgebung des laufenden Prozesses wird übernommen und um Vorgaben
ergänzt: `GIT_PAGER=cat`, `PAGER=cat`, `GIT_TERMINAL_PROMPT=0`,
`LC_ALL=C` und `NO_COLOR=1`. Ob ein Programm diese berücksichtigt,
hängt vom Programm ab.

Bei Kontextabbruch oder Zeitüberschreitung versucht die Implementierung,
auch Kindprozesse zu beenden. Unter Windows verwendet sie `taskkill /T /F`;
schlägt dies fehl, beendet sie nur den direkt gestarteten Prozess.
Unter Unix wird eine eigene Prozessgruppe erzeugt und mit `SIGKILL`
beendet. `WaitDelay` begrenzt das zusätzliche Warten auf Prozessende
beziehungsweise offene Ausgabepipes auf zehn Sekunden.

Ein von null verschiedener Exitcode wird im Ergebnis gemeldet und ergibt
bei einem normalen `exec.ExitError` keinen separaten Go-Fehler.
Auch eine Zeitüberschreitung wird im Ergebnis gemeldet. Andere Fehler von
`exec.Cmd.Run`, etwa beim Starten, werden als Go-Fehler mit Programmname
zurückgegeben. Daher immer sowohl `error` als auch `TimedOut` und
`ExitCode` prüfen. Ein expliziter Kontextabbruch setzt `TimedOut` nicht.

### `tools.CommandResult`

| Feld | Typ | Bedeutung |
|---|---|---|
| `Stdout` | `string` | Gespeicherte Standardausgabe. |
| `Stderr` | `string` | Gespeicherte Fehlerausgabe. |
| `ExitCode` | `int` | Exitcode; typischerweise `-1`, wenn kein normaler Exitstatus verfügbar ist. |
| `Cut` | `bool` | Mindestens eine der beiden Ausgaben wurde gekürzt. |
| `TimedOut` | `bool` | Der Ausführungskontext meldet `context.DeadlineExceeded`. |

Die Ausgabebegrenzung arbeitet auf Bytes und kann UTF-8-Zeichen oder
Zeilen durchtrennen. stdout und stderr werden getrennt gesammelt; ihre
zeitliche Reihenfolge zueinander bleibt nicht erhalten.

Der mitübernommene Test `TestLimitedBufferKeepsTheEnd` prüft das Behalten
des Ausgabeendes. Er prüft weder echte Prozessstarts noch das Beenden
von Kindprozessen auf Windows oder Unix.

## Git-Status und Unterschiede

Quelle: [git/git.go](git/git.go). Import: `multi_agent/internal/tools/git`.

`git.Status` und `git.Diff` besitzen jeweils das Feld `Workspace *tools.Workspace`.
Sie lesen den Git-Zustand im Projektordner und verändern weder Index noch Commits.

| Methode | Signatur und Verhalten |
|---|---|
| `git.Status.Name` | `Name() string`: `git_status`. |
| `git.Status.Description` | `Description() string`: Werkzeugbeschreibung für das Modell. |
| `git.Status.Schema` | `Schema() tools.Schema`: Objekt ohne Eingabefelder. |
| `git.Status.Capability` | `Capability() tools.Capability`: `tools.CapabilityRead`. |
| `git.Status.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result`: Branch und geänderte Dateien mit Git-Statuscodes anzeigen. |
| `git.Diff.Name` | `Name() string`: `git_diff`. |
| `git.Diff.Description` | `Description() string`: Beschreibung von Diff und Dateistatistik. |
| `git.Diff.Schema` | `Schema() tools.Schema`: optionale Felder `path`, `staged` und `stat_only`. |
| `git.Diff.Capability` | `Capability() tools.Capability`: `tools.CapabilityRead`. |
| `git.Diff.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result`: Unterschiede oder Statistik ausgeben. |
| `git.Diff.Limit` | `Limit() tools.Limit`: 65 KiB, Ausgabeanfang behalten, Hinweis zur Eingrenzung auf einen Pfad. |

### Eingaben und Vergleichsbasis

`git_status` nimmt `{}` entgegen. Es listet auch noch nicht erfasste Dateien
mit `??`. Der Git-Aufruf wird auf den Projektordner eingegrenzt; bei einem
Projekt unterhalb der Repository-Wurzel wird der Projektpräfix entfernt.

| Feld von `git_diff` | Bedeutung |
|---|---|
| `path` | Optionaler relativer Datei- oder Ordnerpfad, geprüft mit `Workspace.Resolve`; leer wählt das Projekt. |
| `staged` | Standard `false`: Arbeitsverzeichnis gegenüber Index. `true`: Index gegenüber HEAD (`--cached`). |
| `stat_only` | Standard `false`: Unified Diff. `true`: geänderte Dateien und Zeilenzahlen. |

Noch nicht von Git erfasste Dateien erscheinen nicht im Diff.

```json
{"path":"internal/tools","staged":false,"stat_only":true}
```

Jeder interne Git-Prozess hat 30 Sekunden Zeit und bewahrt höchstens
64 KiB je Ausgabestrom auf. `git_status` kann mehrere Prozesse starten.
Git-Startfehler, Zeitüberschreitungen und von null verschiedene Exitcodes
ergeben `IsError: true`. Für Ordner ohne Repository gibt es einen eigenen Hinweis.

Bei gekürzten Diffs versucht das Werkzeug, den letzten unvollständigen
Datei- oder Hunk-Abschnitt zu entfernen, und fügt einen Hinweis an.
Fehlt eine geeignete Grenze, bleibt das Fragment erhalten. Beim Status wird
eine Kürzung des internen Git-Outputs nicht gesondert gemeldet; Dateianzahl
und Liste können dann unvollständig sein. `git_status` verwendet zusätzlich
das Standardlimit des Katalogs. Eigene Kürzungen setzen `Result.Truncated`
nicht; das Feld kennzeichnet die nachgelagerte Katalogkürzung.

## Build prüfen

Quellen: [build/build.go](build/build.go), [build/compiler.go](build/compiler.go)
und [build/validate.go](build/validate.go). Import: `multi_agent/internal/tools/build`.

### Werkzeug `build.Validate`

Das Feld `Workspace *tools.Workspace` bezeichnet das zu prüfende Projekt.

| Methode | Signatur und Verhalten |
|---|---|
| `build.Validate.Name` | `Name() string`: `build_validate`. |
| `build.Validate.Description` | `Description() string`: Beschreibung der Kompilierungsprüfung. |
| `build.Validate.Schema` | `Schema() tools.Schema`: Objekt ohne Eingabefelder, Aufruf mit `{}`. |
| `build.Validate.Capability` | `Capability() tools.Capability`: `tools.CapabilityExecute`. |
| `build.Validate.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result`: kompilieren und Bericht zurückgeben. |
| `build.Validate.Limit` | `Limit() tools.Limit`: `MaxBytes: 0`, keine nachgelagerte Katalogbegrenzung. |

Das Werkzeug kompiliert Haupt- und Testcode mit zehn Minuten Zeitlimit.
Es fordert keine Testausführung an. Buildskripte und konfigurierte Plugins
können dennoch eigene Aktionen ausführen.

| Buildsystem | Erkennung und Kompilierungsaufruf |
|---|---|
| Maven | `pom.xml`; bevorzugt `mvnw` beziehungsweise `mvnw.cmd`, sonst `mvn`; Argumente `-B -q -Dstyle.color=never test-compile`. |
| Gradle | `build.gradle` oder `build.gradle.kts`; bevorzugt `gradlew` beziehungsweise `gradlew.bat`, sonst `gradle`; Argumente `--console=plain -q testClasses`. |
| Go | `go.work` vor `go.mod`; `go list -test -export -f "{{.ImportPath}}" work` beziehungsweise `./...`. |

Die Erkennung prüft ausschließlich den Projektstamm in der Reihenfolge
Maven, Gradle, Go-Workspace, Go-Modul.

**Ergebnis auswerten:** Ein Compilerfehler erzeugt einen Bericht mit
`build failed`, aber für sich allein kein `Result.IsError`. Fehler bei
Erkennung, Start oder Zeitlimit ergeben dagegen `IsError: true`.
Für programmatische Auswertung bietet `build.Compile` das Feld `Check.OK`.

### Öffentliche Build-Hilfen

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `build.System` | Felder `Name string` (maven/gradle/go), `Program string` (Programm/Wrapper), `Packages string` (Go: `./...` oder `work`). |
| `build.Detect` | `Detect(root string) (System, string)`: Buildsystem erkennen; zweite Rückgabe ist eine Problembeschreibung oder leer. |
| `build.System.Run` | `Run(ctx context.Context, workspace *tools.Workspace, args []string, timeout time.Duration) (tools.CommandResult, string)`: Programm mit den übergebenen Argumenten starten; je Stream bis zu 1 MiB vom Ende behalten. Start-/Zeitprobleme und die Meldung `matched no packages` werden als zweite Rückgabe gemeldet. Ein anderer Exitcode ungleich null ist selbst keine solche Meldung. Im regulären Rückgabepfad werden Farbcodes entfernt. |
| `build.Check` | Felder `OK bool`, `Errors []CompilerError`, `Text string` (Bericht), `Problem string` (Erkennungs-/Ausführungsproblem). Bei `Problem != ""` ist `OK` falsch. |
| `build.Compile` | `Compile(ctx context.Context, workspace *tools.Workspace) Check`: erkennen, kompilieren und auswerten; bei Exitcode null `OK: true`, sonst Compilerfehler oder Ausgabeende im Bericht. |
| `build.CompilerError` | Felder `File string` (normalisierter Pfad), `Line int`, `Column int`, `Message string`. Absolute Pfade werden relativ zum Workspace dargestellt; dies ist keine Zugriffsprüfung. |
| `build.CompilerError.String` | `String() string`: `datei:zeile:spalte: meldung`, ohne Spalte bei `Column <= 0`. |
| `build.CompilerErrors` | `CompilerErrors(output string, workspace *tools.Workspace) []CompilerError`: erkennt die implementierten Maven-/javac-/Go-Fehlermuster, unterdrückt Wiederholungen und ergänzt `symbol:`-/`location:`-Details. Nicht erkannte Formate werden ausgelassen; keine vollständige Fehleranalyse beliebiger Compiler. |
| `build.WriteCompilerErrors` | `WriteCompilerErrors(text *strings.Builder, errors []CompilerError)`: Gesamtzahl und höchstens 30 Fehler anhängen, weitere Fehler zählen. |
| `build.WithoutColors` | `WithoutColors(text string) string`: erkannte ANSI-Farbsequenzen sowie entsprechende Sequenzen ohne Escape-Zeichen entfernen. |
| `build.WriteOutputTail` | `WriteOutputTail(text *strings.Builder, output string)`: bis zu 30 letzte Zeilen anhängen, mit einem Kürzungsziel von 20 KiB über `tools.CutLines` und einem Hinweis bei ausgelassenen Bytes. Eine einzelne überlange Zeile kann wegen des zeilenbasierten Kürzens größer bleiben; Einrückung und Berichtstext kommen hinzu. |

Kompilierung kann Buildartefakte und Caches schreiben. Die Berichte enthalten
keine `Writes`-Metadaten und lösen keinen `AfterChange`-Callback aus.
Die Aufzählungsgrenze für Compilerfehler ist keine feste Bytegrenze.

## Erlaubte Programme ausführen

Quellen: [shell/run.go](shell/run.go) und [shell/rules.go](shell/rules.go).
Import: `multi_agent/internal/tools/shell`.

### Werkzeug `shell.RunCommand`

| Feld | Bedeutung |
|---|---|
| `Workspace *tools.Workspace` | Arbeitsverzeichnis für den Prozess. |
| `Rules []shell.Rule` | Erlaubte Programme und Argumentregeln. `nil` verwendet `shell.DefaultRules`; eine explizit leere Liste erlaubt kein Programm. |
| `AfterChange func()` | Optionaler Callback nach jedem Ausführungsversuch, auch bei Startfehlern oder rein lesenden Befehlen. Bei vorab abgewiesenen Eingaben wird er nicht aufgerufen. |

| Methode | Signatur und Verhalten |
|---|---|
| `shell.RunCommand.Name` | `Name() string`: `run_command`. |
| `shell.RunCommand.Description` | `Description() string`: Beschreibung einschließlich der konfigurierten Programme und Unterbefehle. |
| `shell.RunCommand.Schema` | `Schema() tools.Schema`: Eingabefelder aus der folgenden Tabelle. |
| `shell.RunCommand.Capability` | `Capability() tools.Capability`: `tools.CapabilityExecute`. |
| `shell.RunCommand.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result`: Argumente prüfen, Programm starten, Exitcode und Ausgaben melden. |
| `shell.RunCommand.Limit` | `Limit() tools.Limit`: 40 KiB, Ausgabeanfang behalten, zusätzlich zur eigenen Streambegrenzung. |

| Eingabefeld | Bedeutung |
|---|---|
| `command` | Pflichtfeld: Programmname allein, beispielsweise `go`; keine gesamte Befehlszeile. |
| `args` | Optionale Liste einzelner String-Argumente, maximal 50. |
| `timeout_seconds` | Integer; Schema-Mindestwert 1. Ohne positiven Wert zur Laufzeit 120 Sekunden; positive Werte werden auf maximal 1800 Sekunden begrenzt. |

```json
{"command":"go","args":["vet","./..."],"timeout_seconds":120}
```

Das Werkzeug startet ohne Shell und interpretiert keine Pipes, Umleitungen,
Wildcards oder Variablen. Maven-/Gradle-Aufrufe verwenden den passenden
Projektwrapper, wenn die Build-Erkennung ihn findet.

Je Stream bleiben höchstens 16 KiB erhalten, je nach Regel vom Anfang oder
Ende. Nach Kürzungen werden unvollständige Randzeilen nach Möglichkeit
entfernt und ein Hinweis angehängt. Farbcodes werden aus dem Bericht entfernt.
Ein einzelner Stream ohne Zeilenumbruch kann ein abgeschnittenes Fragment behalten.

**Ergebnis auswerten:** Abgewiesene Eingaben, Startfehler und Zeitüberschreitungen
ergeben `IsError: true`. Ein regulärer Exitcode ungleich null wird im Text
gemeldet und setzt allein kein `IsError`. Das Werkzeug meldet keine
dateigenauen `Reads`-/`Writes`-Metadaten.

### `shell.Rule` und `shell.DefaultRules`

`shell.Rule` beschreibt ein zugelassenes Programm:

| Feld | Typ und Bedeutung |
|---|---|
| `Program` | `string`: zugelassener Programmname. |
| `Subcommands` | `[]string`: erlaubte erste Argumente; bei leerer Liste entfällt diese Einschränkung. |
| `Goals` | `bool`: prüft statt nur des ersten Arguments alle Nicht-Flag-Argumente als erlaubte Ziele. |
| `ValueFlags` | `[]string`: Flags, deren nachfolgendes Argument ein Wert statt eines Ziels ist. |
| `TaskPaths` | `bool`: erlaubt bei Zielprüfungen Gradle-Präfixe wie `:order:test`. |
| `Forbidden` | `[]string`: abgewiesene Flagnamen ohne führende Bindestriche. |
| `KeepEnd` | `bool`: bei langer Ausgabe das Ende statt des Anfangs behalten. |

`shell.DefaultRules` ist eine exportierte Variable vom Typ `[]shell.Rule`.
Sie enthält Regeln für `go`, `gofmt`, `git`, `mvn` und `gradle`.
Go erlaubt unter anderem build/vet/test/list/mod/fmt/doc/env/version;
Git erlaubt lesende Unterbefehle wie log/show/diff/status, aber kein
add/commit/push. Maven und Gradle erlauben die in
[rules.go](shell/rules.go) aufgeführten Build-, Test-, Analyse- und Formatierungsziele.

Argumente mit absoluten Pfaden oder einem `..`-Pfadsegment werden geprüft
und abgewiesen, auch Werte hinter `=`. Die Regeln sind keine Sandbox:
Buildskripte und Tests laufen mit den Rechten des ausführenden Prozesses.

### Registrierung der neuen Werkzeuge

An einem bereits erzeugten Katalog und Workspace:

```go
catalog.Register(git.Status{Workspace: workspace})
catalog.Register(git.Diff{Workspace: workspace})
catalog.Register(build.Validate{Workspace: workspace})
catalog.Register(shell.RunCommand{Workspace: workspace})
```

Dafür die oben genannten Pakete importieren. Alternativ registriert `toolset.ForProject(workspace)` alle elf allgemeinen Werkzeuge gemeinsam.

Die mitübernommenen Tests prüfen Git in temporären Repositories mit
eigenen Testcommits, Build-Erkennung und Compilerdiagnosen, echte Go-
Kompilierung sowie Befehlsregeln, Go-Aufrufe und einen Timeout.
Sie führen keine vollständigen Maven- oder Gradle-Builds aus.

## Tests ausführen und Ergebnisse auswerten

Quellen: [testing/run.go](testing/run.go), [testing/args.go](testing/args.go),
[testing/results.go](testing/results.go) und [testing/guard.go](testing/guard.go).
Import: `multi_agent/internal/tools/testing`; bei gleichzeitiger Verwendung
des Go-Standardpakets `testing` beispielsweise den Alias `testtools` verwenden.

### Werkzeug `testing.RunTests`

Das Feld `Workspace *tools.Workspace` legt das Testprojekt fest.

| Methode | Signatur und Verhalten |
|---|---|
| `testing.RunTests.Name` | `Name() string`: `run_tests`. |
| `testing.RunTests.Description` | `Description() string`: Beschreibung von Testausführung und Ergebnisbericht. |
| `testing.RunTests.Schema` | `Schema() tools.Schema`: optionale Felder `tests` und `timeout_seconds`. |
| `testing.RunTests.Capability` | `Capability() tools.Capability`: `tools.CapabilityExecute`. |
| `testing.RunTests.Call` | `Call(ctx context.Context, args json.RawMessage) tools.Result`: Eingaben und optionale Aufrufregeln prüfen, Tests ausführen und Bericht mit Klassenmetadaten sowie Laufzeit zurückgeben. |
| `testing.RunTests.Limit` | `Limit() tools.Limit`: `MaxBytes: 0`; der Katalog kürzt den Bericht nicht zusätzlich. |

| Eingabefeld | Bedeutung |
|---|---|
| `tests` | Optionale Liste von höchstens 50 Selektoren. Leer startet alle Tests, sofern Aufrufregeln dies erlauben. Für Java/Kotlin Klassenname, qualifizierter Klassenname oder `Class#method`; für Go Testfunktionsname. |
| `timeout_seconds` | Integer; Schema-Mindestwert 1. Ohne positiven Wert zur Laufzeit 600 Sekunden, bei positiven Werten höchstens 1800 Sekunden. |

```json
{"tests":["TestAdd"],"timeout_seconds":120}
```

Die Selektorprüfung erlaubt Buchstaben, Ziffern, Unterstriche, `$`, Punkte,
`*` und optional einen Methodenteil nach `#`, mit zusätzlichen Regeln für
das erste Zeichen. Optionen, Leerzeichen und Pfadseparatoren sind unzulässig.
Maven erhält eine durch Kommas getrennte `-Dtest`-Liste; Gradle erhält pro
Selektor `--tests`, wobei `#` in `.` umgewandelt wird.

Go verwendet `go test -count=1 -vet=off -json` und gegebenenfalls ein
verankertes `-run`-Muster aus wörtlich maskierten Selektoren. Deshalb ist
`*` bei Go trotz Zulassung durch das Eingabeschema kein Platzhalter.
Go-Subtestpfade mit `/` werden vom Eingabeformat nicht unterstützt.

### Ergebnisse, Berichte und Nebenwirkungen

Fehlgeschlagene Tests und Compilerfehler stehen im Bericht; sie setzen
für sich allein kein `Result.IsError`. Ungültige Eingaben, abgewiesene
Aufrufregeln, fehlendes Buildsystem, Startprobleme und Zeitüberschreitungen
ergeben dagegen ein Fehlerergebnis. Für strukturierte Auswertung
`testing.Run` und die Felder von `testing.Summary` verwenden.

Ein reguläres Werkzeugergebnis enthält `Seconds` für die Ausführung ab
Beginn des internen `Run`-Aufrufs sowie `Classes` als `[]tools.TestClass`.
Es enthält keine dateigenauen Schreibmetadaten und keinen Änderungs-Callback.

Vor einem Java-Testlauf versucht die Implementierung, `TEST-*.xml` direkt
in folgenden Berichtsordnern unter dem Workspace zu löschen:

- Maven: `target/surefire-reports` und `target/failsafe-reports`.
- Gradle: `build/test-results/test`.

Anschließend liest sie dort nur Berichte mit ausreichend aktuellem
Änderungszeitpunkt (Startzeit minus eine Sekunde). Untermodulordner werden
nicht rekursiv durchsucht. Lösch-, Lese- und XML-Fehler werden dabei
nicht separat gemeldet. Der Maven-Aufruf verwendet die Phase `test`;
er fordert keinen zusätzlichen Failsafe-Integrationstestlauf an.

Go-Ergebnisse werden aus JSON-Ereignissen gewonnen. Der Prozess bewahrt
über `build.System.Run` höchstens 1 MiB je Stream vom Ende auf; bei großer
Go-Ausgabe können frühere Ereignisse und damit Zählwerte fehlen.
Die Gesamtzahl zählt erfasste Ergebnisse einschließlich übersprungener Tests;
Go-Untertests können neben ihrem übergeordneten Test eigene Ergebnisse liefern.

Der Textbericht zeigt höchstens 20 fehlgeschlagene Tests mit jeweils
bis zu zwölf Meldungszeilen und einem Hinweis auf weitere Zeilen.
`MethodResult.Text` behält den vollständigen eingelesenen Fehlertext;
bei Go kann er bereits durch die Prozessausgabe begrenzt sein.
Die Zeilenbegrenzung ist keine feste Bytegrenze. Kompilierungsfehler
und Fehler ohne Testergebnisse nutzen die vorhandenen Build-Berichtshilfen.

### Öffentliche Auswertungs-API

Weitere Quellen: [testing/classes.go](testing/classes.go),
[testing/class.go](testing/class.go), [testing/failedclasses.go](testing/failedclasses.go),
[testing/methods.go](testing/methods.go) und [testing/method.go](testing/method.go).

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `testing.Run` | `Run(ctx context.Context, workspace *tools.Workspace, selectors []string, timeout time.Duration) Summary`: Buildsystem erkennen, Berichte bereinigen, Tests starten und auswerten. Der direkte Aufruf setzt gültige Selektoren voraus und führt weder die Eingabe-/Aufrufprüfungen von `RunTests.Call` noch dessen Zeitlimitvorgaben aus. |
| `testing.ClassResult` | Felder `Class string`, `Tests int`, `Failed int`. Für Go steht `Class` für das Paket; `Failed` umfasst Fehler und fehlgeschlagene Tests, `Tests` auch übersprungene Ergebnisse. |
| `testing.MethodResult` | Felder `Class string`, `Method string`, `Status string`, `Message string` (gekürzt), `Text string` (vollständig eingelesen). Status: `passed`, `failed`, `error` oder `skipped`. Parameterzusätze ab `(`, `[` oder `{` werden aus Methodennamen entfernt; Go-Namen werden hinter dem letzten `/` entnommen. |
| `testing.Summary.Class` | `Class(name string) ClassResult`: summiert passende Klassen über vollständigen oder einfachen Namen; ohne Treffer null Tests, `Class` bleibt der übergebene Name. |
| `testing.Summary.FailedClasses` | `FailedClasses() []string`: einfache Namen von Klassen mit Fehlern, in der Reihenfolge von `Summary.Classes`; keine zusätzliche Sortierung oder Entfernung doppelter einfacher Namen. |
| `testing.Summary.Method` | `Method(class, method string) (MethodResult, bool)`: erster Treffer über einfachen/vollständigen Klassennamen und Methodennamen; ohne Treffer Nullwert und `false`. Bei mehrdeutigen Namen wird nicht zusammengeführt. |

`testing.Summary` enthält:

| Felder | Bedeutung |
|---|---|
| `Tests`, `Passed`, `Failed`, `Errors`, `Skipped` (`int`) | Anzahl erfasster Ergebnisse und deren Statusgruppen. |
| `CompilerErrors int` | Anzahl erkannter Compilerfehler. |
| `ExitCode int` | Exitcode des Buildwerkzeugs im regulären Auswertungspfad. Bei `Problem != ""` nicht als Erfolgsnachweis verwenden. |
| `Classes []ClassResult` | Ergebnisse nach vollständigem Klassen-/Paketnamen sortiert. |
| `Methods []MethodResult` | Ergebnisse nach Klasse und Methode sortiert; mehrere parametrisierte Fälle können denselben normalisierten Methodennamen haben. |
| `Text string` | Lesbarer Ergebnisbericht. |
| `Problem string` | Problem bei Erkennung oder Ausführung; zuerst prüfen. |

## Aufrufkontext und Testlaufzähler

Quelle: [call.go](call.go). Die aufrufende Anwendung entscheidet, ob sie
diese Regeln setzt. Eine Rollenbezeichnung allein aktiviert keine Regel.

### `tools.CallInfo`

| Feld | Typ und Bedeutung |
|---|---|
| `TaskID` | `string`: Aufgabenkennung als Kontextinformation. |
| `Role` | `string`: Rollenname als Kontextinformation, keine automatische Berechtigung. |
| `ExpectedTests` | `[]string`: geplante Testklassen beziehungsweise Selektoren. Bei der Klassenfreigabe wird ein Methodenteil hinter `#` entfernt. |
| `ArchitectureTests` | `[]string`: optional konfigurierte Testklassennamen, die zusätzlich freigegeben und bei ausschließlicher Ausführung nicht auf das Laufbudget angerechnet werden. Dies ist nur Testauswahl-Metadaten; es setzt keine Architekturwerkzeuge oder Repository-Analyse voraus. |
| `Counter` | `*tools.Counter`: gemeinsamer Zähler für die betreffenden Aufrufe; mit `tools.NewCounter()` erstellen. |
| `OnlyPlannedTests` | `bool`: verlangt explizite Selektoren aus den geplanten beziehungsweise zusätzlich freigegebenen Klassen; Wildcards und `..` werden abgewiesen. Eindeutige einfache Namen geplanter Klassen werden qualifiziert. |
| `MaxTestRuns` | `int`: bei positivem Wert explizite Selektoren ohne Wildcards verlangen und Laufbudget prüfen. Für Nicht-Go-Projekte werden ohne `OnlyPlannedTests` zusätzlich Java-/Kotlin-Dateinamen unter `src/test` gesucht. Bei null oder negativem Wert entfällt diese Regel. |

Bei `OnlyPlannedTests` hat die Prüfung geplanter Klassen Vorrang vor der
Existenzprüfung. Die Budgetprüfung kann trotzdem zusätzlich gelten.
Sie benötigt `MaxTestRuns > 0` und einen nicht-nil `Counter`.
Gezählt wird vor dem eigentlichen Teststart; auch ein danach gescheiterter
Start verbraucht einen Aufruf. Eine Ablehnung nach Budgetüberschreitung
erhöht den Zähler ebenfalls. Ausschließlich konfigurierte
`ArchitectureTests` sind von dieser Zählung ausgenommen.

### Kontextfunktionen und `tools.Counter`

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `tools.WithCall` | `WithCall(ctx context.Context, info CallInfo) context.Context`: Aufrufinformationen an einen abgeleiteten Kontext binden. |
| `tools.CallFrom` | `CallFrom(ctx context.Context) (CallInfo, bool)`: Informationen auslesen; `false`, wenn keine hinterlegt sind. |
| `tools.NewCounter` | `NewCounter() *Counter`: initialisierten Zähler mit leerer Map erzeugen. |
| `tools.Counter.Add` | `Add(tool string) int`: Werkzeugzähler erhöhen und neuen Stand zurückgeben; mit Mutex geschützt. |
| `tools.Counter.Count` | `Count(tool string) int`: aktuellen Stand lesen, für unbekannte Namen null; mit Mutex geschützt. |

`tools.Counter` hat keine exportierten Felder. Vor `Add` über den Konstruktor
initialisieren; der Nullwert besitzt keine beschreibbare Map. Die Lebensdauer
des Counters bestimmt den Umfang des Budgets; ein neuer Versuch benötigt
bei gewünschtem Neustart einen neuen Counter.

Registrierung mit dem Importalias `testtools`:

```go
catalog.Register(testtools.RunTests{Workspace: workspace})
```

Die mitübernommenen Tests prüfen Selektoren und Buildargumente, JUnit- und
Go-Ergebnisse, Klassen-/Methodenauswertung, Aufrufregeln, Zähler,
Berichtsbereinigung und echte Go-Testläufe einschließlich fehlschlagender
Tests und Compilerfehler. Vollständige Maven-/Gradle-Testläufe sind darin
nicht enthalten.

## Gemeinsamer Werkzeugkatalog

Quellen: [toolset/toolset.go](toolset/toolset.go),
[toolset/definitions.go](toolset/definitions.go) und [toolset/limits.go](toolset/limits.go).
Import: `multi_agent/internal/tools/toolset`.

| API | Parameter, Rückgabe und Verhalten |
|---|---|
| `toolset.ForProject` | `ForProject(workspace *tools.Workspace) *tools.Catalog`: erzeugt einen neuen Katalog für einen bereits initialisierten, nicht-nil Workspace. Registriert die elf allgemeinen Werkzeuge mit eigener Statistik pro Katalog. |
| `toolset.Definitions` | `Definitions() []tools.Definition`: Beschreibungen und Eingabeschemata aller elf Werkzeuge, nach Namen sortiert. Öffnet kein Projekt und führt kein Werkzeug aus. |
| `toolset.Limits` | `Limits() map[string]tools.Limit`: Ausgabelimit je Werkzeugname. Öffnet kein Projekt und führt kein Werkzeug aus. |

Der Katalog enthält fünf lesende Werkzeuge (`list_files`, `read_file`,
`search_code`, `git_status`, `git_diff`), drei schreibende (`apply_patch`,
`move_file`, `delete_file`) und drei ausführende (`build_validate`,
`run_tests`, `run_command`). Er registriert keine Repository-Intelligence-
oder Architekturwerkzeuge und setzt keine Änderungs-Callbacks.

```go
workspace, err := tools.NewWorkspace(projectPath)
if err != nil {
    return err
}
catalog := toolset.ForProject(workspace)
```

## Werkzeuge über die Kommandozeile aufrufen

Quelle: [cmd/toolcall/main.go](../../cmd/toolcall/main.go).
Die CLI verwendet den gemeinsamen Katalog und benötigt weder API-Schlüssel
noch Sprachmodell. Sie stellt keine exportierte Go-API bereit.

Im Repository-Stamm unter PowerShell:

```powershell
go run ./cmd/toolcall -help
go run ./cmd/toolcall -list
go run ./cmd/toolcall -project . -tool list_files
go run ./cmd/toolcall -project . -tool git_status
```

JSON-Argumente unter Windows PowerShell mit dem Stop-Parsing-Token `--%`
und maskierten Anführungszeichen übergeben:

```powershell
go run ./cmd/toolcall --% -project . -tool read_file -args "{\"path\":\"README.md\"}"
go run ./cmd/toolcall --% -project . -tool read_file -args "{\"path\":\"README.md\"}" -tool2 search_code -args2 "{\"query\":\"toolset\",\"path\":\"internal/tools\"}"
```

`--%` ist hier PowerShell-Syntax für Windows; danach werden beispielsweise
PowerShell-Variablen nicht expandiert. In Shells mit direkter Unterstützung
einfach zitierter JSON-Argumente kann stattdessen
`-args '{"path":"README.md"}'` verwendet werden.

| Option | Bedeutung |
|---|---|
| `-project` | Projektordner, standardmäßig `.`. Bei `-list` wird kein Workspace geöffnet. |
| `-list` | Alle Werkzeugdefinitionen als JSON ausgeben. Nicht mit Aufrufoptionen kombinierbar. |
| `-tool` | Name des ersten Werkzeugs. Ohne `-list` erforderlich. |
| `-args` | JSON-Objekt für das erste Werkzeug, standardmäßig `{}`. |
| `-tool2` | Optionaler zweiter Aufruf im selben Workspace und Katalog. |
| `-args2` | JSON-Objekt für den zweiten Aufruf, standardmäßig `{}`; benötigt `-tool2`. |
| `-help` / `-h` | Hilfe anzeigen. |

Die CLI prüft beide Werkzeugnamen und die JSON-Objektform vor dem ersten
Aufruf. Feldnamen, Pflichtfelder und werkzeugspezifische Eingaben prüft
erst der jeweilige Katalogaufruf. Ein gültiger erster Schreibaufruf wird
nicht zurückgenommen, wenn der zweite später scheitert.

Jeder Aufruf liefert einen Textkopf mit Werkzeugname, Eingaben,
`IsError` und Ausgabelänge in Bytes, gefolgt vom Werkzeugergebnis.
Danach folgt `== stats` mit der gemeinsamen Aufrufstatistik als JSON.
Bei `IsError: true` wird ein zweiter Aufruf nicht mehr gestartet.

Die CLI gibt beim direkten Start folgende Exitcodes zurück:

- `0`: Hilfe/Liste erfolgreich ausgegeben oder alle Ergebnisse ohne `IsError`.
- `1`: Workspace-, Werkzeug-, Abbruch- oder Ausgabefehler.
- `2`: Ungültige CLI-Argumente, unbekannter Werkzeugname oder kein JSON-Objekt.

`go run` kann einen von null verschiedenen Programm-Exitcode selbst als
Exitcode 1 mit einer Meldung wie `exit status 2` weiterreichen.
Für die ursprünglichen Codes das Programm mit
`go build -o toolcall.exe ./cmd/toolcall` bauen und direkt ausführen.
Ein Compilerfehler oder fehlgeschlagener Test im Ergebnistext kann bei
den bestehenden Werkzeugen trotzdem `IsError: false` ergeben.
CLI-Exitcode 0 allein bestätigt deshalb keinen erfolgreichen Build/Test.

Die CLI übergibt keine Rollenbeschränkung und aktiviert keine
`CallInfo`-Testlaufregeln. Explizit aufgerufene Schreib- und
Ausführungswerkzeuge können Dateien verändern. Strg+C bricht den
Ausführungskontext ab; wie schnell ein laufendes Werkzeug reagiert,
hängt von dessen Kontextbehandlung ab.

Die Tests des Katalogs prüfen Registrierung, Fähigkeiten, Definitionen,
Limits und einen gemeinsamen Patch-/Lese-/Suchablauf. CLI-Tests prüfen
unter anderem Hilfe und Argumentfehler, JSON-Ausgabe, Aufrufreihenfolge,
Schreib-/Leseabläufe, Statistik, Abbruch und Ausgabefehler.

```powershell
go test ./internal/tools/... ./cmd/toolcall -count=1
go vet ./internal/tools/... ./cmd/toolcall
```

## Testhilfen

Quelle: [toolstest/toolstest.go](toolstest/toolstest.go).

| Funktion | Parameter, Rückgabe und Verhalten |
|---|---|
| `toolstest.Workspace(t *testing.T, files map[string]string) *tools.Workspace` | Erstellt unter `t.TempDir()` ein Testprojekt. Map-Schlüssel sind relative Pfade, Werte die Dateiinhalte. Ordner werden angelegt. Fehler beenden den Test mit `t.Fatal`. Nur kontrollierte Testpfade übergeben. |
| `toolstest.Call(t *testing.T, catalog *tools.Catalog, name, args string) tools.Result` | Ruft ein Werkzeug mit `context.Background()` und den JSON-Argumenten als String auf. Übergibt keine Fähigkeitsbeschränkung. Der Test muss das Ergebnis selbst prüfen; `IsError` führt hier nicht automatisch zu einem Testfehler. |

## Beispiel: Lesewerkzeuge verwenden

Die folgende Funktion gehört in ein Paket innerhalb dieses Go-Moduls.
Sie liest die erste Seite der README eines übergebenen Projektordners und
ändert keine Dateien.

```go
package example

import (
    "context"
    "encoding/json"
    "fmt"

    "multi_agent/internal/tools"
    "multi_agent/internal/tools/filesystem"
)

func ReadProjectREADME(projectPath string) (string, error) {
    workspace, err := tools.NewWorkspace(projectPath)
    if err != nil {
        return "", err
    }

    catalog := tools.NewCatalog(
        filesystem.ListFiles{Workspace: workspace},
        filesystem.ReadFile{Workspace: workspace},
    )
    result := catalog.Call(
        context.Background(),
        "read_file",
        json.RawMessage(`{"path":"README.md","start_line":1,"end_line":40}`),
        tools.CapabilityRead,
    )
    if result.IsError {
        return "", fmt.Errorf("read_file: %s", result.Content)
    }
    return result.Content, nil
}
```

## Prüfung

Im Repository-Stamm:

```powershell
go test ./internal/tools/... -count=1 -v
go vet ./internal/tools/...
```

Die Tests nutzen temporäre Projekte. Unter Windows kann
`TestWorkspaceRefusesSymlinksOut` übersprungen werden, wenn das Erstellen
symbolischer Verknüpfungen nicht erlaubt ist. Ein übersprungener Test
bestätigt dieses Verhalten auf dem aktuellen System nicht.

Diese README beschreibt ausschließlich den aktuellen Code. Nicht exportierte
Hilfsfunktionen und Testfunktionen sind keine öffentliche API und werden
nicht einzeln als API-Einstiege aufgeführt.
