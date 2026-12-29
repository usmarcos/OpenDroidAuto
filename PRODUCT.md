# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Drivers and installers using legacy Android ARM32 multimedia head units, primarily Honda Connect units and compatible generic devices.

## Product Purpose

OpenDroidAuto turns a legacy head unit into an Android Auto receiver through USB AOAP or a phone hotspot. Success is a connection that opens by itself when the phone is plugged in and recovers without the driver touching the screen.

## Positioning

Unlike a generic Android Auto client, the product preserves support for Android 4.x Honda hardware while safely falling back when Honda/Fujitsu system services are unavailable.

## Operating Context

The interface is used in a landscape car display, often at 800x480, while the vehicle is stationary or being driven. A saved phone hotspot may be used for wireless Android Auto.

## Capabilities and Constraints

- Keep Android 4.x, `armeabi-v7a`, target SDK 15, and NDK 17.2 compatibility.
- Android Auto opens by itself once the phone is prepared; the driver can turn that off. After the driver exits, it stays closed until the cable is unplugged. Three quick failures in a row stop the automatic retries.
- Android 4.0 grants USB access permanently only through the `USB_DEVICE_ATTACHED` filter and its own dialog. The app never opens a second permission dialog by itself, because confirming it can erase the stored default.
- Every native session is opened and torn down on a single thread. USB is closed only after all transfers finished, and is never reset while the phone is being unplugged.
- USB preparation runs asynchronously with bounded retries and an AOAP re-enumeration watchdog; it must never block the Android 4.x UI thread.
- Release APKs use one stable certificate so updates preserve package identity and the Android USB default association.
- Start in the day theme and persist the driver-selected day or night appearance across restarts.
- The interface language is chosen in the app and kept. Automatic means Brazilian Portuguese for Portuguese systems and for head units set to South America, and English elsewhere.
- Wi-Fi uses a hotspot already saved by the Android system; Wi-Fi Direct and in-app password provisioning are out of scope.
- Honda integration stays available when compatible and must not crash generic devices.

## Brand Commitments

OpenDroidAuto remains recognisable as an automotive utility: concise, high-contrast, calm, and legible at a glance.

## Evidence on Hand

The app ships a legacy logo and current connection assets in `app/src/main/res/drawable/`. Hardware-specific behavior requires validation on an actual head unit and phone.

## Product Principles

- Connect first; ask only when the operating system requires it.
- Make connection state and recovery obvious without distracting the driver.
- Preserve the working Honda path while degrading safely elsewhere.
- Lifecycle changes must pass the fake-phone session test on the Android 4.0.4 emulator before they reach a car.
- Prefer bounded retries and clear recovery over hidden loops.

## Accessibility & Inclusion

Use landscape-friendly high contrast, readable type, and at least 48dp touch targets for actions available while parked.
