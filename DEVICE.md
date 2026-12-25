# Device integration

Tested on a Blackview BL8800 Pro EEA (TF929, November 2022 V04 vendor firmware) with a 4.14.186 kernel, Android 16 / LineageOS 23.2 GSI, Magisk 31.1 and enforcing SELinux. See [REFERENCE.txt](REFERENCE.txt) for SHA-256 identifiers of the local test inputs. These hashes identify files, not a vendor endorsement.

## Before you start

The module runs privileged startup code and adds live SELinux service rules. Review service.sh and customize.sh before use. Back up your device, retain a matching stock recovery path and know how to disable a Magisk module. Do not flash a boot image from a different build. This project assumes an already configured test device. It does not automate bootloader unlocking, ROM installation or rooting.

Sources for platform tools and project references include [Android SDK](https://developer.android.com/studio), [Magisk](https://github.com/topjohnwu/Magisk/releases) and [Lineage GSI builds](https://github.com/kkhunter2/lineage_gsi/releases).

## Rebuild the camera module locally

1. Obtain the matching original EEA V04 firmware for your own device. Extract the system partition from super.img with compatible sparse image and logical partition tools. Arrange the ten files listed in [stock.json](stock.json) under a local input folder, preserving the paths starting with system/. Include the original system/framework/services.jar and framework.jar. Keep this folder outside your public checkout.
2. Use Python 3.10+, JDK 17, Android platform 36 and R8/D8 8.9.35. The last argument must be a new filename. Example from the repository root:

```powershell
python module.py ../stock "$env:ANDROID_HOME/platforms/android-36/android.jar" ../r8.jar ../ThermalVision-local.zip
```

3. The builder checks input hashes, selects Lepton service and interface classes from the local framework, compiles the Java bridge, adapts the vendor power call and packages the local files with the startup script and ARM64 compatibility shim. The shim source is print.c. The result includes third-party components from your local firmware. Keep the result private.
4. On the prepared device install the signed APK, grant camera access, install the locally assembled module through Magisk and reboot. It replaces any previous module with ID bl8800pro_flir. The first launch can take several seconds.
5. If the sensor stays unavailable, check the module start.log, Android version, package signature, service registration and vendor match. Do not disable SELinux. Disable the module in Magisk and reboot to roll back the integration.

The local rebuild was compared with the module 0.6 used on the test device. The bridge classes.dex matched byte for byte. The module description and ZIP metadata differ. The newly packaged ZIP has not itself been flashed.

## Interface and trust

The binder service checks the caller UID, camera permission and the APK signing certificate at open. It exposes open, read and release. It does not expose a factory calibration write command. The original sensor frame contains 10,332 bytes. The viewer reads 60 rows of 80 big-endian samples after each four-byte line header.

The supplied APK signer certificate SHA-256 is `e9c8f065df2f130efab004c7dbf5f3eec166292708773e2bacc628fcf51a0258`. For an independent build replace the Base64-encoded binary SHA-256 certificate digest in Bridge.java with your own signing certificate digest. Never publish your private key.

## Kernel

The test setup used the original November kernel in a Magisk-patched boot image. No custom Linux kernel was compiled for ThermalVision. Matching kernel sources and redistribution permissions for the full images have not been verified. The boot images, vendor firmware and ROM are excluded.
