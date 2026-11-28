# ReTV

Toolkit to unlock, clean up and speed up Android TVs, especially cheap/unbranded ones
(CVTE boards, no Play Store, hidden Developer options).

## ReTV Finder (app)
Finds hidden Developer options / ADB / factory screens on locked-down TVs:
- TV details (model, board, Android, RAM, ADB state)
- Quick tries for all standard Developer-options shortcuts
- Tries to switch ADB on directly (only if the firmware allows)
- Scans every app for hidden debug/factory screens and hidden action names
- Full report saved to storage and served at `http://TV-IP:8080`

**Download:** [ReTVFinder.apk](https://github.com/drlahori/retv/releases/download/latest/ReTVFinder.apk)

## Planned
- **ReTV Cleaner**: debloat, faster animations, light launcher, with a restore script
- One-click Mac/phone helper
