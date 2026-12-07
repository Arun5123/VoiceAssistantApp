# Shopping and orders

## What it does
- **Shop search and compare (shop):** searches Flipkart, Shopsy, Meesho, Blinkit and others through accessibility,
  reads up to about 30 items (scrolls up to 4 to 6 screens, stops at repeats or end of list), and ranks by price.
  "Not deliverable" and "currently unavailable" items are dropped.
- **Cross-app compare:** groups the same product across apps, cheapest first, in a numbered pop-up.
- **Add to cart:** "add number N to the cart" or the pop-up's Add to cart button. Jarvis verifies the cart after the tap.
  It never presses Buy or Pay. **OFF by default since batch 15 (D6)** until it passes a phone test: searches, compare, open the item and
  open the cart still work; any add (spoken number, "add it to my cart", the pop-up button, "buy my grocery list on Blinkit") answers
  "Adding to the cart is off until it passes a phone test; say "turn on add to cart" to switch it on." and presses nothing; the
  "Shall I add one to the cart?" question is not asked while off. Switch: "turn on add to cart" / "turn off add to cart" /
  "is add to cart on" (store `shop`, key `cart_on`, `CartGate`; no older key existed, so every install starts off). When on, the
  rules are unchanged: only Add to cart, only after a spoken number or yes.
- **Food and grocery:** "I want a burger", "best biryani near me", "what offers on Swiggy".
- **Cards:** "my cards", "which card should I use" (cards the owner told Jarvis about; card digits only).
- **Delivery tracking (delivery, batch 14):** finds order and delivery messages (SMS, saved WhatsApp, Gmail,
  notification text) and answers "any deliveries today" and "where is my order". 8 AM heads-up, ON by default ("turn off delivery alerts" stops it).

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| shop | "my cards", "I want a burger", "best biryani near me", "what offers on Swiggy", "which card should I use", "buy my grocery list on Blinkit", "search poco m8 on amazon", "is the poco m8 cheaper on amazon", "compare prices for poco m7", "cheapest milk" |
| shop (add-to-cart switch, batch 15) | "turn on add to cart", "turn off add to cart", "is add to cart on" |
| shop (follow-ups; only right after a search, so no FeatureExamples x row: pinned by `CompareVoiceTest.docFollowUpsRouteOnlyAfterASearch`) | "sort by price", "search another one", "add it to my cart", "add number N to the cart" (N = a row number from the pop-up) |
| delivery | "any deliveries today", "what's being delivered today", "where is my order", "track my Flipkart order", "delivery heads up at 8 am", "turn off delivery alerts" |

Phone phrases "order biryani on Swiggy" and "book a cab" stay with the phone feature (phone-and-device.md).

## Code (packages)
`features/shop/` (30 files: ShopFeature, ScrollRead, Ranker, Compare, ShopActivity, ShopCart, CartCheck, AddReport),
`features/delivery/` (13 files: DeliveryParser, DeliveryRules, DeliveryStore, DeliveryReceiver, DeliveryFeature).

## Settings and permissions
- **Accessibility service** (Jarvis, ON) is required for reading shop apps. Without it, shop says so.
- **Notification access** and SMS (READ_SMS) for delivery messages; Gmail and WhatsApp are read from saved messages (companion).
- Amazon is installed-but-WebView: its items are not readable (unverified on the phone).

## Known limits
- Live scroll and add-to-cart were verified on captured fixtures, not on a live session: unverified on the phone.
- Prices and availability come from the app's screen at that moment; they can change before checkout.
- Add to cart is verified by reading the cart after the tap; if the cart cannot be read, Jarvis says "could not confirm".
- Card details stay on the phone; exact storage fields are unverified, so check the shop code before relying on them.
