# MediaGrab

[![Download APK](https://img.shields.io/badge/Download-MediaGrab.apk-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Julminus/media-grab/releases/latest/download/MediaGrab.apk)

Tap the button on your phone to download the latest APK, then open it to install.

Android app that downloads videos from TikTok, YouTube, Instagram and the
[1000+ other sites yt-dlp supports](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).

- **One field.** Paste a link and the download starts on its own. Or tap **Share** in TikTok/YouTube/Instagram and pick MediaGrab.
- **Detects the platform** for you (yt-dlp picks the right extractor).
- **Best quality**: highest resolution, merged to `Video Title.mp4`.
- **Metadata embedded**: title, uploader, upload date, description, source URL.
- Saved to `Movies/MediaGrab`, so it shows up in your gallery. **Share video** sends it to any app.
- **Instagram login**: tap **Log in to Instagram** and sign in on instagram.com inside the app. Login-only posts then work, and so do private accounts you follow.
- yt-dlp updates itself each time the app opens, so it keeps working when sites change.

## Install

On your phone, tap the **Download APK** button above (or open
https://github.com/Julminus/media-grab/releases/latest/download/MediaGrab.apk),
then open the downloaded file and allow "Install unknown apps" when Android asks.
Installing a newer APK the same way updates the app in place.

Needs Android 10+ on a 64-bit ARM phone (nearly every phone from 2017 on).

## Notes

- Keep the app open until the download finishes; there is no background service.
- Your Instagram session stays on the phone: it's in app-private storage, excluded from backups, and only sent to Instagram. **Log out of Instagram** deletes it.
- Private posts only work if the account you log in with can already see them.
- Only download what you have the right to download.

## Build

JDK 17 and Gradle 8.11: `gradle assembleDebug`. Pushing to `main` builds a signed APK
and publishes it as a GitHub release.

Built on [youtubedl-android](https://github.com/yausername/youtubedl-android)
(yt-dlp + Python + ffmpeg + QuickJS). Licensed GPL-3.0.
Icons from [Lucide](https://lucide.dev) (ISC). Headings use the [Outfit](https://github.com/Outfitio/Outfit-Fonts)
font ([OFL](licenses/OFL-Outfit.txt)).
