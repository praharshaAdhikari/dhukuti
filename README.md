# Dhukuti

A native Android app that tracks spending, income and loans between friends. It reads payments from **eSewa, Siddhartha Bank, Nabil Bank and Global IME Bank**, so nothing has to be typed in by hand.

The banks don't notify you of every payment, and exporting a statement from each app by hand every few days is a chore. Dhukuti reads the statement pages on the phone's own screen instead. It has no internet permission, so nothing it reads can leave the phone.

| Home | Activity | Trends |
|---|---|---|
| ![Home](docs/home.png) | ![Activity](docs/activity.png) | ![Trends](docs/trends.png) |

| Friends | Update accounts | Saved passwords |
|---|---|---|
| ![Friends](docs/friends.png) | ![Update accounts](docs/sync.png) | ![Saved passwords](docs/danger.png) |

All names and amounts in the screenshots are made up.

## Features

**Reading payments**
- Reads the statement and payment history pages of all four apps through an Android accessibility service.
- Saves eSewa payments as their notifications arrive.
- Counts a payment once, even when it shows up on several pages or in a notification too.
- Recognises money moved between your own accounts, so a transfer isn't counted as spending.
- Tells you when a statement was scrolled too fast and payments may have been skipped.

**Sorting**
- Categories: Tea, Snacks, Meat, Meals, Groceries, Petrol, Servicing, Incense, Income and Other.
- Sorts clear cases by name, such as fuel or a coffee shop. You sort the rest.
- Can remember a category for a shop.
- Cash payments can be added by hand.

**Friends**
- Tracks money lent, borrowed, got back and paid back, with a note on what each loan was for.
- Splits one payment between friends. Only your share counts as your spending.
- Paying a friend back for something they bought you, such as snacks, counts as spending on snacks.
- Shows the full history with each friend. Loans added by hand can be edited.
- A repayment can clear a debt but never turn it round.

**Overview**
- Spending for the last 7 days, the daily average, and where the money went.
- Money in and out by week, and each category compared with last week.
- The balance of each account and the total. An amount that must stay in an account can be left out of what you have to spend.

**Updating**
- Opens each app in turn, goes to the statement, and reads back to where the last update stopped.
- Two ways to sign in: your fingerprint, or saved passwords.

## Flows

### From a payment to a category

```mermaid
flowchart LR
    A[Statement page] --> C[Read the rows]
    B[eSewa notification] --> C
    C --> D{Seen before?}
    D -- yes --> E[Fill in missing details]
    D -- no --> F[New payment]
    E --> G[Link transfers between own accounts]
    F --> G
    G --> H{Known shop or clear name?}
    H -- yes --> I[Sorted]
    H -- no --> J[Asked about on Home]
    J --> I
```

### Update accounts

```mermaid
flowchart TD
    S[Tap Start] --> M{Sign-in mode}
    M -- Saved passwords --> U[One fingerprint unlocks the passwords]
    M -- Fingerprint --> O
    U --> O[Open the next app]
    O --> P{Password saved for it?}
    P -- yes --> Q[Type it once and sign in]
    P -- no --> R[Wait for your fingerprint]
    Q --> T[Open the statement]
    R --> T
    T --> V[Scroll back to the last update]
    V --> W{More apps?}
    W -- yes --> O
    W -- no --> X[Show what is new in each app]
```

The order is eSewa, Siddhartha, Nabil, Global IME. A bar at the top of the screen shows progress, with **Skip** and **Stop**.

| App | Way to the statement |
|---|---|
| eSewa | Statement |
| Siddhartha | Statement, then a date range |
| Nabil | Skip the opening notice, My Accounts, Statement, then a date range |
| Global IME | Show amount (to read the balance), then View Statement |

Nabil answers an early tap with an error page, so a button there must have been visible for a second before it is tapped.

### Friends

| Kind | Effect |
|---|---|
| Lent | They owe you more |
| Got back | They owe you less |
| Borrowed | You owe them more |
| Paid back: money I borrowed | You owe them less |
| Paid back: something they bought me | Counts as your spending, and leaves the debt alone |
| Split payment | Each friend owes you their share |

## Coming next

Not in the released app yet:

