# Galaxy S III setup

The regular Color Clock APK needs Android 8.0 (API 26) or later. The KitKat build runs on Android 4.4 (API 19) and was tested on the Sprint SPH-L710. Check **Settings > About device** for the exact model and Android version. Galaxy S III variants use different firmware. The last official LineageOS branches for the GT-I9300 and GT-I9305 were 14.1 (Android 7.1), below the regular app's minimum. The similarly named GT-I9300I (S III Neo) had an Android 11 branch. A newer ROM needs to match the exact model. [GT-I9300](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/i9300.yml) · [GT-I9305](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/i9305.yml) · [GT-I9300I](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/s3ve3gds.yml)

With USB debugging enabled, confirm the handset before installing anything. Replace `SERIAL` with the Galaxy S III serial from the first command.

```sh
adb devices -l
adb -s SERIAL shell getprop ro.product.model
adb -s SERIAL shell getprop ro.build.version.sdk
```

If the phone reports API 26 or later, use the [Android install steps](../README.md#install-on-a-phone). Keep `-s SERIAL` on the commands if you have another device connected. Verify that the clock starts after reboot and that the kiosk and child lock work on the phone.

## Install on Android 4.4

From `android/`, build with the regular local signing setup and the `kitkat` property:

```sh
./gradlew -Pkitkat :app:assembleRelease :app:lintRelease
adb -s SERIAL install -r app/build/outputs/apk/release/app-release.apk
adb -s SERIAL shell am start -n com.giblicious.colorclock.kitkat/com.giblicious.colorclock.MainActivity
```

On Windows use `gradlew.bat` in place of `./gradlew`. Color Clock KitKat has its own package ID and keeps the clock, schedule, nap timer, brightness controls, and settings child lock. On Android 4.4 **Device > Start at boot** controls automatic launch and the hardware buttons remain available. Install updates manually on Android 4.4 using the same signing key. Check the phone's date and time before setting the schedule.

## Lock the clock on Android 6 or 7

The same APK can use Android's lock task mode on Android 6 or later when Color Clock is the device owner. Set the owner over USB before adding any accounts, then open the clock. On an SPH-L710 with stock Android 4.4 this requires a firmware change, such as LineageOS 14.1. The [device-specific LineageOS install procedure](https://lineageos.github.io/lineage_wiki/devices/d2spr/install/) wipes internal storage. Recheck charge limiting after changing firmware.

```sh
adb -s SERIAL shell dpm set-device-owner com.giblicious.colorclock.kitkat/com.giblicious.colorclock.AdminReceiver
adb -s SERIAL shell am start -n com.giblicious.colorclock.kitkat/com.giblicious.colorclock.MainActivity
```

Enable **Child lock** in the clock's settings to protect its kiosk exit. Color Clock blocks safe mode and third-party overlays while the kiosk is active. Android 7 lacks a device-owner switch for the power menu. On a rooted Sprint SPH-L710 running Android 7.1, Color Clock KitKat can also block the physical power key during Child Lock. Turn Child Lock or kiosk mode off to restore the key. The hardware may still force a restart if held long enough. [Android lock task mode](https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode)

On Android 6 or later, Color Clock KitKat checks GitHub on startup and every six hours. It installs its `color-clock-kitkat-<versionCode>.apk` silently when set as device owner. **Device > Check for update** starts a check immediately.

## Continuous power

Color Clock can [read battery status](https://developer.android.com/reference/android/os/BatteryManager) and keep the screen awake. Charge limits need support from the phone's firmware and charging hardware. A charge limit reduces wear on a healthy battery. An old, swollen, damaged, leaking, or unusually hot battery needs attention even if the charge level stays below the limit. Stop using a battery that shows signs of damage. Use a charger and battery approved for the exact handset. [Samsung Galaxy S III manual, Battery Use and Safety](https://www.att.com/support_static_files/manuals/Samsung_Galaxy_S_III.pdf#page=200) · [U.S. Fire Administration battery guidance](https://www.usfa.fema.gov/prevention/home-fires/prevent-fires/batteries/)

Keep the Galaxy S III off unattended power until its battery condition and a supported power setup have been verified. If the exact firmware offers a charge limit, observe under supervision that charging stops at the limit and that the limit still works after a reboot and after reconnecting power. Leave the phone off unattended power if those checks fail. For continuous operation without a battery, use a display designed to run from wall power.

### Sprint SPH-L710

The Sprint SPH-L710 (`d2spr`) was checked on Samsung Android 4.4.2 with existing root access. [Battery Charge Limit](https://github.com/sriharshaarangi/BatteryChargeLimit) 1.1.1 can use `/sys/class/power_supply/battery/charging_enable` as its custom control file, with `1` to enable charging and `0` to pause it. In a USB bench test, the app paused charging at a temporary limit and the SMB347 charger status register confirmed that charging stopped. This adds a charge ceiling for battery wear. It depends on the app running and on the handset's existing battery protections. [SMB347 driver, charge status register](https://github.com/torvalds/linux/blob/master/drivers/power/supply/smb347-charger.c)

The app reapplied the temporary ceiling after Android finished starting. The clock setup uses a 60% ceiling and resumes charging below 50%. Charging was observed at 44% with those settings. Charging can start before the app loads at boot. The test verified the temporary cutoff over a computer's USB connection. The wall charger, powered-off charging, and long-term use remain unverified.

On LineageOS 14.1 (Android 7.1.2), the charger stayed on when the app used `charging_enable`. Use `/sys/class/power_supply/battery/batt_slate_mode` on this ROM, with `0` to enable charging and `1` to pause it. With the 60% ceiling configured, the SMB347 register confirmed charging was off while plugged into a computer above the ceiling, including after reboot. Android may report USB power as disconnected while this switch pauses charging. Recharge below 50% on this ROM and operation with the wall charger remain unverified. [LineageOS device information](https://lineageos.github.io/lineage_wiki/devices/d2spr/)

Samsung's setup instructions call for installing the battery before plugging in the charger. There is no validated battery-free power adapter for the SPH-L710 in this project. A battery-free conversion would need hands-on electrical verification by a qualified technician, including startup, continuous load, and recovery after a power interruption. [Samsung SPH-L710 user guide, Get Started, pp. 1-2](https://manualsfile.com/product/pksfbwc1zd.html)

An inline USB charge limiter can reduce time spent at full charge. With the battery installed, its condition and the phone's original protections still matter. Check what the limiter does when the phone reboots, the controller loses contact with it, or wall power returns. A successful charge cutoff test verifies the cutoff under those conditions. Leave the handset off unattended power until the complete power setup has been evaluated. [U.S. Fire Administration charging guidance](https://www.usfa.fema.gov/blog/lithium-ion-batteries/)
