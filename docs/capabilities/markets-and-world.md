# Markets and world

All of this is **information only**. Jarvis never places a trade, never opens a broker's order screen, and adds
the "information, not advice" line once a day. Data comes from public pages (no keys) and is stored on the phone.

## What it does
- **Trader (trader):** price alerts ("tell me when Reliance crosses 3000"), top gainers, sectors, international gold,
  position size, SIP maths, NSE holidays, expiry, IPO dates, trade log ("log trade: bought 50 Tata Power at 410").
- **Shares (invest):** prices, watchlist, dividends, "I bought 10 TCS at 3500" (recorded, never acted on).
- **Fundamentals (fundamentals):** facts only (PE, profit, debt, promoter holding, pledges, EPS, ROE), comparisons, portfolio review.
- **Markets (markets, batch 14):** breakout scanner (India and US large caps), rupee against USD/EUR/GBP/AED/SGD/JPY,
  gold and silver in India, USA and Dubai (India and Dubai marked as estimates).
- **World (world, batch 14):** "Know your world" screen; breaking news, Tamil Nadu and India news, world news,
  and a daily brief at 9 PM. Its Markets section has a **COMEX gold** block (`markets/GoldOutlook`): COMEX in USD/oz and
  INR/10 g with the change since yesterday, a landed estimate with 6% import duty + 3% GST (24K/22K), and the likely direction
  of Indian gold at the next shop opening (about 9:30-10:30 AM) from the COMEX move and the rupee move together. Below it,
  **Gold selling price India (Coimbatore)** (`markets/CityGold`): the real jewellers' rate from Groww's public page, 24K/22K per
  10 g, the gap above COMEX + duty, and a note on what makes the difference. Four news feeds, de-duplicated and clustered on the phone; a LIVE strip shows market data.
  Lakh and crore amounts are read in Indian grouping.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| trader | "top gainers", "nifty expiry", "market holidays", "international gold price", "which sectors are strong", "tell me when Reliance crosses 3000", "dollar rate", "position size", "SIP of 5000 at 12 percent for 10 years", "any IPO open", "log trade" |
| invest | "how is Reliance doing", "add Infosys to my watchlist", "any dividends coming", "any investment ideas", "how is the market", "I bought 10 TCS at 3500" |
| fundamentals | "PE of Infosys", "analyse my portfolio", "fundamentals of Infosys", "is Tata Power's debt high", "promoter holding in Adani Ports", "compare TCS and Infosys", "market cap of ITC" |
| markets | "today's breakouts", "breakout stocks in India", "US breakout stocks", "gold rate today in Dubai", "gold price in India", "silver rate in Dubai", "currency update", "rupee against the euro", "refresh the market data", "stop the market scans" |
| world | "know your world", "what's the breaking news", "Tamil Nadu news", "India news", "world news", "today's brief", "what happened today", "turn off breaking news alerts", "turn off the evening world brief" |

## Code (packages)
`features/trader/`, `features/invest/`, `features/fundamentals/`, `features/markets/` (19 classes, MarketsStore, MarketsClock),
`features/world/` (22 classes, WorldActivity, WorldReceiver, world widget), `features/tamil/` (market holidays are not Tamil Nadu holidays).

## Settings and permissions
- INTERNET only (no key). Notification and scheduled alarms for scans and the brief (exact alarms, POST_NOTIFICATIONS).
- Widget: add from the home screen (see phone-and-device.md).

## Known limits
- Scanner and quotes come from public pages; they can be delayed or change layout. Dates are spoken when stale.
- Breakout rule: 20-day high with 1.5x volume, 52-week high, or a gap-up above 2% that holds (top 10 per market).
- India and Dubai gold are estimates, not exchange quotes.
- COMEX gold block: import duty (6%) and GST (3%) are constants in `GoldOutlook`; change them there if the budget changes them.
  Dealer premium, local demand and making charges are not included, and MCX is not read (no free source wired). Rates refresh
  every 30 minutes 9:00-23:30 IST on weekdays, so a midnight look shows the 23:30 reading. Screen only (not spoken yet). Not
  checked on the phone yet.
- Gold selling price: city fixed to Coimbatore (`CityGold.DEFAULT_CITY`); Groww's page layout can change (the answer then
  disappears, nothing wrong is shown). Read only during the rates window, at most every 2 hours. Excludes GST and making charges.
- Batch 14 LIVE strip and widget are not verified on the phone yet (unverified).
- Market answers are English only as far as checked (Tamil: unverified).
