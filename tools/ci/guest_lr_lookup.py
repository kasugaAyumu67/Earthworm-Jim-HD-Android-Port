#!/usr/bin/env python3
"""Map guest return addresses (lr values from bogus-calls.txt or last-fault.txt) to the generated function that contains them.

Usage: guest_lr_lookup.py <generated-dir> <addr> [<addr> ...]     (addresses like 0x82D960F4 or 82D960F4)

Each generated function is DEFINE_REX_FUNC(sub_XXXXXXXX); the one containing an address is the function with the
greatest start <= address. Prints the function, its start, and the offset. Reads only the function names, so it
does not need the game files. Prints nothing private: the output is addresses and function names.
"""
import bisect
import glob
import os
import re
import sys


def load_starts(gen_dir):
    starts = set()
    pattern = re.compile(r"DEFINE_REX_FUNC\(sub_([0-9A-Fa-f]{8})\)")
    for path in glob.glob(os.path.join(gen_dir, "**", "*.cpp"), recursive=True):
        with open(path, errors="replace") as f:
            for line in f:
                m = pattern.match(line)
                if m:
                    starts.add(int(m.group(1), 16))
    return sorted(starts)


def main(argv):
    if len(argv) < 3:
        print(__doc__.strip())
        return 2
    gen_dir = argv[1]
    starts = load_starts(gen_dir)
    if not starts:
        print(f"no DEFINE_REX_FUNC found under {gen_dir}", file=sys.stderr)
        return 1
    for raw in argv[2:]:
        addr = int(raw, 16)
        i = bisect.bisect_right(starts, addr) - 1
        if i < 0:
            print(f"0x{addr:08X}: before the first generated function")
            continue
        start = starts[i]
        print(f"0x{addr:08X}: sub_{start:08X}+0x{addr - start:X}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
