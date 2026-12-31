"""Convert Y86-64 object listings to Logisim-evolution ROM images."""

import argparse
import re
from pathlib import Path


def translate(yo, mem):
    rows = ["v3.0 hex words addressed\n"]
    with open(yo, encoding="utf-8") as source:
        for line_number, line in enumerate(source, start=1):
            address, separator, data = line.partition("|")[0].partition(":")
            address, data = address.strip(), data.strip()
            if not separator or not data:
                continue
            if not re.fullmatch(r"0x[0-9a-f]+", address, re.IGNORECASE):
                raise ValueError(f"{yo}:{line_number}: expected a hexadecimal address")
            if not re.fullmatch(r"(?:[0-9a-f]{2})+", data, re.IGNORECASE):
                raise ValueError(f"{yo}:{line_number}: expected pairs of hexadecimal digits")
            byte_words = " ".join(data[i:i + 2] for i in range(0, len(data), 2))
            rows.append(f"{address[2:]}: {byte_words}\n")

    Path(mem).write_text("".join(rows), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(
        description="Convert a Y86-64 object listing to a Logisim-evolution ROM image."
    )
    parser.add_argument("yo", help="input .yo listing")
    parser.add_argument("mem", help="output .mem image")
    args = parser.parse_args()

    try:
        translate(args.yo, args.mem)
    except (OSError, ValueError) as error:
        parser.exit(1, f"{parser.prog}: {error}\n")
    print(f"Wrote {args.mem}")


if __name__ == "__main__":
    main()
