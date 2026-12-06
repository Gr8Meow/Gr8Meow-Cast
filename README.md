# Meow Cast

Cast videos, music and photos from your Android phone to your TV over Wi-Fi.
UI follows Meow Player (same six themes: Mint, Pink, Purple, Ocean, Sunset, Mono).

- Finds TVs automatically (DLNA / UPnP: Samsung, LG, Sony, Philips, Android TV, ...)
- Queue, play / pause / seek, next / previous, volume, repeat
- Keeps casting with the screen off (foreground service)
- "Mirror whole screen" button opens the phone's built-in screen cast

## Build the APK with GitHub

1. Create a new GitHub repo and upload everything in this folder (keep `.github`).
2. Open the **Actions** tab. The build starts on every push (or run it by hand with *Run workflow*).
3. When it is green, open the run and download **MeowCast-apk** (MeowCast.apk).
4. To make a Release instead, push a tag like `v1.0.0`.

Phone and TV must be on the same Wi-Fi. If the TV is not found, turn on
"Media sharing" / "DLNA" in the TV settings.