- **Import instead of screen reading.** For anyone who would rather not let an app read their screen, Dhukuti will read statement files you choose. It starts with eSewa's Excel statement, and the banks' PDFs come after that.
- **Your choice, on first open.** You pick importing or screen reading, and can switch later without losing saved payments.

## Safety

- **It only taps what is on a short list.** Everything Dhukuti may tap on the way to a statement is listed in `Sync.kt`. Pages it doesn't know are left alone.
- **It never pays.** It never enters a transaction PIN or a one-time code.
- **Password boxes are never read for payments or stored.** While signing in, only the number of characters in the box is checked.
- **Nothing leaves the phone.** There is no internet permission, and Android backups are off.

### Saved passwords

This mode is off by default and shows a warning first. **It puts your money at risk:** someone who gets past the phone's lock and Dhukuti's could sign in to your banks. Saving a password may also break your bank's terms.

- Passwords are encrypted with a key held in the Android Keystore. Opening them takes a fingerprint every time.
- Adding a new fingerprint to the phone destroys the key, and the saved passwords with it.
- A password is typed only on a recognised sign-in page, and sent once. If the sign-in isn't confirmed, Dhukuti won't send it again until you enter it again.
- eSewa is never included, because its sign-in PIN also approves payments.
- The password sheet can't be captured in a screenshot.

## Try it

Download `dhukuti-friends.apk` from the [latest release](https://github.com/praharshaAdhikari/dhukuti/releases/latest) and open it on a phone with Android 12 or later. This version signs in by fingerprint only and can't save passwords.

- Dhukuti can read the screens of the four apps and tap inside them. It has no internet permission.
- Android may ask you to allow restricted settings in Dhukuti's app info before screen reading can be turned on.
- If Play Protect blocks it, leave Play Protect on and don't install it.
- Screenshots of a problem can show your bank details. Hide them before sending.

Then follow [First run](#first-run).

## Build and install

Needs JDK 17 or newer, the Android SDK (platform 35), and a phone with Android 12 or later.

```sh
echo "sdk.dir=/path/to/Android/sdk" > local.properties
./gradlew testDebugUnitTest assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

`local.properties` is not in the repo. It can also hold the rupees that must stay in the Siddhartha account:

```properties
keep.siddhartha=50000
```

The release build is the real app. It is signed with the computer's debug key, which is fine for your own phone but not for publishing. `./gradlew assembleFriends` builds the version in the releases, as `app/build/outputs/apk/friends/app-friends.apk`: no saved passwords, and no amount from `local.properties`. `./gradlew assembleDebug` builds a separate app with sample data, kept in memory only.

### First run

1. Tap the logo on Home to open **Set up Dhukuti**.
2. Turn on **Read bank screens** and **eSewa notifications**. For an app installed from a file, Android may first ask you to allow restricted settings in its app info.
3. On a Xiaomi phone, turn on **Autostart** so the reader isn't stopped.
4. Tap the update button on Home, then **Start**.

Tracking starts six days before the first run.

## Code

Kotlin and Jetpack Compose, with SQLite for storage and no third-party libraries.

| File | What it does |
|---|---|
| `Parse.kt` | Turns the text on a page or in a notification into payments |
| `Ledger.kt` | Duplicates, transfers, categories, balances and friends. No Android code |
| `Store.kt` | SQLite storage |
| `Readers.kt` | The accessibility service and the notification listener |
| `Sync.kt` | Update accounts: what may be tapped, signing in, and scrolling back |
| `Vault.kt` | Encrypted passwords |
| `MainActivity.kt`, `Ui.kt` | Screens and shared parts |
| `LedgerTest.kt` | Tests for parsing, the ledger and what may be tapped |

## Limits

- It depends on how the four apps look today. If one changes its pages, its reader may need an update.
- Global IME's statement is read with whatever days it opens on. If that doesn't reach your last update, Dhukuti says some payments were skipped.
- Two payments of the same amount in the same minute count as one until a statement balance tells them apart.
- It has been used on one phone, a Xiaomi with Android 16.

## Credits

- Google Sans Flex and Inter Tight, under the SIL Open Font License (`licenses/`).
- Material Symbols by Google, under the Apache License 2.0.

Dhukuti is a personal project. It is not connected to or endorsed by eSewa or any bank.
