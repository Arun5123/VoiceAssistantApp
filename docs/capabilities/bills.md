# Bills

## What it does
- **One answer for every bills phrase (bills merge, batch 17, P16a; P20 to P22 follow-ups 2026-12-03):** "any pending bills", "any bills due", "my bills",
  "pay my bills", "upcoming bills", "bill due dates", "what bills are due this week / next week / this month", "what do I need
  to pay this week", "any bills due tomorrow" all get the same answer from billcards (`BillsAnswer`): how many, the total, the
  next three with dates (overdue first), which bills look paid already, then the pop-up cards (all of them). A time in the
  question filters the list ("this week" = today + 6 days plus overdue; "next week" = days 7 to 13; "tomorrow" = today and
  tomorrow; "this month", "next month", "in the next 10 days"). Narrow questions keep their specialists (below).
- **Bill due dates (billdue):** one named bill's date from bill SMS ("when is my EMI due", "when is my electricity bill due",
  "what's my electricity bill due date"), and "stop/start bill alerts" (the 7:30 PM heads-up).
- **Bill planner (billplan):** "plan my bills this month" (calendar view with what is left of the salary), "can I afford my bills",
  "which bill should I pay first", "my salary comes on the 1st".
- **Pending bill cards (billcards, batch 14):** the merged answer opens pop-up cards, one per bill, with Pay-with
  buttons (top 3 apps, "View more"). Paying opens the app after a yes; mark-paid works only after a card opened a payment app
  or when the owner confirms a matched payment SMS (`"looks paid"` offer, `"Shall I mark it paid?"` — P30).
- **Did I pay? (billcheck):** looks at payment SMS for rent, EB, loan EMI, credit card.
- **Dues report (companion/dues, batch 14):** this week, next week and balance; part of the "full report" when companion is on.
- **Plan balance (plan):** data, talktime and validity from the latest operator SMS (Jio, Airtel, Vi, BSNL).

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| billcards (the one answer) | "any pending bills", "what bills are pending", "do I have any bills to pay", "show my unpaid bills", "bills to pay", "any bills due", "my bills", "pay my bills", "upcoming bills", "bill due dates", "any bills due this week", "what bills are due this week", "what do I need to pay this week", "any bills due tomorrow", "what bills are due next week", "what bills are due this month", "what do I have to pay"; recharge: "when is my recharge due", "is my recharge due", "when do I need to recharge" |
| billdue | "when is my emi due", "when is my electricity bill due", "what's my electricity bill due date", "stop bill alerts" |
| billplan | "plan my bills this month", "can I afford my bills", "my salary comes on the 1st", "which bill should I pay first" |
| billcheck | "did I pay the rent", "did I pay the EB bill", "did i pay my loan emi" |
| expenses | "when is my credit card bill due", "how much did I spend on bills" |
| plan | "what's my data balance", "how much data is left", "my talktime", "main balance", "my plan validity" |
| dues (companion) | "companion full report" (FeatureExamples row; "full report" alone also works while companion mode is on). "what do I need to pay this week" is billcards' (must-not row) |

Notes: since the merge, a general bills phrase never depends on which words were used: billcards runs first (early pass) and
takes every general phrase, with or without a time. Narrow phrases it leaves alone: one named bill in the singular ("when is my
electricity bill due"; "any pending electricity bills" is the general answer filtered to electricity), "did I pay", plan / afford /
pay order / salary, validity and balance, spending, reminders ("remind me to pay..."), alerts, scanning, splitting, and anything
about the past ("what bills did I pay last month"). The SMS feature's old bill list is gone; a bills phrase that still reaches it
("when is my bill") gets the same answer. "Remind me to pay the pending bills" is billcards' too: it gives the one answer and then
billdue's "Shall I remind you on the morning it's due?" (P22); a timed reminder ("remind me to pay my bills tomorrow") stays the
reminder built-in's. "Save my bills" is kept as a bills question by decision: bill SMS are already kept, so there is nothing to save.

## Code (packages)
`features/billcards/` (16 classes: `BillCardsIntent` decides general vs narrow and the period, `BillsAnswer` composes the one
answer, `BillCardsData.snapshot` reads pending and paid bills, plus BillCardsActivity), `features/billdue/`, `features/billplan/`, `features/billcheck/`,
`features/companion/dues/` (DuesReport, DuesCore, DuesText), `features/plan/`, shared scans in `features/expenses/` (CardBills),
`features/subscriptions/` (SubscriptionDetector).

## Settings and permissions
- READ_SMS (bill and payment SMS). Notification access helps recharge notices. Pop-up cards use the overlay
  permission (SYSTEM_ALERT_WINDOW) only where the floating widget is used.
- Pay-with buttons open the chosen app; step-aside rules apply (safety-and-privacy.md).

## Known limits
- Bills are only as complete as the SMS and mails on the phone; a missing SMS means a missing bill.
- Dues amounts come from SMS; the "balance known from SMS on <date>" wording is deliberate.
- Mark-paid is never automatic; the owner confirms.
- Locked phone: the merged answer says only how many bills and "Unlock your phone to see the details" (no amounts, no names).
- The dues report is English only (unverified for Tamil).
- A bills question with a time ("what bills are due this week") offers the morning reminder again, as billdue did before the merge;
  a plain list ("any pending bills") does not ask.
- A recharge notice that only quotes a per-unit tariff ("Rs 0.01/sec") has no amount: the answer says "amount not known" rather
  than a tariff figure (P20).
- The report is read aloud on a background thread, and money is spoken only on an unlocked phone (LockPolicy).
