# 5D Link

**0.4.43** automatically applies language changes after active camera/file operations finish, closes the USB session before recreating the screen, and reconnects through the existing auto-detection flow. Gallery now lists JPEG and CR2 files (unopened RAW tiles use labeled placeholders) and supports multi-select Delete with explicit CF-card confirmation, partial-failure counts, Stop, and refresh; phone copies remain untouched and RAW+JPEG files are selected separately. A subtle connection pulse indicates actual camera requests and received events; idle event waiting does not animate. Connection states remain driven by USB attach, handshake and disconnect events.

**0.4.42** removes Copy settings from the Guide and moves Connection diagnostics, its expandable log, and Copy log into Settings. Diagnostics stays in Settings in portrait and landscape. The Settings tab uses a centered, symmetric eight-tooth gear icon with the existing navigation tint and size. Settings now includes remembered English, Russian, and Arabic interface selection. Arabic uses right-to-left layouts. Language changes recreate the screen when disconnected; with a live camera they are saved for the next app launch to avoid interrupting transfers. Guide reference content is translated. Original diagnostics, file names, and camera metadata remain unchanged.

**0.4.41** adds bottom navigation for **Capture · Gallery · Guide · Settings**, hidden in the full-screen photo viewer. GPS geotagging, photography conditions, and photographer/copyright configuration now live in Settings with existing preferences preserved. Photo Info remains in the viewer. Guide is an offline reference for Portrait, Landscape, Action, Street, Night/tripod, and Close-up/product photography, including mode, aperture, shutter target, ISO, focus and explanations. Copy settings copies reference text only. Guide recommendations are starting points; users adjust controls on the camera. Incoming captures update the dashboard while Guide or Settings stays open.

**0.4.40** carries the CR2 orientation tag into the extracted JPEG preview, without recompressing pixels or modifying the original RAW. Android can then rotate the viewer, dashboard/gallery thumbnails, and exported preview JPEG consistently, independently of shooting mode. Rotation still requires valid camera orientation metadata. Toolbar icons and labels, including icon-only arrows, are centered as a group. Swipe left for older photos or right for newer photos while fitted to the screen; zoomed gestures pan. Delete stays visible but disabled for cached camera photos after disconnect, with a reconnect hint. It remains enabled for connected-session JPEG/CR2 photos regardless of shooting mode. Recent private-cache previews remain viewable after disconnect and are separate from phone-gallery saves.

**0.4.39** removes phone shooting direction from Photography conditions, its settings explanation, and newly exported JPEG reports. The alignment note and phone orientation sensor tracking are removed. Sun elevation/direction, location, capture time, and weather remain available. Previously saved JPEGs retain their existing metadata.

**0.4.38** shows file size in **Info** using decimal megabytes (1 MB = 1,000,000 bytes), to two decimal places. JPEG size, embedded JPEG preview size, and downloaded original RAW size have separate labels. It uses files already downloaded by the app and does not trigger another camera transfer. Sizes refer to the received files; exported JPEG metadata can change the size of the phone copy.

**0.4.37** applies a shared visual system to the dashboard, welcome screen, gallery, photo viewer, settings, and Info dialogs. Body/button text is 14 sp, captions 12 sp, section headings 20 sp, and hero headings 28 sp. Controls share 12 dp corners, cards 16 dp corners, and rows use an 8 dp gap with 16 dp section spacing. Buttons and toolbar icons are centered consistently; metadata stays aligned for reading. Search and photographer fields share the same focus treatment. Gallery thumbnails are rounded and clipped. Exposure chips use the same caption size and centered layout on the dashboard and viewer, scrolling horizontally when needed. Photo toolbar text uses a consistent caption size, with extra height and centered wrapping rows at larger font scales. JPEG/RAW saves, USB communication, camera originals, and metadata writing keep their existing behavior.

**0.4.36** unifies JPEG and RAW preview controls in one dock with equal-size buttons and consistent gaps. Order is Zoom, Save JPEG, Save RAW (when available), Info, Delete (when available). The separate RAW save row is removed. Fully decoded embedded RAW previews now support the 100%/Fit control, referring to embedded JPEG pixels rather than full RAW sensor data. The dock fits narrow portrait and landscape screens.

