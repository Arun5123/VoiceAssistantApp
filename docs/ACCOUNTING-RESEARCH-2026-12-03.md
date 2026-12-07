# Accounting knowledge for Jarvis: research (2026-12-03)

Owner request: "add accounting knowledge to organise my bills and amounts; the amount debited shows 2 to 5 times for the same
transaction." Research only; the work items are P29 and P30 in [PENDING-ACTIONS.md](PENDING-ACTIONS.md).

## 1. Why one debit is counted 2 to 5 times (code findings)

Jarvis has **four separate money readers**, each with its own rule for "is this the same payment?". Only the ledger matches
across messages; the others only drop an exactly identical SMS text.

| Reader | Used by | Duplicate rule today | Gap |
|---|---|---|---|
| `ledger/LedgerBook.add` + `SmsClassifier` | money book, balances, sheets (`MoneyRows`) | same SMS id within 10 min; same transaction = same amount + direction, and same ref, or within 5 min from a *different* sender with compatible account/party | see 1a-1c |
| `expenses/Spending.fromMessages` + `BankSms` | "where did my money go", spending summaries, `ExpenseAlerts` | `senderCore + body` text identical | bank SMS + UPI app SMS + card SMS for one payment all count |
| `sms/SmsInsights.onSms` → `money/MoneyStore` "(from SMS)" | voice expense log ("my balance this month") | per SMS key | every alert of one payment is a new tracker entry |
| `subscriptions/PaymentSms` | subscriptions, billcheck, billcards, billplan, dues | `senderCore + body` text identical | `SubscriptionDetector` keeps the larger of same-day debits, the rest do not |

On top of that, `ExpenseAlerts` (line ~117) **adds the SMS spending and the tracker spending together**; it skips tracker entries
ending "(from SMS)", which is right, but nothing links a tracker entry the owner said by voice ("I paid 500 for petrol") to the
bank SMS of the same payment.

Ledger gaps (to confirm with tests first):
- **1a. Same SMS, different DLT prefix.** `Parsed.id` hashes the *raw* sender (`AX-HDFCBK` vs `VM-HDFCBK` vs `JD-HDFCBK-S`), so
  one alert delivered twice is not a "same message". `sameTransaction` then refuses it because `Banks.header(sender)` is equal
  ("same sender is never the same transaction"). Result: counted twice. Likely the main cause.
- **1b. One bank, two alerts.** Many banks send a debit alert and a separate UPI/IMPS alert for one payment from the same
  header, sometimes with different reference formats. The same-sender rule blocks the merge unless both carry the same ref.
- **1c. Different refs.** When both messages have a ref but different kinds (UPI RRN vs bank txn no), `refHash` mismatch says
  "different" even inside 5 minutes. A ref mismatch should only win when both refs are the *same kind* (both 12-digit UPI RRN).
- 5 min (`DUP_WINDOW_MS`) is short for card + bank + e-mail alerts; `MoneyRows` already uses 15 min.

## 2. Accounting practice worth adopting (personal-finance scale)

1. **One transaction, many notices.** Reconciliation practice: match on the reference (UTR / RRN) first, then amount plus a time
   window, then merchant/order. Gateways, wallets and banks each report the same payment with different references, so a new
   reference alone does not prove a new payment. Bank systems also use RRN + accounts + amount for duplicate checks.
2. **Transfers are not spending.** Money moved between the owner's own accounts (bank → bank, bank → wallet, and **paying the
   credit-card bill**) is a transfer: one account goes down, another goes up, net worth unchanged. The card *purchases* are the
   expenses; counting the card-bill payment as well is the classic double count. Interest, late fees and GST on fees are real
   expenses. (Jarvis already leaves card-bill payments out of the sheet; spending and the tracker should follow the same rule.)
3. **Double-entry lite.** Every entry has a "from" and a "to" account (Bank HDFC ..1234, Card ICICI ..5678, Cash, Wallet, Income,
   Expense:Food...). Balances are then sums, and the book can check itself: the last SMS balance should equal the previous SMS
   balance minus/plus the entries between them (a reconciliation check that also catches double counts and missed SMS).
4. **Status of a transaction:** pending / done / failed / reversed / refunded. "Money deducted but failed" and auto-reversals
   (NPCI) must net to zero; refunds reduce the category they came from, not count as income.
5. **Categories (a small chart of accounts):** Income (salary, interest, refunds), Expenses (food, groceries, fuel, bills, rent,
   EMI interest, fees, shopping, health, travel, family), Transfers (own accounts, card bill, wallet top-up), Liabilities (loans
   and cards, EMI principal reduces the loan), Assets (bank, cash, FD, gold). EMI = principal (transfer to the loan) + interest
   (expense) when the split is known.
6. **Bills as payables:** a bill SMS creates "due"; a matching payment SMS (same biller, amount within a small tolerance, after the
   bill date) marks it paid automatically *only as a suggestion* (mark-paid stays owner-confirmed by golden rule).
7. **Alert sources are shifting:** some banks (e.g. HDFC) stopped SMS for small UPI payments and send e-mail instead, so any
   future e-mail or notification source must go through the same matcher, or it adds a new duplicate.

Not allowed by the golden rules: Account Aggregator / bank APIs (keys, licences, data leaves the phone). Everything above is
on-phone logic.

## Sources
- [AI Accountant: detecting duplicates across bank files](https://www.aiaccountant.com/blog/detect-duplicates-across-bank-files)
- [AI Accountant: wallet and UPI feed normalisation](https://www.aiaccountant.com/blog/wallet-and-upi-feed-normalisation)
- [Oracle banking payments: duplicate check (RRN)](https://docs.oracle.com/en/industries/financial-services/banking-payments/14.8.1.0.0/iniug/duplicate-check_2.html)
- [PhonePe: payment reconciliation errors](https://business.phonepe.com/articles/payment-reconciliation-errors-common-causes-and-how-to-fix-them)
- [PhonePe: UPI failed but money deducted](https://business.phonepe.com/articles/upi-transaction-failed-but-money-deducted-complete-resolution-guide)
- [Business Standard: HDFC stops SMS for UPI up to Rs 100](https://www.business-standard.com/finance/personal-finance/hdfc-bank-to-stop-sms-alerts-for-upi-payments-up-to-rs-100-check-details-124052901252_1.html)
- [Rocket Money: credit card payments are transfers](https://help.rocketmoney.com/en/articles/3584527-working-with-credit-card-payments-transfers)
- [Monarch: transfers and net worth](https://help.monarch.com/hc/en-us/articles/360048393292)
- [Simplifi: categorising card payments, interest as expense](https://info.quicken.com/sim/how-to-categorize-credit-card-payments)
- [GnuCash guide: credit card account concepts](https://wiki.gnucash.org/docs/C/gnucash-guide/cc-concepts1.html)
- [PocketSmith: transfers](https://learn.pocketsmith.com/article/512-transfers)
