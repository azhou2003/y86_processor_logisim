# Y86-64 processor in Logisim

A 64-bit Y86 processor built in [Logisim-evolution 3.8.0](https://github.com/logisim-evolution/logisim-evolution/releases/tag/v3.8.0). The circuit implements a multicycle datapath: instruction fetch and alignment, register selection and writeback, ALU and condition codes, byte-addressed data memory, and program-counter updates.

**[Open the interactive demo](https://azhou2003.github.io/y86_processor_logisim/)** to inspect a full-size Logisim rendering of the circuit and step through both example programs. Follow the instruction listing, watch register values and flags change, and inspect the result in RAM.

## Run an example in Logisim

1. Open [`y86_processor.circ`](y86_processor.circ) in Logisim-evolution 3.8.0.
2. Open the `Fetch` subcircuit from the project tree. Right-click the `Instruction_Memory` ROM, choose **Load Image…**, and select an example `.mem` file. Load an image explicitly; the circuit file already contains an older program.
3. Return to `main`, choose **Simulate → Reset Simulation**, then enable **Simulate → Auto-Tick Enabled**. Increase **Auto-Tick Frequency** to speed up execution, or use **Manual Tick Full Cycle** to advance the clock manually. One instruction spans multiple clock ticks.
4. After `halt`, open the `Memory` subcircuit and right-click RAM → **Edit Contents…** to inspect the result. Addresses below are hexadecimal; each result is stored as a little-endian 64-bit word.

| Example | Object listing | ROM image | Result at halt (decimal) |
| --- | --- | --- | --- |
| 2×2 matrix addition | [`.yo`](examples/matrix_addition.yo) | [`.mem`](examples/matrix_addition.mem) | `183, 95, 24, 176` at `0x1f8` through `0x1e0`, descending by 8 |
| Selection sort | [`.yo`](examples/sorting_alg.yo) | [`.mem`](examples/sorting_alg.mem) | `1, 2, 3, 4, 5, 6, 7, 8` at `0x1f8` through `0x1c0`, descending by 8 |

## Convert a `.yo` file

The Python 3 converter writes Logisim's `v3.0 hex words addressed` format. Load the result into the instruction ROM as described above.

```sh
python3 yo2mem.py examples/matrix_addition.yo matrix_addition.mem
```

The original converter and selection-sort program came from other authors; the repository does not record their names.

## Preview the demo locally

Use Java 17 or newer, Python 3, and the `logisim-evolution-3.8.0-all.jar` from the release linked above:

```sh
sh tools/build-site.sh /path/to/logisim-evolution-3.8.0-all.jar
python3 -m http.server 8000 --directory site
```

Open <http://localhost:8000/>. The build records one snapshot at the start of each instruction using Logisim itself. GitHub Actions builds the same site on pull requests and deploys it to GitHub Pages on pushes to `main`.
