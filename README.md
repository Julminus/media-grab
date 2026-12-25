# MediaGrab

[![Download APK](https://img.shields.io/badge/Download-MediaGrab.apk-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Julminus/media-grab/releases/latest/download/MediaGrab.apk)

Tap the button on your phone to download the latest APK, then open it to install.

Android app that downloads videos from TikTok, YouTube, Instagram and the
[1000+ other sites yt-dlp supports](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).

- **One field.** Paste a link and the download starts on its own. Or tap **Share** in TikTok/YouTube/Instagram and pick MediaGrab.
- **Detects the platform** for you (yt-dlp picks the right extractor).
- **Best quality**: highest resolution, merged to `Video Title.mp4`.
- **Posts with several videos** save every video, numbered. A playlist or channel link stops after the first 20 (per section, for a channel page).
- **Metadata embedded**: title, uploader, upload date, description, source URL.
- Saved to `Movies/MediaGrab`, so it shows up in your gallery. **Share video** sends it to any app.
- **Instagram login**: tap **Log in to Instagram** and sign in on instagram.com inside the app. Login-only posts then work, and so do private accounts you follow.

## What to expect

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" width="240" alt="MediaGrab home screen: a Video link field with a paste button, a Download button, and a Log in to Instagram option">
      <br><sub><b>1.</b> Paste or share a link</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/done.png" width="240" alt="Finished download: a card showing the detected site PEERTUBE, the title What is PeerTube? by Framasoft, Saved to Movies/MediaGrab, and a Share video button">
      <br><sub><b>2.</b> It detects the site and downloads</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/dark.png" width="240" alt="The same finished download in dark mode">
      <br><sub><b>3.</b> Follows your dark mode</sub>
    </td>
  </tr>
</table>

1. Copy a video link, or tap **Share** in TikTok, YouTube or Instagram and pick **MediaGrab**.
2. The download starts by itself. A card shows which site it detected, the title and the uploader, with a progress bar while it works.
3. When it's done, the video is in your gallery under **Movies/MediaGrab** as `Video Title.mp4`. Tap **Share video** to send it anywhere.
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
