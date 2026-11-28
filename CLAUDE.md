# ReTV — project notes (read first)

**ReTV** = toolkit to modify/unlock/speed up any Android TV for a better experience.
Repo: `drlahori/retv` (moved from branch `tv-debug-finder` of `drlahori/hotspot-keeper`, now obsolete).
Tools: 1) **ReTV Finder** (was "TV Debug Finder") — finds hidden ADB/developer/factory screens.
Planned: **ReTV Cleaner** (debloat, animations, launcher) and maybe a one-click Mac/phone app.

## Goal
Make Gillani's TV faster/smoother (debloat, animations 0.5x, light launcher) via ADB.
Blocker: the TV has no Developer options / ADB switch, so we built **TV Debug Finder**,
an app that hunts for hidden developer/ADB/factory screens.

## The TV
- Sold as **Nobel**; board was replaced by the shop with a generic **CVTE** kit
  (boot screen says "Wisdom Share"). Custom launcher, menu: System Setting → Network / Time / Common / System Info.
- **Android 9 (API 28)** (system apps report 9 (28); user first thought Android 12).
- No Play Store. **F-Droid** + **Activity Launcher** (de.szalkowski.activitylauncher) installed.
- Settings app is `com.cvte.settings` (fork of AOSP Settings; `.Settings` opens the Nobel menu).
  No `com.android.settings` / `com.android.tv.settings`.
- `com.cvte.tv.remotedebug` (RemoteDebug) exists: `com.ifpdos.customerservice.MainActivity`
  just blinks/closes; `.ValidateSystemDataActivity` not tried.
- Other notable pkgs: `com.seraphic.openinet.cvte` (browser), `com.stark.bytelloremoteserver`.
- ADB over network (port 5555): **closed** — LAN scan from Mac found nothing.
- Factory-menu codes suggested (Contrast+9735, Menu+1147, Source+2580): result not yet reported.
- USB: big external HDD not detected by TV; camera SD card (FAT/exFAT) works for sideloading APKs.

## Mac side
- `adb` installed via Homebrew (/opt/homebrew/bin/adb). REA MCP has adb tools (list devices, packages, etc.)
  but no `adb connect`: user runs `adb connect IP:5555` in Terminal.
- LAN scan one-liner:
  `base=$(ipconfig getifaddr en0 | cut -d. -f1-3); for i in $(seq 1 254); do (nc -z -G 1 $base.$i 5555 2>/dev/null && echo "FOUND TV: $base.$i" && adb connect $base.$i:5555) & done; wait`

## App (this repo)
- Java, no AndroidX, minSdk 21, targetSdk 28, package `com.gillani.retvfinder`.
- `MainActivity.java`: TV info, quick Developer-options shortcuts, "Switch ADB on now"
  (Settings.Global put, needs WRITE_SECURE_SETTINGS, expected to fail), scans every package's
  activities for debug/factory keywords, parses each APK's manifest string pool
  (`ManifestStrings.java`) for hidden action names (dangerous ones like reset/wipe/update filtered out;
  broadcasts ask for confirmation), full report saved to storage + served at http://TV-IP:8080.
- v1.1: big **"🔓 Open USB Debugging (auto)"** button: tries direct switch, then opens every
  Developer-options shortcut + launchable hidden screens one by one; after each, asks
  "No, next / I turned it ON / Stop"; stops when adb_enabled=1. Errors shown in a **red box** on screen;
  auto-unlock log + last crash (crash catcher → files/crash.txt) at the top of the report.
