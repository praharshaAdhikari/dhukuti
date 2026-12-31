# Dhukuti

A native Android app that tracks spending, income and loans between friends. It reads payments from **eSewa, Siddhartha Bank, Nabil Bank, Global IME Bank and Sanima Bank**, so nothing has to be typed in by hand.

The banks don't notify you of every payment, and exporting a statement from each app by hand every few days is a chore. Dhukuti reads the statement pages on the phone's own screen instead. If you'd rather not allow that, it can read [statement files](#import-or-screen-reading) you choose instead. It has no internet permission, so nothing it reads can leave the phone.

| Home | Trends | Friends |
|---|---|---|
| ![Home](docs/home.png) | ![Trends](docs/trends.png) | ![Friends](docs/friends.png) |

| Activity | Update accounts | Link an account |
|---|---|---|
| ![Activity](docs/activity.png) | ![Update accounts](docs/sync.png) | ![Link an account](docs/link.png) |

| Split a payment | One account | Saved passwords |
|---|---|---|
| ![Split a payment](docs/split.png) | ![One account](docs/account.png) | ![Saved passwords](docs/danger.png) |

All names and amounts in the screenshots are made up.

## Features

**Reading payments**
- Reads the statement and payment history pages of all five apps through an Android accessibility service.
- Saves eSewa payments as their notifications arrive.
- Counts a payment once, even when it shows up on several pages or in a notification too.
- Recognises money moved between your own accounts, so a transfer isn't counted as spending.
- Tells you when a statement was scrolled too fast and payments may have been skipped.

**Sorting**
- Categories: Tea, Snacks, Meat, Meals, Groceries, Petrol, Servicing, Incense, Income and Other.
- Sorts clear cases by name, such as fuel or a coffee shop. You sort the rest.
- Can remember a category for a shop.
- **+ Payment**, on every tab, adds money you spent, received or lent by hand.

**Friends**
- Tracks money lent, borrowed, got back and paid back, with a note on what each loan was for.
- Splits one payment between friends, equally or with set amounts, including payments added by hand. Only your share counts as your spending.
- Paying a friend back for something they bought you, such as snacks, counts as spending on snacks.
- Shows the full history with each friend. Loans added by hand can be edited.
- A repayment can clear a debt but never turn it round.

**Overview**
- Spending for the last 7 days, the daily average, and where the money went.
- Your last four weeks side by side, next to a usual week. Tap a week to see where its money went, and how each category compares with the week before.
- The payments of any day, week, month or year, from the calendar icon in Activity.
- The balance of each account and the total. An amount that must stay in an account can be left out of what you have to spend.

**Look**
- Auto, light or dark, picked in Settings. Auto follows the phone.

**Updating**
- You link the accounts you use, and Dhukuti opens and reads only those. Unlinking one keeps its payments.
- Updates all your accounts, or just one when only that one has changed.
- Lists the banks it can't read yet as **Coming soon**, with a search.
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
    S[Update all, or just one account] --> M{Sign-in mode}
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

Only the accounts you linked are opened, in alphabetical order. The arrows beside an account update just that one. A bar at the top of the screen shows progress, with **Skip** and **Stop**.

| App | Way to the statement |
|---|---|
| eSewa | Statement |
| Siddhartha | Statement, then a date range |
| Nabil | Skip the opening notice, My Accounts, Statement, then a date range |
| Global IME | Show amount (to read the balance), then View Statement |
| Sanima | Skip the opening advert, Statement, then a date range |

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

## Import or screen reading

On first open, Dhukuti asks how it should get your payments. You can change it later under **Settings**, then **Payment source**, and your saved payments stay.

| | Import statements | Read my screen |
|---|---|---|
| What it sees | Only the files you choose or share to it | The statement, history and balance pages of the five apps |
| Who updates it | You download new statements | Dhukuti opens each app, and you sign in |
| Accounts | All five | All five |

While importing is chosen, the screen reader and the notification reader are switched off and don't appear in Android's lists. People who use screen reading can still import a file, and a payment that comes in both ways is counted once.

## Import-only version

For anyone who would rather not let an app read their screen. It reads only the statement files you choose or share to it, and asks for no permissions: the screen reader, the notification reader and the saved passwords are left out of it.

- It shows what a file would add before anything is saved, and which payments it already has.
- It says which days are missing between two statements, and when an account is a week behind.
- A file it can't read in full is refused, so no payment is dropped without you knowing.

It reads eSewa's Excel statement and the PDF statements of Siddhartha, Nabil, Global IME and Sanima. **Siddhartha's PDF leaves out shop names:** those payments show as "Bank transfer" or "eSewa payment". Reading the screen gets the names. **Sanima's PDF leaves out who sent you money**, which the screen shows. Neither says who you sent money to, so those show as "Bank transfer".

