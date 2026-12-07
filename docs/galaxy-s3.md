# Galaxy S III setup

Color Clock needs Android 8.0 (API 26) or later. Check **Settings > About device** for the exact model and Android version. Galaxy S III variants use different firmware. The last official LineageOS branches for the GT-I9300 and GT-I9305 were 14.1 (Android 7.1), below the app's minimum. The similarly named GT-I9300I (S III Neo) had an Android 11 branch. A newer ROM needs to match the exact model. [GT-I9300](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/i9300.yml) · [GT-I9305](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/i9305.yml) · [GT-I9300I](https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/s3ve3gds.yml)

With USB debugging enabled, confirm the handset before installing anything. Replace `SERIAL` with the Galaxy S III serial from the first command.

```sh
adb devices -l
adb -s SERIAL shell getprop ro.product.model
adb -s SERIAL shell getprop ro.build.version.sdk
```

If the phone reports API 26 or later, use the [Android install steps](../README.md#install-on-a-phone). Keep `-s SERIAL` on the commands if you have another device connected. Verify that the clock starts after reboot and that the kiosk and child lock work on the phone.

## Continuous power

Color Clock can [read battery status](https://developer.android.com/reference/android/os/BatteryManager) and keep the screen awake. Charge limits need support from the phone's firmware and charging hardware. A charge limit reduces wear on a healthy battery. An old, swollen, damaged, leaking, or unusually hot battery needs attention even if the charge level stays below the limit. Stop using a battery that shows signs of damage. Use a charger and battery approved for the exact handset. [Samsung Galaxy S III manual, Battery Use and Safety](https://www.att.com/support_static_files/manuals/Samsung_Galaxy_S_III.pdf#page=200) · [U.S. Fire Administration battery guidance](https://www.usfa.fema.gov/prevention/home-fires/prevent-fires/batteries/)

Keep the Galaxy S III off unattended power until its battery condition and a supported power setup have been verified. If the exact firmware offers a charge limit, observe under supervision that charging stops at the limit and that the limit still works after a reboot and after reconnecting power. Leave the phone off unattended power if those checks fail. For continuous operation without a battery, use a display designed to run from wall power.

### Sprint SPH-L710

The Sprint SPH-L710 (`d2spr`) was checked on Samsung Android 4.4.2. The system reports charge level and battery temperature over ADB. The kernel exposes a root-owned charging toggle, but no supported charge percentage limit was found. The latest official LineageOS for this variant is Android 7.1. [LineageOS device information](https://lineageos.github.io/lineage_wiki/devices/d2spr/)

Samsung's setup instructions call for installing the battery before plugging in the charger. There is no validated battery-free power adapter for the SPH-L710 in this project. A battery-free conversion would need hands-on electrical verification by a qualified technician, including startup, continuous load, and recovery after a power interruption. [Samsung SPH-L710 user guide, Get Started, pp. 1-2](https://manualsfile.com/product/pksfbwc1zd.html)

An inline USB charge limiter can reduce time spent at full charge. With the battery installed, its condition and the phone's original protections still matter. Check what the limiter does when the phone reboots, the controller loses contact with it, or wall power returns. A successful charge cutoff test verifies the cutoff under those conditions. Leave the handset off unattended power until the complete power setup has been evaluated. [U.S. Fire Administration charging guidance](https://www.usfa.fema.gov/blog/lithium-ion-batteries/)
