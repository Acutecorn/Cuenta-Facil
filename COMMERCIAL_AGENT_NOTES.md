# Commercial UI update
Customer-first home; automatic dictation from account actions; direct product/price focus, Done keyboard, Borrar/Editar labels. Collection uses Android speech and requires manual confirmation. Ledger unchanged. Verify build, permissions, spoken amounts, focus and personal regression on device. No local build performed.

## Mandatory usability requirements for future work (personal and commercial)
- Design for non-technical users who ask before experimenting. Use everyday Argentine Spanish, explicit action labels, visible controls, sensible defaults, and actionable errors. Do not rely on icons alone, hidden gestures or discovery.
- Every keyboard input requests IME Done/OK, confirms input and dismisses keyboard without silently committing financial transactions. Keep visible Listo where keyboard cannot honor IME.
- Every user-created list entry, including saved transactions, must be editable; tap values to edit directly. Recalculate balances and summaries and validate ledger invariants after edits. Confirm destructive actions or provide undo.
- These are requirements, not a claim that existing screens comply. Audit all screens and test with novice users; preserve accessibility, large touch targets and personal/commercial isolation.

## Commercial audit
Performance APK only (including Telegram). Customer/search/money/batch/API fields request Done. Saved sales and payments have explicit edit actions; preserve IDs, validate balances and prevent negative debt. Added ledger edit tests. Verify on device; keyboard labels depend on IME. No local build.