## Safety

- **It only taps what is on a short list.** Everything Dhukuti may tap on the way to a statement is listed in `Sync.kt`. Pages it doesn't know are left alone.
- **It never pays.** It never enters a transaction PIN or a one-time code.
- **Password boxes are never read for payments or stored.** While signing in, only the number of characters in the box is checked.
- **Nothing leaves the phone.** There is no internet permission, and Android backups are off.

### Saved passwords

This mode is off by default and shows a warning first. **It puts your money at risk:** someone who gets past the phone's lock and Dhukuti's could sign in to your banks. Saving a password may also break your bank's terms.

- Passwords are encrypted with a key held in the Android Keystore. Saving or opening them takes a fingerprint every time.
- Adding a new fingerprint to the phone destroys the key, and the saved passwords with it.
- A password is typed only on a recognised sign-in page, and sent once. If the sign-in isn't confirmed, Dhukuti won't send it again until you enter it again.
- eSewa is never included, because its sign-in PIN also approves payments.
- The password sheet can't be captured in a screenshot.

## Try it

Download `dhukuti-friends.apk` from the [latest release](https://github.com/praharshaAdhikari/dhukuti/releases/latest) and open it on a phone with Android 12 or later. This version signs in by fingerprint only and can't save passwords.

- Dhukuti can read the screens of the five apps and tap inside them. It has no internet permission.
- Android may ask you to allow restricted settings in Dhukuti's app info before screen reading can be turned on.
- If Play Protect blocks it, leave Play Protect on and don't install it.
- Screenshots of a problem can show your bank details. Hide them before sending.

Then follow [First run](#first-run).

**On an iPhone:** download `Dhukuti.ipa` from the [releases](https://github.com/praharshaAdhikari/dhukuti/releases) and follow [these steps](iphone/INSTALL.md) from a Windows or Linux computer. It imports statement files only.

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

`./gradlew assembleStore` builds the [import-only version](#import-only-version).

### First run

Dhukuti first asks which banks and wallets you use, then how your payments should [get in](#import-or-screen-reading). For screen reading:

1. Choose **Read my screen**, then **Agree and open settings**, and turn on **Read bank screens**. For an app installed from a file, Android may first ask you to allow restricted settings in its app info.
2. Back in Dhukuti, tap **Update now**.
3. Open Settings with the gear on Home and turn on **eSewa notifications**. On a Xiaomi phone, also turn on **Autostart** so the reader isn't stopped.

The update button on Home links more accounts later. Dhukuti reads no others.

Tracking starts six days before the first run.

## Code

Kotlin and Jetpack Compose, with SQLite for storage. The one third-party library is PdfBox-Android, which reads the PDFs on the phone.

| File | What it does |
|---|---|
| `Parse.kt` | Turns the text on a page or in a notification into payments |
| `Ledger.kt` | Duplicates, transfers, categories, balances and friends. No Android code |
| `First.kt` | What someone new sees |
| `Store.kt` | SQLite storage |
| `Readers.kt` | The accessibility service and the notification listener |
| `Sync.kt` | Update accounts: what may be tapped, signing in, and scrolling back |
| `Vault.kt` | Encrypted passwords |
| `Statement.kt` | Reads eSewa's Excel statement and the banks' PDF statements |
| `Pdf.kt` | Gets the text out of a PDF |
| `Import.kt` | Import screens, and the check for missing days |
| `Link.kt` | Linking accounts, and the list of banks still to come |
| `Choice.kt` | Choosing between files and screen reading, and Settings |
| `MainActivity.kt`, `Ui.kt` | Screens and shared parts |
| `Pages.kt` | Moving between pages and tabs |
| `Period.kt` | Choosing a day, week, month or year in Activity |
| `LedgerTest.kt`, `ImportTest.kt`, `PagesTest.kt`, `PeriodTest.kt` | Tests for parsing, the ledger, imports, what may be tapped, moving between pages and choosing dates |

## Adding a bank

If you have an account at a bank that isn't here, you and a coding agent can add it: see [ADDING_A_BANK.md](ADDING_A_BANK.md).

## Limits

- It depends on how the five apps look today. If one changes its pages, its reader may need an update.
- Global IME's statement is read with whatever days it opens on. If that doesn't reach your last update, Dhukuti says some payments were skipped.
- Two payments of the same amount in the same minute count as one until a statement balance tells them apart.
- It has been used on one phone, a Xiaomi with Android 16.

## Credits

- Google Sans Flex and Inter Tight, under the SIL Open Font License (`licenses/`).
- Material Symbols by Google, under the Apache License 2.0.
- PdfBox-Android by Tom Roush, a port of Apache PDFBox, under the Apache License 2.0.

Dhukuti is a personal project. It is not connected to or endorsed by eSewa or any bank.
