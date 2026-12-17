# 5D Link

**0.3.0** opens a landscape monitor after PC Connect is ready and waits for shot events without repeatedly scanning the card.

Android USB tethered JPEG preview for the original Canon EOS 5D and an ARM64 phone such as the POCO F4. The app uses Android USB Host permission and requires no root or network access.

## Test with the camera

1. Insert a CompactFlash card, set the camera to JPEG or RAW+JPEG, and select **Communication → PC Connect** in the camera menu. Close any other camera apps on the phone.
2. Connect the camera through a USB OTG adapter. Open 5D Link, tap **Connect**, and grant the Android USB prompt.
3. Confirm the log shows `04A9:3101`, the legacy `canon` driver, the Android file descriptor wrap, the USB interface claim, a successful camera protocol handshake, and a successful storage listing. Wait for **Ready**.
4. The phone opens an immersive landscape monitor once the connection is ready. Press the physical shutter to show the new JPEG. The complete frame fits the display. Pinch or double-tap to zoom, or tap once and choose **Controls** to return to the connection screen.
5. If an image is missed, choose **Controls → Check card**. Use **Copy** in Connection diagnostics to capture the device mode and last checkpoint. For review in **Print/PTP** (`04A9:3102`), disconnect the cable before switching modes and use **Check card** after connecting.

PC Connect allowed the original EOS 5D to save and transfer a photo after a physical shutter press on the tested POCO F4. The same camera would not take a photo while connected in Print/PTP. 5D Link does not issue a shutter-release or card-delete command.

**Diagnosis:** Detection confirms enumeration only. A successful descriptor wrap and interface claim establish the transport. A successful handshake confirms a camera protocol exchange. **Ready** follows a readable storage scan. A **Preview** log entry with the byte count and decoded dimensions confirms receipt of a JPEG.

## Components

| USB identity | Camera setting | Camlib |
| --- | --- | --- |
| `04A9:3101` | PC Connect | libgphoto2 legacy `canon` (class 6) |
| `04A9:3102` | Print/PTP | libgphoto2 `ptp2` |

The app holds its authorized `UsbDeviceConnection` open while libusb borrows the descriptor. libusb runs with discovery disabled and the native adapter restricts driver selection to the reported VID/PID. The camera worker serializes capture-event reads, CF scans, transfers, and teardown.

In PC Connect, 5D Link records existing DCIM JPEG paths on connection and then waits for file-added events. It checks DCIM once to recover an unresolved shot, or when you choose **Check card**. CF-card and USB speed determine how long scans and transfers take. The camera's red access lamp can blink during these operations and while the camera saves a shot. The app downloads the full JPEG up to 32 MiB, decodes it locally and removes the temporary cache copy. It retains the latest preview in memory.

## Build

- Open this directory in Android Studio with SDK 34, JDK 17 and Gradle 8.9. Sync the Gradle project and run `assembleDebug`. The project includes the built ARM64 libraries.
- To rebuild those libraries from the pinned source archives, run `ANDROID_NDK_HOME=/path/to/android-ndk-r27c ./native/build-arm64.sh` on Linux x86-64 with the standard build tools, GNU M4, Make, patch, tar and pkg-config available. Remove only the generated `native/build-arm64` directory first if you need a fresh native build after editing the patch. Then run `assembleDebug` again.
- The provided APK targets Android 14, is installable on ARM64 devices with Android 8 or newer, and uses a development signature. Android requires matching signatures for an in-place upgrade from a previous build of `com.fivedlink.app`.

## Verification

The signed APK's manifest and DEX were checked. The DEX defines `CameraSession` and declares `openNative` with the argument signature expected by the packaged JNI bridge. The packaged Java class and ARM64 JNI libraries were exercised together under an emulated Android 14 runtime using a non-camera file descriptor. Both modes selected their intended camlibs, reached libusb's descriptor validation, reported a failed handshake and closed the Android connection. On the EOS 5D Classic connected to the POCO F4, version 0.2.1 confirmed both protocol handshakes, Print/PTP manual review, and PC Connect physical-shutter detection and full JPEG transfer. The 0.3.0 event loop passed simulated tests for idle waiting, named and unresolved captures, and the manual card check. The landscape monitor and access-lamp behavior still need a hardware retest.

## Native dependencies

The corresponding source archives in `native/vendor` include their original licenses. `native/android-usb.patch` contains the Android-specific changes and `native/build-arm64.sh` builds the exact library configuration.

- [libgphoto2 2.5.31](https://github.com/gphoto/libgphoto2/tree/v2.5.31)
- [libusb 1.0.28](https://github.com/libusb/libusb/tree/v1.0.28)
- [GNU libtool 2.4.7 / libltdl](https://www.gnu.org/software/libtool/)