**0.4.35** fixes photographer information visibility in Info and Detailed metadata. A labeled section shows the details configured for the next JPEG save and, after successful saving during the current session, the details applied to that JPEG. Changing photographer settings re-enables Save JPEG to create a new copy with the updated details. Camera originals remain unchanged. The metadata reader now also reads standard XMP photographer, copyright, and IPTC Core contact fields from JPEGs, alongside EXIF attribution. These embedded fields appear in the summary and organized details. Some phone gallery apps do not display these fields.

**0.4.34** adds optional **Photographer information** settings, off by default. Enter a photographer name, copyright notice, email, phone, and website. These apply to **Save JPEG** (including embedded RAW previews) and JPEG gallery batch copies. Nonblank fields replace existing attribution; blank fields preserve it. Name and copyright use standard Dublin Core XMP, with ASCII values mirrored in EXIF Artist/Copyright. Unicode remains intact in XMP. Contact uses standard IPTC Core XMP CreatorContactInfo fields. These are metadata, not a visible watermark. Contact details are readable by recipients. Turning the option off preserves existing metadata and retains your settings for later. Original camera files and RAW copies stay unchanged. Export stops if photographer metadata cannot be written.

**0.4.33** adds an optional **Photography conditions** report in Info for new captures. Enable **Conditions report** on the dashboard and grant location access. It records phone time and location, locally calculated sun elevation/azimuth, and the phone rear-camera direction when a reliable compass reading is available. Align the phone with the EOS lens for shooting direction. Open-Meteo supplies hourly estimates of temperature (°C), humidity, wind speed (km/h), and weather description. Weather lookup sends rounded coordinates and the capture date over HTTPS. **Save JPEG** embeds the report in XMP, preserving the original EXIF, Canon MakerNotes and JPEG image data. Weather depends on internet access and a fresh capture location. Old card photos receive no present-day conditions.

**0.4.32** enables Delete for RAW (CR2) captures as well as JPEGs in all shooting modes. Confirmation names the exact file on the CF card. A RAW+JPEG pair is deleted one file at a time.

