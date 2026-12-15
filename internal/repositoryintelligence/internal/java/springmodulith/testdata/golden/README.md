# Regression fixtures

The eight notjusttours JSON files were copied unchanged from the existing
regression baseline for source commit 50f93f706aa1d0304317d585282d60b5e7a919a2.
They were not regenerated from the current analyzer output.

The comparison ignores only its existing excluded fields, the top-level
project location (checked against the actual input separately), and CRLF/LF
differences in source fragments. Empty masked-comment lines also ignore padding
left by CRLF masking; fragments containing Java text blocks retain that whitespace.
Semantic values, nonblank whitespace and list order remain checked.

The other sample projects are optional external checkouts with their existing
external regression baselines.
