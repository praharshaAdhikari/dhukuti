# Put Dhukuti on your iPhone

You need a Windows or Linux computer, a USB cable and an Apple account. A free account works. You don't need a Mac or the App Store.

Download `Dhukuti.ipa` from the [Releases page](https://github.com/praharshaAdhikari/dhukuti/releases) to your computer first. The file isn't signed: the program below signs it with your own Apple account, so it only works on your iPhone.

That program asks for your Apple account and password. If you'd rather not type your usual one into it, make a second free Apple account just for this. Your iPhone stays signed in to your usual one.

## From Windows

1. If you have iTunes or iCloud from the Microsoft Store, uninstall them. Then install both with the links on [sideloadly.io](https://sideloadly.io), which lead to Apple's own versions.
2. Install Sideloadly from the same page.
3. Plug in your iPhone, unlock it and tap **Trust**.
4. Open Sideloadly and drag `Dhukuti.ipa` into it.
5. Enter your Apple account and start the install.
6. Go on to [On the iPhone](#on-the-iphone).

## From Linux

Sideloadly has no Linux version, so this uses [iloader](https://github.com/nab138/iloader).

1. Install `usbmuxd` with your package manager. Many systems already have it.
2. Download iloader from its [releases](https://github.com/nab138/iloader/releases): the `.deb` for Ubuntu and Debian, the `.rpm` for Fedora, the AppImage for anything else.
3. Plug in your iPhone, unlock it and tap **Trust**.
4. Open iloader, sign in with your Apple account and choose your iPhone.
5. Choose **Import IPA** and pick `Dhukuti.ipa`.
6. Go on to [On the iPhone](#on-the-iphone).

If iloader can't see the iPhone, run `sudo systemctl stop usbmuxd`, then `sudo usbmuxd -v -f` in a second terminal, and plug the iPhone in again.

## On the iPhone

You only do this the first time. A free account can have 3 apps installed this way at once.

1. Open **Settings > General > VPN & Device Management**, tap your Apple account and tap **Trust**.
2. Open **Settings > Privacy & Security**, scroll to the bottom and turn on **Developer Mode**. The iPhone restarts. If it isn't in the list, try opening Dhukuti once and look again.
3. Open Dhukuti.

## Every 7 days

With a free Apple account the app stops opening after 7 days. Your payments are still there: install the same file again, with the same Apple account, and it opens where you left off.

- **Windows:** Sideloadly tries to renew it by itself while the computer is on and the iPhone is plugged in, or on the same Wi-Fi with Wi-Fi sideloading set up.
- **Linux:** repeat steps 3 to 5.

To update Dhukuti, install the newer file over the old one in the same way.

**Don't delete the app to fix a problem.** That deletes your payments, and there is no copy of them in iCloud or anywhere else.
