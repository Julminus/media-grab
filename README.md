# MediaGrab

Android app that downloads videos from TikTok, YouTube, Instagram and the
[1000+ other sites yt-dlp supports](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).

- **One field.** Paste a link and the download starts on its own. Or tap **Share** in TikTok/YouTube/Instagram and pick MediaGrab.
- **Detects the platform** for you (yt-dlp picks the right extractor).
- **Best quality**: highest resolution, merged to `Video Title.mp4`.
- **Metadata embedded**: title, uploader, upload date, description, source URL.
- Saved to `Movies/MediaGrab`, so it shows up in your gallery. **Share video** sends it to any app.
- yt-dlp updates itself each time the app opens, so it keeps working when sites change.

## Install

On your phone, open
**https://github.com/Julminus/media-grab/releases/latest/download/MediaGrab.apk**,
then open the downloaded file and allow "Install unknown apps" when Android asks.

Needs Android 10+ on a 64-bit ARM phone (nearly every phone from 2017 on).

## Notes

- Keep the app open until the download finishes; there is no background service.
- Instagram often blocks downloads without a logged-in account. Public reels usually work, but not always.
- Only download what you have the right to download.

## Build

JDK 17 and Gradle 8.11: `gradle assembleDebug`. Pushing to `main` builds a signed APK
and publishes it as a GitHub release.

Built on [youtubedl-android](https://github.com/yausername/youtubedl-android)
(yt-dlp + Python + ffmpeg + QuickJS). Licensed GPL-3.0.
