"""Writes USB descriptor files that make an Android 4.0.4 emulator believe a device was plugged in.

usage: python fake_usb.py OUTPUT_FOLDER

UsbHostManager reads a device's descriptors from /dev/bus/usb/BBB/DDD, so a link to one of
these files triggers the real permission dialogs, defaults and app launch. No data can be
transferred, so sessions opened this way always fail. See README.
"""
import struct
import sys


def device(vendor, product):
    return bytes([18, 1, 0, 2, 0, 0, 0, 64]) + struct.pack("<HHH", vendor, product, 0x0400) + bytes([0, 0, 0, 1])


def configuration(usb_class, subclass, protocol, endpoints):
    body = bytes([9, 4, 0, 0, len(endpoints), usb_class, subclass, protocol, 0])
    for address in endpoints:
        body += bytes([7, 5, address, 2, 0, 2, 0])
    return bytes([9, 2]) + struct.pack("<H", 9 + len(body)) + bytes([1, 1, 0, 0xC0, 250]) + body


DEVICES = {
    "phone.bin": device(0x04E8, 0x6860) + configuration(6, 1, 1, [0x81, 0x01, 0x82]),  # Samsung, file transfer
    "aoap.bin": device(0x18D1, 0x2D00) + configuration(255, 255, 0, [0x81, 0x01]),  # the same phone as an accessory
    "stick.bin": device(0x0781, 0x5567) + configuration(8, 6, 80, [0x81, 0x02]),  # memory stick
}

for name, data in DEVICES.items():
    with open(sys.argv[1] + "/" + name, "wb") as file:
        file.write(data)
