# SM6375 raw-I/Q access feasibility audit

**Audit date:** 2026-12-23  
**Target device:** Samsung Galaxy Tab A9+ 5G SM-X216B / SM6375  
**Target RF hypothesis:** cellular n77 overlap with 3.7–4.2 GHz C-band; project reference carrier 3990.1 MHz  
**Scope:** read-only source audit. No device commands, firmware changes, register writes, bootloader changes, or hardware changes were performed.

## Executive result

The public source material confirms that this device family includes Qualcomm WLAN and Qualcomm DIAG infrastructure. It does **not** document a public, ordinary-Android application API that delivers raw cellular I/Q samples. The existence of DIAG binaries or a generic DIAG HAL is not proof that an unprivileged APK can use it, nor that the modem's FTM path can produce RX samples.

The Wi-Fi raw-I/Q projects found during this audit are not a viable route to the 3990.1 MHz C-band target: the documented WCN3990 capture path is for 5 GHz Wi-Fi channels and requires root, an unlocked bootloader, a custom kernel/module, and device-specific firmware/kernel matching.

**Decision:** do not start a DVB-S2 demodulator port or prediction/feedback integration until a permitted, real raw-I/Q source is demonstrated. Preserve the existing ATSC work unchanged.

## Device-specific source evidence

### Device tree

The public device tree `gta9p/android_device_samsung_gta9p` lists `qca_cld3_wlan.ko` in `modules.load`. This confirms the Qualcomm CLD3 WLAN driver family is used; it does not identify a raw-I/Q export interface.

