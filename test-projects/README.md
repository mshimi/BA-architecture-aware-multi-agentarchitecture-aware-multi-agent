# Testprojekte

`notjusttours/` enthaelt die fuer Build und Tests ausgewaehlten Dateien von
[NotJustTours](https://github.com/mshimi/notjusttours), Quellcommit
`50f93f706aa1d0304317d585282d60b5e7a919a2`.

Enthalten sind Quellcode, Tests, Maven-Builddateien, die Beispielkonfiguration
und die Compose-Datei. Die kopierten Dateien wurden unveraendert uebernommen.
Dies ist eine Dateiauswahl, kein vollstaendiger Checkout: Git-Historie,
Agenten-Hooks, TandemKit und weitere Hilfsskripte sind nicht enthalten.

Die Repository-Intelligence-Tests bevorzugen diesen lokalen Snapshot.
Ihre Erwartungen und Regressionstests pruefen dessen analysierte Struktur.
Fuer nicht mitgelieferte Beispiele koennen weiterhin externe Git-Checkouts
verwendet werden; dort gelten die bisherigen Commit- und Sauberkeitspruefungen.

Die Benchmark-Vorbereitung arbeitet auf gesonderten Kopien und wendet den
konfigurierten Baseline-Patch erst dort an.