[Download the 5D Link 0.4.43 APK](https://github.com/talalhattoukh-cpu/5D-Link/raw/refs/heads/main/apk/5D-Link-0.4.43-debug.apk)

**0.4.31** uses a plain black Android startup frame before the welcome page, removing the brief cropped square logo on Android 12 and later. The rounded artwork appears on the welcome page.

**0.4.30** adds the silver-and-red 5D Link artwork as the Android app icon and a portrait/landscape welcome screen. Tap **Open dashboard** to continue. Connecting the EOS 5D by USB opens the camera dashboard directly.

**0.4.29** builds on **0.4.24** and gives the PC Connect dashboard a single red **Shutter** button with a circular shutter icon. Confirm to take one photo on the camera.

**0.4.24** keeps the dashboard visible when the EOS 5D connects in PC Connect. The first incoming photo opens in full screen. You can also tap **Full screen** to open the monitor before taking a shot.

**0.4.23** tests capturing a single remote shot to the CF card without sending the key-lock command on the original EOS 5D in PC Connect. The diagnostic build confirmed that the camera rejects the corresponding unlock both before and after remote exit. The app still exits remote mode after the shot and reopens the USB session once if cleanup fails. Recovery never repeats the shutter command.

**0.4.22** adds targeted EOS 5D remote-shutter diagnostics. If key unlock fails, the log records whether the USB write failed, the reply was incomplete or missing, or the camera returned an error status. It also records whether the driver still considered remote mode active during that attempt. The one-shot capture and automatic reconnect behavior are unchanged.

**0.4.21** automatically connects when Android detects the EOS 5D while the app is open or already attached when the app starts. Android may ask to open 5D Link or allow USB access. After a manual disconnect or denied permission, tap **Connect** to retry with the same cable, or unplug and reconnect it. The experimental remote shutter now exits remote mode before retrying a pending key unlock. The single reconnect fallback remains available.

**0.4.20** attempts one USB session reopen when remote-shutter cleanup fails, then checks for photos added since the attempt. The shutter command is never repeated during recovery. Diagnostics distinguish capture, key unlock, and remote-exit results.

**0.4.19** adds an experimental, single-shot **Remote shutter** test for the original EOS 5D in **PC Connect**. Confirm **Take photo** to write one shot to the CF card. The app releases the remote session after each attempt and uses the existing JPEG/CR2 preview flow.

**0.4.18** shows reported CF-card space and the legacy Canon battery condition on the dashboard. Readings update at connection and pull-to-refresh. In Gallery, load the card, tap **Select**, choose JPEGs, then tap **Copy**. Batch copy saves the original JPEGs. Stop keeps copies that have already completed.

**0.4.17** adds separate **Save JPEG** and **Save RAW** controls. Save RAW appears when the captured CR2 or a matching CR2 on the camera is known. On Android 10 and later, original CR2 files go to **Download/5D Link**.

**0.4.16** moves the Orientation icon beside **Full screen** in Latest capture. Orientation is available before you take a photo.

**0.4.15** simplifies the dashboard connection card. The mode line and empty refresh message are gone, and the Orientation icon sits beside the app title.

**0.4.14** brightens the EOS 5D dashboard image with a short fade once the camera connects. Delete is available for JPEGs received from the current camera session, including the latest capture. Deletion still requires confirmation and leaves saved phone copies in place.

**0.4.13** adds an EOS 5D photo behind the dashboard header and a shared graphite palette, typography and control sizes. Pull down from the top of the dashboard to check for new card photos in place. While disconnected, the same gesture checks for a supported USB camera.

**0.4.12** shows recent shots and loaded CF-card JPEGs in the same gallery and swipe sequence. Use **Load from camera** to add the card. The viewer has direct **Dashboard** and **Gallery** buttons, and Android Back from the viewer goes to the dashboard.

**0.4.11** combines photo review in one Gallery. Latest capture opens directly in the viewer, with the same newest-first order as **Recent**. Choose **On camera** to browse JPEGs on the CF card.

**0.4.10** groups repeated Canon file notifications without filenames into one bounded recovery cycle. Camera gallery tiles fall back to previews made from the full JPEG when an embedded thumbnail is unavailable, with a concise diagnostic if both attempts fail.

**0.4.9** shows the address lookup at the top of **Info** before saving, formats partial addresses returned by Android, and lets you retry when lookup is unavailable.

**0.4.8** adds space between full-screen controls and optional GPS geotagging. Turn on **GPS geotagging** from the dashboard and allow Android location access. While 5D Link is in the foreground in PC Connect, it uses a recent phone location for new capture events. **Info** shows the coordinates and any address returned by Android. **Save** embeds them in the phone’s JPEG copy, including JPEGs saved from RAW previews. Address lookup may require a network connection. With a location fix and no address, the copy still includes coordinates. With the option off or no fresh fix, the app saves as before.

**0.4.7** keeps a back control and connection status at the top of the photo viewer. Tap the photo for a bottom action bar with Save, Info, and applicable zoom and deletion controls. The arrows and swipe gestures both browse the current sequence.

**0.4.6** opens the camera gallery as a full-screen thumbnail grid. Tap a photo, swipe through the current gallery results, or tap the viewer to reveal **Delete**. Deleting requires confirmation and removes only the named JPEG from the CF card.

**0.4.5** starts a detected RAW transfer after the first card check when a companion JPEG is absent. **Info** reads detailed EXIF and Canon MakerNotes from the original CR2.

**0.4.4** handles CR2 capture events as well as JPEG events. A JPEG companion takes priority, and RAW-only captures can display the camera's embedded JPEG. A new shot replaces an older photo in the full-screen monitor.

**0.4.3** organizes detailed metadata into exposure and lighting, focus and drive, camera and lens, and image and color. Raw MakerNote arrays and wire-format details are available under **Technical fields**.

**0.4.2** puts the searchable camera gallery on the dashboard, shrinks the review controls, and shows the recorded shooting mode in **Latest capture** and **Info**.

**0.4.1** expands **Info** with readable EXIF and Canon MakerNotes from the original JPEG and adds a searchable **Camera gallery** for JPEGs already on the CF card.

**0.4.0** adds a graphite review dashboard, a recent-capture gallery, exposure settings read from original JPEGs, and locally calculated luminance, RGB, and clipping views.

**0.3.4** adds browsing for the five most recent previews, a **100%** focus check, an in-app orientation setting, and an always-visible connection indicator.

**0.3.3** lets you save an original JPEG from the preview to your phone.

**0.3.2** labels Print/PTP as review only and shows progress during manual card checks. Diagnostics identify when an unresolved capture triggers a recovery scan.

**0.3.1** opens a full-screen monitor in portrait or landscape after PC Connect is ready. Enable Android auto-rotate to switch orientations by turning the phone. The capture session stays open during rotation.

Android USB tethered JPEG preview for the original Canon EOS 5D and an ARM64 phone such as the POCO F4. The app uses Android USB Host permission and requires no root or network access.

## Test with the camera

1. Insert a CompactFlash card, set the camera to JPEG or RAW+JPEG, and select **Communication → PC Connect** in the camera menu. Close any other camera apps on the phone.
2. Connect the camera through a phone USB OTG adapter and a 5-pin USB Mini-B data cable. Open 5D Link, tap **Connect**, and grant the Android USB prompt.
3. Expand **Connection diagnostics** to confirm the log shows `04A9:3101`, the legacy `canon` driver, the Android file descriptor wrap, the USB interface claim, a successful camera protocol handshake, and a successful storage listing. Wait for **Ready**.
4. The phone opens an immersive monitor once the connection is ready. Press the physical shutter to show the new JPEG after transfer and decoding. The complete frame fits the current orientation. Pinch or double-tap to zoom, or tap once and choose **Dashboard** to return to the connection screen.
5. If an image is missed, choose **Dashboard → Check card**. Use **Copy log** in **Connection diagnostics** to capture the device mode and last checkpoint. For review in **Print/PTP** (`04A9:3102`), disconnect the cable before switching modes and use **Check card** after connecting.
6. With auto-rotate enabled, rotate the phone while waiting for a shot and again while reviewing one. Confirm the session stays connected, the full image refits, and the next shot still appears automatically. After initial card activity settles, leave the camera idle for 15 seconds and check the CF access lamp.
7. To keep a photo, tap the preview once and choose **Save**. On Android 10 and later it appears in the gallery under **Pictures/5D Link**. On Android 8 or 9, choose a local folder in the file picker. You can also save the last preview after disconnecting the camera.
8. Tap a dashboard thumbnail to open the photo, or swipe right for an older photo and left for a newer one while the full image fits the screen. Tap once to show **Older**, **Newer**, **100%**, **Info**, and **Save**. Choose **100%** to check focus at actual pixel size, then **Fit** to show the complete image. **Info** shows available EXIF details and the luminance histogram, with options for RGB and a clipping map. The map estimates clipping in the decoded JPEG preview. The five most recent captures are available until you exit. Review and saving work after USB disconnect.
9. From the connection screen, open **Orientation** and choose **Follow phone**, **Portrait**, or **Landscape**. Follow phone uses Android's rotation setting. The other two choices keep the app in that orientation and are remembered across launches.
10. Tap **Info** on the dashboard or preview for exposure settings, capture time, and the histogram. The capture date and time use the original EXIF values, including the camera's subsecond and time-zone offset values when present. Tap **Detailed metadata** for grouped camera settings, then **Technical fields** for low-level EXIF and MakerNotes. The saved JPEG keeps the original metadata bytes.
11. To review older JPEG/CR2 files, connect the camera and tap **Gallery** on the dashboard. The app loads the CF card's JPEG/CR2 files into a grid. Use Select to copy JPEGs or delete selected JPEG/CR2 files after confirmation; phone copies stay intact. **Refresh** reads the card again. Search by filename or folder, then tap a tile to open it. From the viewer, swipe right for older photos, left for newer ones, or tap **Gallery** to return to the grid. Listing a large card can take a minute or more in Print/PTP.
12. To delete a JPEG, open it from the gallery, tap the viewer to reveal **Delete**, and confirm the exact path. This permanently removes that JPEG from the camera card. Any RAW companion and saved phone copies remain separate.

PC Connect allowed the original EOS 5D to save and transfer a photo after a physical shutter press on the tested POCO F4. The same camera would not take a photo while connected in Print/PTP. PC Connect also supports the app’s confirmed single-shot Shutter action. Card deletion is available for explicitly confirmed JPEG/CR2 files, individually or through Gallery multi-select.

**Diagnosis:** Detection confirms enumeration only. A successful descriptor wrap and interface claim establish the transport. A successful handshake confirms a camera protocol exchange. **Ready** follows a readable storage scan. A **Preview** log entry with the byte count and decoded dimensions confirms receipt of a JPEG.

The preview log measures the time from starting the download to accepting the review image. To measure shutter-to-preview time, also account for the camera saving the JPEG and sending the event.

## Components

| USB identity | Camera setting | Camlib |
| --- | --- | --- |
| `04A9:3101` | PC Connect | libgphoto2 legacy `canon` (class 6) |
| `04A9:3102` | Print/PTP | libgphoto2 `ptp2` |

The app holds its authorized `UsbDeviceConnection` open while libusb borrows the descriptor. libusb runs with discovery disabled and the native adapter restricts driver selection to the reported VID/PID. The camera worker serializes capture-event reads, CF scans, transfers, and teardown.

In PC Connect, 5D Link records existing DCIM JPEG and CR2 paths on connection and waits for file-added events. Named JPEGs open directly. When a CR2 is reported, the app checks the card once for a companion JPEG before downloading the CR2. The app retries the scan only if a preview is unavailable or cannot be opened, with no periodic card scans between shots. **Check card** also runs on demand. The original 5D rejected a direct CR2 thumbnail request in hardware testing, so the app downloads the CR2 once and extracts an embedded JPEG locally. **Info** reads settings and technical fields from the CR2 before it is removed from the cache. The app labels RAW previews and saves them as `_preview.jpg`, leaving the original CR2 on the card. Use JPEG or RAW+JPEG for full-size JPEG review.

CF-card and USB speed determine how long scans and transfers take. The red access lamp can blink during these operations and while the camera saves a shot. A normal JPEG download preserves the original bytes and EXIF, and **Save to phone** uses the cached file without rereading the camera. Optional geotagging adds metadata to the saved copy without recompressing the JPEG.

**Camera gallery** uses the serialized camera worker in both USB modes. It lists JPEG/CR2 files on demand and loads thumbnails for visible tiles. If a camera thumbnail is unavailable, it can read that JPEG and downsample it locally. Gallery swipes follow the current search results. Delete is scoped to the confirmed JPEG/CR2 paths, retains the existing native protected-file check, reports partial batch failures, and updates the grid after successful deletions. AndroidX ExifInterface reads the exposure summary from the original file. Metadata Extractor reads the detailed EXIF directories, GPS when present, and documented Canon MakerNotes. The app displays readable values and leaves unsupported MakerNotes in the unchanged original JPEG.

The shooting-mode badge prefers Canon's recorded exposure mode and easy mode, then falls back to EXIF Exposure Program for P, Tv, Av, or M. A Canon Bulb code or recorded Bulb duration distinguishes B from M. The original 5D's C position can recall settings from another shooting mode. The app shows a recorded exposure mode and leaves C unlabeled when the file cannot identify the dial position. [Canon MakerNote field reference](https://exiftool.org/TagNames/Canon.html#CameraSettings)

## Build

Publish each completed version to GitHub with its source and matching signed APK in `apk/`. Keep the download link above pointed to the current version.

- Open this directory in Android Studio with SDK 34, JDK 17 and Gradle 8.9. Sync the Gradle project and run `assembleDebug`. The project includes the built ARM64 libraries.
- Run `gradle :app:testDebugUnitTest` for the committed Robolectric control/lifecycle tests. The release verification also uses the existing extended regression suite.
- To rebuild those libraries from the pinned source archives, run `ANDROID_NDK_HOME=/path/to/android-ndk-r27c ./native/build-arm64.sh` on Linux x86-64 with the standard build tools, GNU M4, Make, patch, tar and pkg-config available. Remove only the generated `native/build-arm64` directory first if you need a fresh native build after editing the patch. Then run `assembleDebug` again.
- The provided APK targets Android 14, is installable on ARM64 devices with Android 8 or newer, and uses a development signature. Android requires matching signatures for an in-place upgrade from a previous build of `com.fivedlink.app`.

## Verification

0.4.43 passed 78 automated tests, including simulated USB-worker closure before language recreation/reconnection, Arabic RTL, exact-path bulk deletion, protected-file partial failure, disconnect/Stop handling, selection layout in all three languages, idle/activity pulse behavior, and the existing preview/metadata regressions. The APK is versionCode 53, retains the previous signing certificate, and packages the same six native libraries as 0.4.42 byte for byte. No physical camera or phone was connected for this release; on-device USB and camera validation remains pending.

The signed APK's manifest and DEX were checked. The DEX defines `CameraSession` and declares `openNative` with the argument signature expected by the packaged JNI bridge. The packaged Java class and ARM64 JNI libraries were exercised together under an emulated Android 14 runtime using a non-camera file descriptor. Both modes selected their intended camlibs, reached libusb's descriptor validation, reported a failed handshake and closed the Android connection. On the EOS 5D Classic connected to the POCO F4, version 0.2.1 confirmed both protocol handshakes, Print/PTP manual review, and PC Connect physical-shutter detection and full JPEG transfer. The 0.3.0 event loop passed simulated tests for idle waiting, named and unresolved captures, and the manual card check. The landscape monitor and access-lamp behavior still need a hardware retest.

## Native dependencies

The corresponding source archives in `native/vendor` include their original licenses. `native/android-usb.patch` contains the Android-specific changes and `native/build-arm64.sh` builds the exact library configuration.

- [libgphoto2 2.5.31](https://github.com/gphoto/libgphoto2/tree/v2.5.31)
- [libusb 1.0.28](https://github.com/libusb/libusb/tree/v1.0.28)
- [GNU libtool 2.4.7 / libltdl](https://www.gnu.org/software/libtool/)

## Remote shutter research

The pinned legacy Canon driver lists the original EOS 5D in PC Connect mode (`04A9:3101`) as `CAP_SUP`. Its `camera_capture` method calls `canon_int_capture_image`, which starts remote control and changes the capture transfer mode. This is separate from the app's verified physical-shutter event flow. The app uses the bundled `gp_camera_capture` bridge for one confirmed shot, then returns to physical-shutter monitoring. Earlier user hardware diagnostics confirmed JPEG/CR2 remote capture; this release keeps the native capture implementation unchanged.

The dashboard shows reported battery condition and card capacity when available. Recovery reopens the session and looks for the resulting file; it does not repeat the shutter command. **Check card** lists and reviews files without deleting them. Autofocus, camera-busy recovery and all new lifecycle behavior still require testing on the physical camera for this release.

- [EOS 5D model entry](https://github.com/gphoto/libgphoto2/blob/v2.5.31/camlibs/canon/canon.c#L295)
- [Legacy capture entry point](https://github.com/gphoto/libgphoto2/blob/v2.5.31/camlibs/canon/library.c#L584-L601)
- [Legacy remote capture flow](https://github.com/gphoto/libgphoto2/blob/v2.5.31/camlibs/canon/canon.c#L1440-L1520)

## Future composite video experiment

The Canon VC-100 can carry the EOS 5D's composite video output to an EasyCAP capture adapter. This would capture the camera's playback display at composite video resolution. The 5D Classic has no Live View, and the USB Mini-B connection is still the path for full-resolution JPEGs.

EasyCAP models use several chipsets. Before adding a video input, check the actual adapter's USB ID and whether it streams on the POCO F4. The UTV007 commonly uses USB ID `1b71:3002` and Linux's `usbtv` driver. Capture on Android needs compatible driver support or a separate USB capture implementation. 5D Link currently supports the Canon USB photo connection.

## Photography conditions

The report uses phone time at the camera file notification, or when the remote shutter command is sent. Weather is an hourly model estimate from [Open-Meteo](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The public API is intended for non-commercial use under its [API terms](https://open-meteo.com/en/terms). Sun elevation is geometric and excludes atmospheric refraction. Direction comes from the phone and is corrected to true north when location is available. Unreliable, stale, and near-vertical compass readings are omitted.

Weather runs asynchronously and reuses responses for the same hour and rounded location. Offline or unavailable readings are marked unavailable, with Retry weather in Info. Save JPEG waits up to two seconds for weather before embedding the available report. Its XMP property is ConditionsReport in the 5D Link namespace. Compatible metadata tools can read it. Phone gallery apps may omit custom XMP fields from their own information screens. RAW copies and gallery batch copies preserve their original files. Disable Conditions report before saving to omit it from the saved JPEG.
