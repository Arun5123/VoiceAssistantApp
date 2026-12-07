# Money

## What it does
- **Ledger / money book:** reads bank, card and UPI SMS on the phone (never sent out) and answers balances,
  credits, debits, salary, and "who paid me". Money is never spoken on a locked phone.
- **Expenses:** spending by month, week, day or category, from bank SMS and card statements.
- **Voice expense log (money):** "I spent 250 rupees on lunch", "got 5000 salary", monthly budget.
- **Subscriptions:** finds recurring payments in SMS and lists them; can stop tracking one.
- **Split bills:** splits an amount between people and tracks who owes whom.
- **Interest schemes (schemes):** small-savings and FD rates from a bundled table, with the as-of date spoken.
- **Excel money sheets (sheets, batch 14):** writes an .xlsx of transactions, monthly totals and dues; shown in-app
  and shareable. Sharing asks for a spoken yes.
- **UPI pay (pay):** "pay Ravi 200" opens a UPI app with payee and amount filled in, after a yes. The owner enters the PIN.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| ledger | "what's my balance", "show my messages", "sort my messages", "did my salary come", "open my money book", "any spam messages today", "balance in HDFC", "show my last 5 transactions", "check my money book", "any double entries" |
| expenses | "where did my money go", "how much did I spend on food", "how much did I really spend this month", "spending summary", "am i overspending" |
| money | "I bought milk for 50 rupees", "I spent 250 rupees on lunch", "my salary is 60000", "my balance this month" |
| subscriptions | "what subscriptions do I have", "stop tracking Netflix", "how much do I spend on subscriptions", "I cancelled Spotify" |
| splitbill | "Ravi paid me back", "split the bill", "do I owe anyone" |
| schemes | "best interest scheme", "my FD gives 6.5 percent", "where should I keep 1 lakh for 1 year", "best FD rates" |
| sheets | "show my income and spends", "open my money sheet", "export my spends to Excel", "share my money sheet", "show my app usage hours", "how many hours did I use Instagram this week" |
| pay | "pay Ravi 200", "pay amma 250", "send ravi 200" |

## Code (packages)
`features/ledger/`, `features/expenses/`, `features/money/`, `features/subscriptions/`, `features/splitbill/`,
`features/schemes/`, `features/sheets/` (Xlsx writer, MoneyRows, SheetsActivity), `features/pay/` (UpiPayFeature),
`features/companion/dues/` (see bills.md).

## Settings and permissions
- READ_SMS (bank SMS; the ledger and expenses read it on the phone only).
- Sheets: app-usage tab needs Usage access (Settings > Apps > Special access > Usage data access > Jarvis).
- Pay: no permission to complete a payment; Jarvis only opens the app. Step-aside for payment apps: safety-and-privacy.md.

## Known limits
- Balances come from the last bank SMS; the date is spoken. "Balance known from SMS on <date>" is the honest wording.
- Card bill payments are not counted as spending in the sheets.
- Pay never completes a transaction; the owner enters the UPI PIN in the UPI app.
- Sheets use a small library-free writer, checked by unzip and XML well-formedness only; opening in Excel is unverified.

## Duplicate purchases, transfers, and accounting rules (P29, P30)
- A card spend and the bank/UPI payment message for the same purchase (same amount, within 15 minutes) are one purchase: the Excel/in-app
  money sheet keeps only the card spend (`features/sheets/MoneyRows.duplicatesOfCardSpends`). Card bill payments and own-account transfers
  (matched bank↔bank moves or debits to own banks/self) stay as uncounted `"Card bill payment"` / `"Transfer"` rows across spending,
  tracker, and sheet; card interest, late fees, and GST stay expenses.
- `SameTxn` (`features/ledger/SameTxn`) provides a shared 15-minute cross-channel deduplication window and own-account transfer matcher across
  `LedgerBook`, `Spending.fromMessages`, `PaymentSms.fromMessages`, and voice-tracker linking (`ExpenseAlerts` / `Spending.fromTracker`).
- `MoneyRows.fromManual` skips entries imported from SMS (`"(from SMS)"`).
- Bank/card refunds and reversals (`"reversed to your a/c"`) net out against spending/category totals rather than adding income.
- EMI principal/interest splits (when stated in SMS) record principal as uncounted repayment and interest as an expense; `"check my money book"`
  and `"any double entries"` run balance reconciliation + duplicate audits (lock-gated).
