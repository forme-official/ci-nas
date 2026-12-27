# Apple setup needed before TestFlight

Ciúnas is three pieces, each with its own bundle ID. Each one uses Screen Time,
so **each needs its own Family Controls (Distribution) approval** from Apple.

| Piece | Bundle ID | What it does |
|---|---|---|
| The app | `com.forme-official.ciunas` | Everything the user sees |
| Shield | `com.forme-official.ciunas.shield` | The "blocked" screen in Ciúnas colours |
| Monitor | `com.forme-official.ciunas.monitor` | Ends timed blocks and breaks, even with the app closed |

Steps, once the Apple Developer Program membership is active:

1. In Certificates, Identifiers & Profiles, register the three bundle IDs above.
2. Register the App Group `group.com.forme-official.ciunas` and turn it on for
   the app and for Monitor. It lets them share the current block.
3. Turn on NFC Tag Reading for the app.
4. Request Family Controls (Distribution) for all three bundle IDs. Apple reviews
   these by hand and it can take days or weeks.
5. Create the app in App Store Connect with `com.forme-official.ciunas`.
6. Create an App Store Connect API key and add it to the GitHub repository as
   secrets. Never commit it or paste it into chat.

Paid emergency unblocks also need, in App Store Connect:

- the Paid Apps Agreement, bank and tax details, all showing Active;
- a **Consumable** in-app purchase with the product ID `ciunas.unblock.one`.
  The app shows whatever price is set there.

Until both are done the app says buying is not available.

## To do on the next build

- **Build with Xcode 27 (iOS 27 SDK).** Apple refuses uploads made with
  anything older from April 2027 (warning ITMS-90725, seen on build 16, which
  used the iOS 26.2 SDK). In `.github/workflows/testflight.yml`, move to a
  GitHub Mac that has Xcode 27 and raise the minimum version check to 27. Then
  test on an iPhone, as a new SDK can change how screens look.
