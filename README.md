# TV Debug Finder

Small Android TV app (branch `tv-debug-finder` of this repo) that hunts for hidden
Developer options / ADB / factory screens on locked-down TVs (CVTE boards, no Play Store):

- TV details (model, board, Android, RAM, ADB state)
- Quick tries for all standard Developer-options shortcuts
- Tries to switch ADB on directly (works only if firmware allows)
- Scans every app for hidden debug/factory screens and hidden action names
- Full report: saved to storage and served at http://TV-IP:8080

APK: Releases → `tv-debug-finder`.
