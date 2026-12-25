# ThermalVision

**A thermal camera viewer for the Blackview BL8800 Pro on Android 16.** The app appears as **Warmtebeeld** on the phone. Version 2.5 adds a bottom shutter button, the system shutter sound and camera key support.

[Download the signed 2.5 APK](Warmtebeeld-2.5.apk) · [Device setup and module build](DEVICE.md) · [Checksums](SHA256SUMS.txt)

> **Device-specific development build.** The APK requires the separate `bv.lepton.live` service. Installing the APK alone on a stock phone will not enable thermal imaging. This repository includes a local module builder. You must provide the matching vendor files. No signing key, ROM, boot image or factory calibration dump is included.

## Taking photos

Tap the round shutter at the bottom or press the side camera key (Android KEYCODE_CAMERA) to save the live or paused view to **Pictures/Warmtebeeld**. Each PNG uses the current palette, rotation and view mode, without controls or a crosshair. The 960 × 1280 or 1280 × 960 output is a rendered image. It contains no radiometric data. The thermal sensor still provides 80 × 60 samples.

## What changed

### Making a small sensor easier to read

The sensor supplies 80 × 60 thermal samples. Compare the same paused frame in the original and interpolated views. The crosshair still reads 29.0 °C. These images show interpolation, not a claim of increased sensor resolution.

| Original samples | Bicubic interpolation and noise filtering |
| --- | --- |
| <img src="sensor.png" width="270" alt="Blocky native Lepton image"> | <img src="interpolation.png" width="270" alt="Smoother thermal transitions in the same frame"> |

### Aligning the two cameras

Different fields of view and lens positions can put a temperature reading on the wrong visible object. These screenshots show the same mug with a deliberately incorrect **98%** zoom and after automatic alignment at **138%**. Starting again at 191% converged to the same setting. The value depends on the scene.

| Before alignment | After matching zoom and position |
| --- | --- |
| <img src="before.png" width="270" alt="Mug and thermal outline at 98 percent zoom"> | <img src="aligned.png" width="270" alt="Mug and thermal outline after automatic registration"> |

## Controls

| Dutch label | Function |
| --- | --- |
| Warmte / Origineel | Filtered thermal image or original pixel grid |
| Contour / Fusion | Sobel edge overlay or adjustable visible camera blend |
| Visueel / Randen | Visible view or edge map |
| Uitlijnen → Auto | Estimate zoom and offset for the selected distance profile. Terug undoes the match. |
| Volgen aan | Track alignment in Contour and Fusion. Two consistent estimates are required. Vast means the last alignment is held. Temporary changes leave stored profiles intact. |
| SR aan | Combine up to five distinct thermal frames on a 160 × 120 grid when subpixel motion is measurable. Otherwise use interpolation. |
| Pauze / Hervat | Freeze or resume the view. Go Home to release the cameras. |

Drag the measurement point. The displayed value uses the median of up to nine original samples. Celsius is shown when the bridge confirms the expected radiometric mode. Otherwise the value is relative. Temperature accuracy has not been independently calibrated. Avoid relying on these readings for safety decisions.

Fast motion, weak shared edges, reflective surfaces and objects at different distances can cause misalignment. Tracking adjusts one global zoom and translation. The moving-scene test used simulated frames. Real-device tests also confirmed the hold behavior with ambiguous edges. Performance varies with scene and device.

## Build the app

Windows PowerShell, JDK 17 on PATH, Android SDK platform 36 and Build Tools 36.0.0. Set ANDROID_HOME or specify Tools and Platform explicitly.

```powershell
./build.ps1
```

The script prints the path to an unsigned APK in a temporary directory. The shipped APK is signed. A build signed with your own key requires updating the certificate digest in the bridge and rebuilding it. Keep the package name and review [DEVICE.md](DEVICE.md). The app requests camera access and has no Internet permission.

## Run the synthetic tests

With JDK 17, from the checkout directory:

```powershell
javac TestStack.java TestFit.java TestTrack.java TestMotion.java
java TestStack
java TestFit
java TestTrack
java TestMotion
```

These standalone diagnostic programs print measurements for reconstruction, broad and local registration, and simulated motion. They contain snapshots of the algorithm code. TestMotion uses a simulated clock. They do not measure sensor accuracy.

## Project status

Independent experimental project by SimonvanSleuwen. No affiliation with Blackview or Teledyne FLIR. No open-source license has been selected for this publication. Third-party components remain subject to their own terms.