- [Device modules.load](https://github.com/gta9p/android_device_samsung_gta9p/blob/lineage-20/modules.load)
- [Device proprietary-files manifest](https://github.com/gta9p/android_device_samsung_gta9p/blob/lineage-20/proprietary-files.txt)

The proprietary-files manifest names diagnostic components including `diag-router`, `diag_mdlog`, `diag_socket_log`, `athdiag`, `cnss_diag`, `myftm`, Qualcomm DIAG libraries, QMI/QRTR libraries, and the QTI DIAG HAL manifest. These are engineering/diagnostic plumbing components; their presence alone does not grant an ordinary APK access.

### Common vendor init and DIAG HAL

The newer public GTA9P common-vendor tree includes:

- [vendor.qti.diag.rc](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/init/vendor.qti.diag.rc): starts `/vendor/bin/diag-router`; the service runs as user `system`, group `system`.
- [DIAG HAL VINTF manifest](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/vintf/manifest/vendor.qti.diag.hal.service.xml): declares HIDL `vendor.qti.diaghal@1.0::Idiag/default`.
- The public Qualcomm HIDL declaration [Idiag.hal](https://github.com/tadiphone-caf/vendor_qcom_proprietary/blob/9a79e3c6b709ced2c53befa46628395989d8892b/interfaces/diaghal/1.0/Idiag.hal) exposes generic `open`, `ioctl`, `write`, and `close` operations. It is a DIAG transport interface, not a documented raw-I/Q service. There is no named `getIqSamples` or equivalent API in this interface.
- [Wi-Fi init](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/init/wifi_qcom.rc) assigns Wi-Fi configuration/debug attributes to the `wifi` or `system` users; it does not expose a raw sample file or app-facing I/Q socket.

A generic DIAG HAL could carry diagnostic packets for a suitably authorized client. This audit did not find evidence that a normal third-party APK is authorized to find/use that HAL on the stock tablet. The DIAG daemon running under `system:system` and the existence of a HIDL manifest must not be confused with ordinary application permission.

## Why the WCN3990 Wi-Fi route is excluded for this satellite target

The project [abdukir/mi9-wifi-fpv](https://github.com/abdukir/mi9-wifi-fpv) demonstrates a real internal-Wi-Fi-chip I/Q capture on a rooted Xiaomi Mi 9 using WCN3990 and PHYDBG2AXI. Its own README and technical note specify Wi-Fi channel centres in the 5.18–5.865 GHz range, not 3.9901 GHz. It also requires an unlocked bootloader, root/KernelSU, a custom kernel capable of loading a module, and a matching firmware/kernel build.

Therefore:
- it is an interesting proof that some Qualcomm Wi-Fi PHY debug blocks can produce I/Q;
- it is not evidence that the tablet's Wi-Fi path covers 3.9901 GHz;
- it is not portable to the locked SM-X216B under the project's constraints;
- do not port this project for the current C-band target.

References:
- [mi9-wifi-fpv README](https://github.com/abdukir/mi9-wifi-fpv/blob/main/README.md)
- [mi9-wifi-fpv HOW_IT_WORKS](https://github.com/abdukir/mi9-wifi-fpv/blob/main/docs/HOW_IT_WORKS.md)

The SM6375 kernel source also contains an ath10k spectral-scan implementation that emits FFT/spectral bins. FFT summary bins are not a continuous complex I/Q stream, and that generic ath10k code is not proof that the tablet's proprietary `qca_cld3_wlan` path exposes the same interface.

## Same-SoC cellular modem precedent

The public [kali-nethunter-rhodep](https://github.com/d4rks1d33/kali-nethunter-rhodep) research targets a Motorola Moto G82 using the same SM6375/Snapdragon 695 SoC. Its [15 October 2026 live IQ execution report](https://github.com/d4rks1d33/kali-nethunter-rhodep/blob/main/docs/modem-diag-wip/SESSION13-IQ-LIVE-EXECUTION.md) records that the tested FTM RX IQ-capture command sequence was accepted by the modem but returned `num_captures=0` in every reported attempt. The report attributes this to a firmware-side RF calibration/carrier activation gate not exposed through the investigated AP-side route.

This is strong negative evidence for the general SM6375 modem route, but it is **not proof** that Samsung's modem firmware has identical behavior. The Moto and Samsung product boards and firmware builds are not the same. No modem register-write recipe is included here; the report also documents resets/crashes from unsafe protected-memory access.

## What this establishes—and what it does not

Established from public sources:
1. The tablet device tree uses Qualcomm CLD3 WLAN components.
2. The vendor image includes Qualcomm diagnostic binaries and a generic DIAG HIDL interface.
3. The DIAG router runs as `system:system`; the public interface is generic DIAG transport, not a raw-I/Q API.
4. The documented WCN3990 raw-I/Q demonstration is 5 GHz Wi-Fi-only, requires root/custom-kernel facilities, and is not a 3.99 GHz satellite receiver.
5. A same-SoC modem investigation reported accepted FTM IQ-capture commands but zero returned samples.

Not established:
1. Whether Samsung's exact stock modem firmware has a separate working C-band-capable raw-I/Q route.
2. Whether the retail SM-X216B exposes any authorized DIAG client path beyond privileged service/engineering components.
3. Whether a carrier centered at 3990.1 MHz can be received with adequate signal quality through the device's existing RF front-end.
4. Whether raw I/Q from the tablet can be delivered to an ordinary APK.

## Next gate

Do not write a DVB-S2 receiver, LDPC/BCH path, or predictor integration yet.

The next permissible gate is a **read-only access check** for the DIAG HAL from an ordinary app context, with no FTM command, no RF retune, no ioctl/write, and no register access. Its only possible outcomes are:
- **HAL absent / permission denied:** stop the software-only cellular-I/Q route under the current no-root/no-firmware-change constraints. Do not spend effort on a DVB-S2 pipeline that has no input.
- **HAL found and app authorized:** this proves only that a DIAG transport is reachable; it does not prove that the modem can deliver I/Q. A separate safety-reviewed feasibility decision would still be required before any RF command.

No device-side test has been performed as part of this audit.


### Device-tree SELinux rules checked

The SM6375 common device tree's public `sepolicy/vendor/hwservice_contexts` maps Samsung radio and other Samsung HALs, but contains no explicit `vendor.qti.diaghal::Idiag` mapping. Its `system_app.te` grants selected HAL calls (audio, power, vibrator, sensors, Wi-Fi supplicant), but contains no explicit DIAG-HAL client rule. The same public device policy tree contains no `qtidiagservices_app` domain definition in the inspected paths.

- [Device hwservice_contexts](https://github.com/gta9p/android_device_samsung_sm6375-common/blob/lineage-20/sepolicy/vendor/hwservice_contexts)
- [Device system_app.te](https://github.com/gta9p/android_device_samsung_sm6375-common/blob/lineage-20/sepolicy/vendor/system_app.te)

This is additional evidence that a normal third-party app has no documented DIAG-HAL permission in the public device-tree policy. It is not proof that the compiled Samsung stock vendor policy lacks every corresponding rule; the public source tree may omit proprietary policy fragments.


### Follow-up: exact DIAG-HAL registration and factory privilege path

A closer read of the GTA9P common-vendor tree confirms that the DIAG HIDL interface is declared in VINTF as `vendor.qti.diaghal@1.0::Idiag/default` over `hwbinder`:

- [DIAG-HAL VINTF manifest](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/vintf/manifest/vendor.qti.diag.hal.service.xml)

The init file starts `/vendor/bin/diag-router` as `system:system`, under the HAL class:

- [vendor.qti.diag.rc](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/init/vendor.qti.diag.rc)

The same vendor tree's factory service runs with the dedicated `vendor_qti_diag` group and `factory_services` SELinux domain; its FFBM Wi-Fi test daemon also receives `vendor_qti_diag` group membership:

- [factorybsp_service_qcom.rc](https://github.com/bthavanish/android_vendor_samsung_gta9p-common/blob/lineage-23.2/proprietary/vendor/etc/init/factorybsp_service_qcom.rc)

This supports a more precise conclusion: a Qualcomm DIAG HAL is part of the vendor design, but the exposed route is a privileged system/factory diagnostic path, not a documented third-party Android application API. The public GTA9P source does not include an ordinary-app permission grant for it. The exact compiled stock Samsung SELinux policy is not public in the inspected source, so runtime availability to an ordinary app remains unverified.

A related Lenovo/Qualcomm-derived Android source records the QTI diagnostic app's lookup of `vendor.qti.diaghal.Idiag/default` being denied under its SELinux policy. This is corroborating evidence that the HIDL service name alone does not grant app access; it is not proof of the Samsung stock policy:
- [SELinux denial record](https://github.com/KadirJeager/googlebook-os-t870/blob/bd7465706c6af9fbaeeaf20f9a8d8338ef17f2cc/selinux/kabul.txt)

## Revised next gate

No RF/FTM commands or modem tuning are justified at this point. The remaining software-only question is narrow: whether Samsung's stock build includes a pre-authorized privileged QTI diagnostic client/service that can access the DIAG HAL. The public source manifests found the HAL library, VINTF declaration, router, and factory group, but did not find the QTI diagnostic client app or an ordinary-app grant.

If the retail firmware does not already authorize such a client, creating an ordinary APK cannot grant itself access to the privileged HIDL service. Under the user's no-root/no-bootloader/no-firmware-change constraints, that would close this software-only DIAG route. This is a source-based decision gate; it does not require the user to repeatedly capture or inspect RF.
