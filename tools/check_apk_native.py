#!/usr/bin/env python3
"""Verify the two required native libraries in an actual APK, without running Android."""
import struct
import sys
import zipfile

EXPECTED = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40)}

def verify_elf(data, expected):
    if data[:4] != b"\x7fELF" or len(data)<64 or data[5]!=1:
        raise ValueError("not a supported little-endian ELF")
    cls = data[4]
    machine = struct.unpack_from("<H", data, 18)[0]
    if (cls, machine) != expected:
        raise ValueError("wrong ABI")
    if cls == 2:
        off = struct.unpack_from("<Q", data, 32)[0]
        size, count = struct.unpack_from("<HH", data, 54)
        fmt = "<IIQQQQQQ"
    else:
        off = struct.unpack_from("<I", data, 28)[0]
        size, count = struct.unpack_from("<HH", data, 42)
        fmt = "<IIIIIIII"
    if size < struct.calcsize(fmt) or not count or off+size*count>len(data):
        raise ValueError("invalid programme header table")
    loads = 0
    for i in range(count):
        fields = struct.unpack_from(fmt, data, off+i*size)
        if fields[0] != 1:
            continue
        loads += 1
        file_offset, address = (fields[2], fields[3]) if cls==2 else (fields[1], fields[2])
        alignment = fields[7]
        if alignment < 16384 or (file_offset-address)%16384:
            raise ValueError("PT_LOAD not aligned for 16 KB pages")
    if not loads:
        raise ValueError("no loadable segments")

def main(path):
    with zipfile.ZipFile(path) as apk:
        for abi, expected in EXPECTED.items():
            name = f"lib/{abi}/libkinolite_core.so"
            if apk.namelist().count(name) != 1:
                raise ValueError(f"{name}: missing or duplicate")
            verify_elf(apk.read(name), expected)
            print(f"{abi}: ELF ABI and 16 KB segment alignment PASS")

if __name__ == "__main__":
    if len(sys.argv)!=2:
        sys.exit("Usage: check_apk_native.py <apk>")
    main(sys.argv[1])
