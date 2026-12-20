# Commercial UI update
Customer-first home; automatic dictation from account actions; direct product/price focus, Done keyboard, Borrar/Editar labels. Collection uses Android speech and requires manual confirmation. Ledger unchanged. Verify build, permissions, spoken amounts, focus and personal regression on device. No local build performed.

## Mandatory usability requirements for future work (personal and commercial)
- Design for non-technical users who ask before experimenting. Use everyday Argentine Spanish, explicit action labels, visible controls, sensible defaults, and actionable errors. Do not rely on icons alone, hidden gestures or discovery.
- Every keyboard input requests IME Done/OK, confirms input and dismisses keyboard without silently committing financial transactions. Keep visible Listo where keyboard cannot honor IME.
- Every user-created list entry, including saved transactions, must be editable; tap values to edit directly. Recalculate balances and summaries and validate ledger invariants after edits. Confirm destructive actions or provide undo.
- These are requirements, not a claim that existing screens comply. Audit all screens and test with novice users; preserve accessibility, large touch targets and personal/commercial isolation.

## Commercial audit
Performance APK only (including Telegram). Customer/search/money/batch/API fields request Done. Saved sales and payments have explicit edit actions; preserve IDs, validate balances and prevent negative debt. Added ledger edit tests. Verify on device; keyboard labels depend on IME. No local build.

## 2026-12-20 commercial-only navigation
- Commercial APK starts directly in commercial mode. Personal mode switch hidden; personal app remains on separate branch.
- Customer account actions: Registrar fiado first; Registrar compra removed; Registrar cobro remains when balance is positive.
- Fully fiado movement displays its title and amount once; partial payments still show remaining fiado balance.
- Back from product list (hardware/system or Volver) asks whether to discard unsaved changes; default safe choice is to continue editing.
- Confirm behavior and build on Android; only performance artifact should be built.

- Commercial automatic backups use a user-selected SAF folder, verified JSON snapshots after successful mutations and restore. Undo deletion is available until the next successful mutation or process restart. Deletion rejects negative balances and archived customers with debt. Device/build verification pending.


## Client receipt redesign (cb0d5c9)
- Client account only: collapsible dates, today open, older dates closed; separate numbered receipts, product prices, individual and daily totals. Green bordered editable fields with pencil indicators and 48dp minimum targets; stack at large font scales.
- Inline name/price edits use existing saveSale/replaceSale validation and automatic backup; preserve IDs, timestamps, customer and payment semantics. Full-list editor and deletion/undo retained. Unsaved inline changes require discard confirmation; first back closes editor rather than leaving account. Account scroll and expansion state retained across full-list editing.
- Fixed pre-existing missing delete callback parameter in MovementCard. No storage schema changes. Performance-only workflow unchanged.
- Verification: source review only; Android compile/device tests pending. Test inline save/rejection, back/IME, large fonts, deletion/undo and automatic backup after edits.
