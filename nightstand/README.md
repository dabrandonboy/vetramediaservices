# Nightstand

Turns a Galaxy Tab S6 into a bedside display that lives on a 3D printed stand and still lifts off
as an ordinary tablet.

| Folder | What it is |
| --- | --- |
| `launcher/` | The home screen app (Kotlin, Jetpack Compose) |
| `adb/` | One script that sets the tablet up, and one that undoes it |
| `dock/` | The 3D printed stand: print files, cable advice and assembly |

## Set the tablet up

You need a Mac or Linux computer and an ordinary USB-C data cable. Some charging cables carry no data.

1. On the tablet, open **Settings > About tablet > Software information** and tap **Build number**
   seven times. Then go to **Settings > Developer options** and turn on **USB debugging**.
2. Plug the tablet in, and tap **Allow** when it asks about USB debugging.
3. Run the setup, which installs the launcher that is already built in `adb/nightstand.apk`:

   ```bash
   cd nightstand/adb && ./setup.sh
   ```

No cable to hand? Turn on **Wireless debugging** instead. The setup then asks for the address and code that
the tablet shows under **Pair device with pairing code**.

On a Mac without adb, the setup gets it from Google and keeps it in `adb/platform-tools`. On Linux, install
adb first.

Two extras are off unless you ask for them:

- `--quiet-extras` turns off Bixby, promotions and the other apps in `optional-apps.txt`. Read the
  list first, and delete any line you want to keep.
- `--no-lock-screen` removes the swipe lock, so the tablet always opens on the clock. Anyone who
  picks it up can then use it. It does nothing if you have a PIN.

`./restore.sh` puts every setting back, turns the extra apps on again and removes the launcher.
The original settings are kept in `adb/backup/`, so don't delete that folder.

### What setup changes

| Change | Why |
| --- | --- |
| Nightstand becomes the home screen and the screensaver | The clock comes back by itself, even from another app |
| Music access (notification listener) | Android has no other way to show what is playing. The app never reads notifications |
| Exempt from battery saving | So the battery guard keeps running |
| Other apps time out after 2 minutes | Then the clock takes over |
| Animations at half length | Feels faster on this older chip |
| Protect battery on, fast charging off | See below |

## Keep the battery healthy

A lithium battery ages fastest when it is both full and warm, which is exactly what a tablet on a
charger is. In order of effort:

1. **Use a plain 5 V charger, 10 W at most.** Slow charging runs cooler.
2. **Protect battery (85%).** Setup asks for it, but Samsung doesn't document the setting that it
   writes, and some Tab S6 Lite owners report that theirs didn't stop at 85%. So check it once: leave
   the tablet charging for a few hours and see where it stops.
3. **Battery guard, with a smart plug.** In Nightstand's settings, enter the addresses that switch
   your plug on and off. The app then lets the battery drift between 50% and 80%. It also cuts the
   power if the battery reaches 42 °C, and switches the plug back on when you pick the tablet up, so
   that the stand is live when you put it back.

   | Plug | On | Off |
   | --- | --- | --- |
   | Shelly Gen 1 | `http://PLUG/relay/0?turn=on` | `http://PLUG/relay/0?turn=off` |
   | Shelly Gen 2 and later | `http://PLUG/rpc/Switch.Set?id=0&on=true` | `http://PLUG/rpc/Switch.Set?id=0&on=false` |
   | Tasmota | `http://PLUG/cm?cmnd=Power%20On` | `http://PLUG/cm?cmnd=Power%20Off` |
   | Home Assistant | `http://HOST:8123/api/webhook/YOUR_ON_ID` | `http://HOST:8123/api/webhook/YOUR_OFF_ID` |

   Give the plug a daily "on" schedule in its own app as well. If the Wi-Fi goes down while the plug
   is off, that stops the tablet running flat.

Avoid `adb shell dumpsys battery unplug`. It only changes what Android reports, while the
battery goes on charging.

Every few months, look along the edge of the screen. If the glass or the back is lifting, the battery
is swelling: unplug it, stop using it and have the battery replaced.

## Using it

- **From across the room:** just the clock. Swipe it sideways to change it: the sun and moon on their
  arc, numerals that fill the screen, or your own photos.
- **Tap it:** the home view, with the time, your apps, and four widgets that each open something. Weather
  turns over to the next hours, music opens the player, and the others open your alarms and the battery.
  It goes back to the clock after 45 seconds.
- **Not using it:** after 10 minutes the screen goes fully black. Tap it, or turn on the light, and it is
  back. Change the time under **Settings > Clock**, or press **Screen off** for the dark right away.
- **At night:** a dim ember clock, at the hours you set or whenever the room goes dark. A tap on the black
  screen brings up only that clock, so it never dazzles you. Tap again for the home view.
- **Before an alarm:** the screen brightens like a sunrise for 20 minutes. It follows any alarm set in
  the tablet's own Clock app, which still makes the sound.
- **In your hand:** an ordinary home screen that rotates and sleeps as usual.
- **Voice:** the microphone button opens the tablet's assistant. For hands-free, turn on "Hey Google"
  in the Gemini or Google app. The Alexa app only hears its wake word while it is open on screen.
- **Screen wear:** an OLED panel wears only where it is lit. So the screen spends most of its day black,
  which on this panel means switched off. While the clock is showing, it drifts a little every minute so
  that no pixel holds the same edge, and at night it runs at the lowest brightness.

## Work on it

```bash
cd launcher && ./gradlew testDebugUnitTest   # also draws every screen into app/build/looks
cd adb && test/run.sh                        # runs both scripts against a pretend tablet
```

To install your own build, run `./gradlew assembleRelease`, then
`adb/setup.sh --apk launcher/app/build/outputs/apk/release/app-release.apk`. Your computer signs it with
a different key, so run `adb uninstall com.nightstand.launcher` once first. That clears its settings.

Weather is by [Open-Meteo](https://open-meteo.com) (CC BY 4.0). The typeface is Figtree
(SIL Open Font License), and the icons are Google's Material Symbols (Apache 2.0).
