# Gemini experiment
Separate Android application ID: com.cuentafacil.geminitest. It installs alongside the offline application and has its own data.
1. Create a dedicated free-tier project at https://aistudio.google.com/apikey. Do not enable billing. Restrict its key to Gemini API if available.
2. Open Cuenta Fácil Gemini > Dictar compras. Cancel normal dictation if it starts, then Configurar Gemini. Enter your own key and confirm.
3. Return to the home screen and tap Dictar compras. Speak with pauses, then Terminar dictado. Review every price before saving.
The app cannot verify billing tier; a billing-enabled key can incur charges. It uses one fixed free-tier-eligible model, no tools, no automatic retries or paid-model fallback. Quotas vary. Google may use free-tier audio for service improvement. The key is encrypted locally via Android Keystore, never compiled into the APK, but direct client-side keys are not suitable for production distribution. Audio is recorded in private cache, deleted on success, cancellation or leaving the screen. On failure it is retained while the editor stays open for manual retry. Normal dictation is available; it cannot recover a failed cloud recording, so re-dictation is needed. Single-expense dictation is unchanged. No database schema changes.

## Branch rule — font scaling and readability

Support large font sizes, but do not preserve a layout structure if it becomes harder to understand. Adjust component text sizes, spacing, grouping, and layout as needed so the screen remains clear and easy to read. Prioritize readability, clear hierarchy, and user comprehension over strict visual consistency across all font scales.

## Personal-use day and shopping-list redesign (2026-12-20)
- gemini-test only: adapt commercial-dev concept 3 to personal expenses. Home and History show day navigation cards; tapping a day opens a dedicated screen containing full chronological shopping lists and individual expenses. No nested expand/collapse.
- The day title has a distinct high-contrast header, while list names use separate neutral group headers. The day total shows only the sum of recorded expenses; list totals remain separate.
- Green name/price fields stack within one product card, with independent tap targets and visible Save/Cancel actions. Inline saves reuse ExpenseViewModel.save and preserve the expense ID, timestamp, category, paid status, and batch membership. Unsaved edits ask for confirmation before navigating back.
- Category controls are hidden in both expense editors, expense row display, and the monthly category breakdown. Existing stored categories remain intact; new expenses retain their automatic/default categories. No database migration.
- Device checklist: navigation and scroll restoration; inline save/cancel/Android back; long labels and five-figure prices; shopping list options; 1.0, 1.3, 1.5, 1.8, 2.0 font scales; narrow screens; light/dark modes; backups and Resumen.

- Follow-up: keep an explicit per-product options action inside every shopping list so users can mark a product paid/pending or delete it without relying on long press. Preserve undo flow.