- CI: GitHub Actions builds debug APK → release `latest` → `ReTVFinder.apk` (https://github.com/drlahori/retv/releases/download/latest/ReTVFinder.apk).

## Report received (2026-11-28) — key facts
- Chip **Hisilicon Hi3751V350**, board `bigfish`, product `Hi3751V352E_16BIT_512M_DMO`, **512MB RAM** (low_ram), IP 192.168.1.8.
- **Android 9, `userdebug` build, `ro.debuggable=1`, `ro.secure=1`** → ADB is *meant* to be allowed; just need to flip the switch.
- `adb_enabled=0`, adbd stopped, `sys.usb.config=none`. `persist.adb.tcp.port=5555` already set.
- **AT View freeze = `com.cvte.factory.at/.job.StartActivity` ("CvteAT")** — line-test app, no remote control, needs power-cycle to escape. Now blacklisted in app.
- Untried unlock path: **`com.cvte.tv.remotedebug/.ValidateSystemDataActivity`** (added as a button in v1.2).


## 🔁 Direction change (2026-11-29 02:30 PKT)
- Gillani: **go back to the stock CVTE launcher (`com.cvte.tv.launcher.space`) as the baseline theme**; ReTV Launcher v1.x felt over-built. Fix the stock launcher's ad pop-up first, then build a new theme from the stock one.
- **Ad pop-up root cause (decompiled stocklauncher.apk with jadx):** `MainActivity` → `KeyEventAdHandler.initAdKit()` waits until uptime ≥ 5 min (that's the "~4-5 min" pop-up), then `initAdKitInternal()` needs network + a valid MAC from `MacUtil.getMacAddress()` = `persist.gaiaos.id` (number → MAC). Invalid list: 00:00:00:00:00:00 / 02:00:00:00:00:00 / FF:FF…; if invalid → **no Friday/Firebase/AdSSP init → no FloatAdView ads**. Ad SDKs: AdSSPManger with Sraf, Whale, Aniview, Coolita, MetaX, Airmoba, Adstee, LnBanner/LnVideo (KitEnumType.FLOAT).
- **Fix to test:** `adb root` → save `getprop persist.gaiaos.id` to ~/Desktop/ReTV/backups/gaiaos-id.txt → `setprop persist.gaiaos.id 0` → stock launcher home → reboot → wait 6+ min. Undo: setprop back to saved value. Fallback if ads still appear: block ad hosts, or patch/repackage launcher.
- ⚠️ **Boot hang 02:21–02:45 — real cause: NO HOME ACTIVITY.** `com.cvte.tv.launcher.space` was disabled (v1.4 install block) and home stack had 0 tasks → `sys.boot_completed` never set, stuck on logo. The gaiaos setprop never ran (IP had changed **192.168.1.8 → 192.168.1.11**; adb wasn't connected); id still 26958469228056. Fix: `pm enable com.cvte.tv.launcher.space` + set-home-activity + reboot. **Rule: never disable the active launcher without another enabled HOME app.** Logs in ~/Desktop/ReTV/logs/. Still: don't touch persist.gaiaos.id (untested). Next ad fix: block ad hosts or patch launcher (no system props).
- **02:55 FIXED — TV boots normal.** Only `pm enable com.cvte.tv.launcher.space` was needed (earlier bulk-enable never actually ran). Root cause confirmed: user 0 stays *locked* until a **directBootAware HOME** starts; stock launcher is the only one (ReTV Launcher isn't directBootAware → HOME resolve "No activity found" while locked; ucservice ANR-loops on CE SharedPreferences). The other 11 pkgs are STILL disabled and are fine. **Rule: never disable com.cvte.tv.launcher.space. If ReTV Launcher ever replaces it, it must be directBootAware.**
- **Mac work folder:** `~/Desktop/ReTV/` (stock-apks/: stocklauncher.apk, tvapi.apk, tvsetting.apk, cvte-tv.zip; backups/: retv-backup-*; decompiled/). Put ALL ReTV files there, never loose on Desktop.

## Settings research (2026-11-29 03:05 PKT)
- Gillani: **stay on stock launcher**; wants one Settings app showing the TV's whole settings.
- `com.cvte.settings` (LiteSettings.apk, odex) has only 19 activities: Settings, Network, Wired, Wifi, Date, Locale, Bluetooth, General, DeviceInfo, Accessibility, Wallpaper (live/static), InputMethodLanguage, ExtraDetail (CORE_DETAIL), Licenses. **No hidden Apps/Display/Sound/Storage/Developer screens** — they were stripped, not hidden.
- TV picture/sound menu = `com.cvte.tv.setting/.extra.TvExtraActivity` action `com.cvte.intent.action.TV_MENU` (Picture, Sound, Channel, Function, Lock, ECO, HDMI CEC…); also SHOW_INPUT, ASPECT_RATIO, CHANNEL_LIST.
- AOSP Settings can't be installed (needs platform signature).
- Proposed: standalone **ReTV Settings** app (reuse launcher/ settings code) = one list linking CVTE screens + TV_MENU + own pages for Apps, Storage/RAM, Display, Sound, Developer. Waiting on approval.
- **03:06 Cleanup DONE** (`pm uninstall --user 0`, verified gone, 86→76 pkgs): com.driots.sevice, com.driot.serverice, com.cvte.tv.pictorial, com.cvte.gaia.channel, com.android.media.tools, com.cvte.tv.weather, com.cvte.tv.steward, com.cvte.tv.systemupgrade, com.android.traceur, com.android.bips. Undo system ones: `adb shell cmd package install-existing PKG`. Kept: ReTV Launcher, ReTV Finder, Miracast/DLNA, com.example.user.myapplication (disabled; "direc-tboot" – may be boot-related, don't uninstall), com.stark.store. Aurora Store already installed. TV IP now 192.168.1.11.
- ReTV Settings preview made (`wip/previews/settings_app_preview.jpg`: left section list w/ coloured dots, right panel). Gillani: fix ad first, then build.
- **03:10 Ad confirmed in logcat:** stock launcher `FloatAdView` + `CoolitaAdKitController` (HLS video via ExoPlayer) after uptime 5 min. Re-decompiled stocklauncher.apk (jadx 1.5.1): `KeyEventAdHandler.initAdKitInternal()` returns early if `ReportLimit.isValidMac(MacUtil.getMacAddress())` is false; MacUtil = `persist.gaiaos.id` (read once, static) → long → MAC; 0 → 00:00:00:00:00:00 = invalid. Hosts are dynamic/obfuscated (zeasn, leiniao, aniview, adstee, doubleclick…) so DNS blocking is whack-a-mole.
- 03:17 Also uninstalled File Manager `com.rhmsoft.fm` (user request). Apps button = com.stark.store still DISABLED → told Gillani `pm enable com.stark.store` (pending).
- 03:21 **ReTV Launcher uninstalled** (user: use default stock launcher for now). Stock `com.cvte.tv.launcher.space` = only HOME. TCL Browser (`com.tcl.browser`, installed by com.stark.store) — delete pending Gillani confirm.
- **Fix given to Gillani:** adb root → backup id to ~/Desktop/ReTV/backups/gaiaos-id.txt → `setprop persist.gaiaos.id 0` → reboot → wait 6+ min on home. Undo: `setprop persist.gaiaos.id 26958469228056` + reboot. Result pending. Then build ReTV Settings.

## ⏸ Paused (2026-11-29 02:12 PKT)
- **Doing:** making ReTV Launcher switch to the exact TV input (Live TV / HDMI 1 / HDMI 2 / AV).
- **Done this session:** boot video → ReTV intro (works); debloat (stark store, media.tools, driots×2, gaia.channel suggested); ReTV Launcher v1.0→v1.4 (premium → Google-TV layout, Settings, All apps, black TV screen, boot-to-home, promo filter, banner app cards, exact input switching via CVTE TV API decompiled from stock launcher). Aurora Store installed. All on `main`, CI green (v1.4 = 85bf379).
- **Stopped at:** v1.4 published but NOT yet installed/tested. Install block was given (install APK, set-home-activity ReTV, disable com.cvte.tv.launcher.space, HOME).
- **Next step:** Gillani installs v1.4 and tests Live TV / HDMI 1 / HDMI 2 / AV → read logcat (REA `read_adb_logcat`, grep `ReTV-CvteTv`) to see "switched to …" or errors; check Settings → About TV → TV inputs. If reflection fails (classloader / uses-library), fall back to raw Binder transact or copy AIDL stubs.
- **Then:** check whether YouTube suggestions appear in Top picks (TvProvider; may need ACCESS_ALL_EPG_DATA); TMDB backup row only if Gillani wants (needs his free key).
- **Waiting on Gillani:** test results of v1.4.
- Scratch: preview scripts/images + decompile helper scripts in `wip/`. Stock launcher APK + CVTE zips are on his Desktop only (proprietary, NOT in this public repo).

## Status (2026-11-28 23:46 PKT)
- **ADB UNLOCKED + CONNECTED.** Unlock = CVTE factory menu: switch to a SOURCE, MENU then 1 1 4 7, Debug → ADB ENABLE ON, power-cycle.
- Mac: `adb connect 192.168.1.8:5555` → `device`. Gotcha: "No route to host" was macOS Local Network privacy blocking adb → enable Terminal in Privacy & Security → Local Network, then `adb kill-server`.
- Installed on TV: F-Droid, Activity Launcher, App Manager.
- Next: run backup (settings global/secure/system, packages, props, home launcher) into ~/retv-backup-DATE on the Mac → animations 0.5x → `pm disable-user --user 0` CVTE ad/push bloat (com.cvte.ad.spider, com.cvte.tv.pictorial, com.stark.store, com.cvte.tv.steward…; keep launcher/settings/input) → optional light launcher → reboot & verify.
- **Done 00:00 PKT 11-29:** backup saved on Mac at ~/Desktop/retv-backup-20261128-2346 (82 pkgs, 0 disabled before). Animations were already 0.5x. Disabled (pm disable-user): com.cvte.tv.pictorial, com.stark.store, com.cvte.tv.steward, com.cvte.tv.weather, com.cvte.tv.systemupgrade, com.example.user.myapplication, com.android.traceur, com.android.bips. Undo: `adb shell pm enable PKG`. (com.cvte.ad.spider not present.)
- Next: reboot + test TV works → then light launcher (launcher = com.cvte.tv.launcher.space).
- Local-only v1.3 commit (applicationId rename) was dropped; main = v1.2.

## Update (2026-11-29 00:14 PKT)
- Reboot OK (uptime 1 min), YouTube works.
- **Apps menu broke**: launcher Apps button opens `com.stark.store.AppList` → **re-enabled com.stark.store** (keep it until ReTV Launcher has its own apps list).
- **Suspicious pkg:** `com.android.media.tools` in `/system/app/clean`, v5.0.0, installed 2024-12-28, runs `:push` service with obfuscated class `org.oo.o0o.o00o.eb.ec` → likely preinstalled adware/push. Suggested: `pm disable-user --user 0`, reboot, test.
- **Next big task: ReTV Launcher** (public, light dark-themed home for CVTE Hi3751V350 512MB): input/HDMI tiles, apps row, Aurora Store tile (Play Store later), "back to stock" option, Mac setup script. Waiting on Gillani: look (dark minimal vs colourful) + name. Describe → preview image → build.

## Boot video (2026-11-29 00:28 PKT)
- "Wisdom Share" = boot VIDEO `/vendor/media/bootvideo.mp4`, forced 15s by `persist.sys.bootvideo.time=15`; path prop `persist.sys.bootvideo.path` (default points to missing com.cvte.ad.spider file). `adb root` works.
- Made **ReTV intro** (5s, 1080p, 227KB): `assets/bootvideo/retv_bootvideo.mp4` (+ generator `make_intro.py`). Install: push to /data/local/tmp, chmod 644, setprop path + time 5, reboot. **WORKS on TV (00:31 PKT).**
- Settings: com.cvte.settings only has Network/Wifi/Wired/Bluetooth/Date/Locale/Accessibility/DeviceInfo/General; Apps/Display/Sound/Storage/Dev removed → build our own **ReTV Settings** in the launcher (plan approved in principle).

- **Look chosen: Style B, colourful tiles** (00:35 PKT). Previews in `assets/previews/` (home + settings). Next: approve settings preview → build ReTV Launcher + Settings.

## ReTV Launcher v1.0 (2026-11-29 00:50 PKT) — built, untested
- Module `launcher/` (pkg `com.gillani.retv.launcher`, Java, no AndroidX, code-drawn UI, style B, bold text). Signed with fixed key `launcher/retv-debug.keystore` (pw retvdebug, public test key) so updates install over each other.
- Home: Watch (TV/HDMI1/HDMI2/AV → tries Android TIF inputs, else opens stock launcher), Apps (YouTube/Browser/Files/Aurora Store/All apps/Settings), chips (Wi-Fi, Bluetooth, Picture, Sound, Clean RAM, Stock home).
- Settings: 11 sections; Display (timeout, animations, font, stay awake, black bg, boot video info), Sound (volume, mute), Apps (open/close/details/uninstall), Storage & RAM, Developer (ADB toggle w/ confirm), About (incl. TIF input count). CVTE screens opened for Wi-Fi/BT/Date/Locale/Keyboard/Accessibility.
- CI now releases ReTVFinder.apk + **ReTVLauncher.apk**. Installer: `tools/install-launcher.sh TV-IP` (install, grant WRITE_SECURE_SETTINGS + WRITE_SETTINGS, set-home-activity).
- TODO: learn CVTE input switching (logcat while choosing HDMI in stock launcher) → wire Watch tiles.
- Ads: `com.android.media.tools` disabled (00:41). Only overlay-permission app = `com.stark.bytelloremoteserver` → suggested `appops set ... SYSTEM_ALERT_WINDOW deny`. Result pending.

## Inputs research (2026-11-29 01:05 PKT)
- ReTV Launcher v1.0 installed + set as home — works on TV. TIF has no inputs → HDMI tile falls back to stock launcher.
- **Ads confirmed inside stock launcher** (`com.cvte.tv.launcher.space`: FloatAdView, KeyEventAdHandler, "Friday" timer ~4 min). Stark store auto-installs updates (YouTube TV) in background.
- Full-screen TV/HDMI = **`com.cvte.tv.setting/.TvSettingActivity`** (exported, MAIN/TV_HOME; plays last input; SOURCE key switches). Launched OK from adb.
- Input switching = AIDL `com.cvte.tv.api.aidl.ITVApiSystemInputSourceAidl` (setInputSource(EntityInputSource), openInputSourcePage) in `com.cvte.tv.api.impl` (TvApiService, action `com.cvte.tv.api.TV_API_SERVICE`). Code is odex/vdex **CompactDex** → can't decompile here (no converter; building vdexExtractor blocked). `com.cvte.intent.ACTION_TUNE_SOURCE_OR_CHANNEL` is not an activity.
- Copies: user's Desktop `cvte-tv.zip`. Middleware: HiMW source index [9]=HDMI1.
- Plan v1.1: Watch tiles → TvSettingActivity (full-screen, last input) + hint "press SOURCE"; then disable stock launcher + com.stark.store.

## v1.1 premium (2026-11-29 01:25 PKT)
- Gillani chose **Option 2 (immersive)** from Google-TV-guideline previews, premium colours. Home rewritten: near-black bg, accent glow + hero title/description/icon follow focus, graphite cards (accent-tinted), Apps row + Watch pills. 48/27dp safe area.
- Watch tiles now open `com.cvte.tv.setting/.TvSettingActivity` (last input; SOURCE switches) — no stock launcher.
- Play Store advised against (GMS RAM on 512MB, uncertified). **Aurora Store** 4.8.4 (F-Droid `com.aurora.store_76.apk`) instead.
- Install block given: ReTV v1.1 + Aurora + disable com.stark.store (+ optional disable stock launcher).

## v1.2 Google TV layout (2026-11-29 01:45 PKT)
- Gillani liked Google TV / TCL layout (all apps visible, suggestions per focused app). Ref also: CleanYourTV UI (MIT, too heavy: ~155MB).
- Home: tabs (For you/Live/Apps/Settings), backdrop (colour from app icon, or pick poster w/ slow zoom), hero title/desc, "Top picks" row = 4 input cards + TvProvider suggestions (Watch Next + preview channels; filtered to focused app if it has any), "Your apps" round icons (all apps) + gear.
- `Picks.java`: TvProvider reader + tiny image loader (6MB LRU, RGB_565). Needs `pm grant ... READ_TV_LISTINGS`; ACCESS_ALL_EPG_DATA may be required (privileged) → untested.
- `TvHostActivity`: black screen behind CVTE TvSettingActivity (it's see-through with no signal); Back → home.
- Found + user disabled: `com.driots.sevice`, `com.driot.serverice` (sideloaded, adware-like). Aurora installed.

## v1.3 (2026-11-29 01:55 PKT) — after first v1.2 test
- v1.2 worked; boot went straight into TV/HDMI (CVTE boot source). Fix: `BootReceiver` brings ReTV home to front 4s after boot (Settings → Picture & Display → "Start on" toggle).
- Top picks showed promo channels (Facebook, LinkedIn… not installed) → now only suggestions from installed launchable apps, never com.cvte./com.stark./com.hisilicon.
- App row icons looked bad (circles with padding) → 16:9 cards: app's own TV banner edge-to-edge, else icon + name on colour card.

## Gillani's UI likes (running list)
- Premium, clean, cinematic; Google TV / TCL feel: everything on the home screen, no folders.
- Big backdrop + title for focused item; suggestions per app (like Netflix/YouTube on Google TV).
- Bold text. No clutter / promo tiles / apps he didn't install. Icons must fill their tile (no awkward padding).
- References are for learning, not to copy exactly.

## v1.4 exact input switching (2026-11-29 02:05 PKT)
- Keycodes KEYCODE_TV / TV_INPUT_HDMI_1 etc. via `input keyevent` do nothing (HotkeyService only maps real remote scancodes).
- Decompiled stock launcher (`/data/app` APK has real dex; user sent stocklauncher.apk). Its `SourceServer`: bind `com.cvte.tv.api.TV_API_SERVICE` (exported, no permission) → `ITvApiManager$Stub.asInterface` → `getTVApiSystemInputSource().eventSystemInputSourceSetInputSource(int id)` + `getTVApiScreenWindow().eventScreenWindowSetFull()` → start TvSettingActivity (MAIN + TV_HOME, extra `isLauncherGoToTv=true`). Input list: `eventSystemInputSourceGetList()` → EntityInputSource {id, name, status, category (EnumInputSourceCategory e.g. INPUTSOURCE_HDMI), appPackageName}. Classes come from shared lib `cn.cvte.tv.api` (uses-library).
- ReTV `CvteTv.java` does the same via reflection (uses-library cn.cvte.tv.api required=false). TvHostActivity calls it. Settings → About → "TV inputs" lists board inputs (debug).
- TIF path (TifReceiver / TvSupportActivity) does NOT exist on this board.
- At 01:54 stock launcher was set back as home for testing; set ReTV home again after installing v1.4.

## Working style
- Same workflow as other projects: save notes/code to GitHub, then continue in a new chat.
  **Tell Gillani when the conversation is getting long** so he can open a new chat.
- Brief replies. Describe app changes in text first; get approval before building/publishing.
- On "publish": push and reply right away, don't poll CI.
