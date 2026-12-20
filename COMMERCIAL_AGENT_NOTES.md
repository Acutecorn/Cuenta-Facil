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

## Receipt layout correction (8615c90; user screenshots 2026-12-20)
- Screenshots showed previous full-width name AND price boxes stacked independently at large Android font sizes, repetitive fiado totals, overly tall date/receipt summaries, verbose buttons wrapping, and plural text "1 productos".
- Compact account day header: date, movement count, daily fiado total, short "Ver día"/"Ocultar día" labels; optional collected amount remains.
- Compact receipt header: fiado number, time, product count and total once. Removes redundant amount footer and repeating editing hint from every fiado. Uses short "Ver productos"/"Ocultar productos" buttons.
- Individual products have ONE shared green-bordered row, with separately clickable name and price and pencil markers. At very high font scale (>=1.3), both targets stack within the SAME bordered item with a divider, not as two unrelated full-width cards. Touch targets >=48dp. An editing hint appears once above the date groups.
- Existing inline editing, full receipt editing, deletion/undo, automatic backups and balance validation were left untouched. No storage schema changes. Test on 1.0, 1.3, 1.5, 1.8 and 2.0 font scales, light/dark mode, narrow phone widths, long product names and five-figure amounts. Verify build outcome separately.

- Follow-up adjustment e268eb9: stack individually tappable name and price INSIDE a single grouped product card at font scale >=1.3; normal-font rows reserve more horizontal width for prices.

## Commercial branch rule: adaptive typography and readable layouts (2026-12-20)
Keep font size compatibility but do not sacrifice design readability. Adjust specific text styles, spacing, and component arrangement when needed for a layout that is easier to understand; preserve accessible touch areas and avoid clipping and overlapping text. Prefer comprehension and hierarchy to identical geometry at all Android system font sizes.

## Concept 3: Client > day > fully visible fiado receipts
- Replace the client account's nested day/receipt collapsible lists with one-click day summary cards. Each shows Hoy/Ayer/date, number of fiados, sum of full fiado-list totals, and an explicit "Ver fiados del día" label.
- Tap day to navigate to a dedicated full-page chronological receipt list. Every fiado's products, separate green tap-to-edit name and price fields, and transaction total are visible at once. No collapsible lists.
- Preserve inline and full-list editing with original sale identity; save through ViewModel's ledger validation and automatic backups. Maintain undoable delete; confirm unsaved inline changes on Android back/button navigation; preserve day scroll state while editing.
- Keep access to existing cobros using "Ver cobros registrados" from the client account and preserve the global Movimientos tab.
- No data schema changes or edits to personal/gemini-test branches.
- Verify on phone at normal/large system fonts and long product names/prices, and check CI performance build result.
