# Digital Debug Probe

A custom Java component plugin for [hneemann/Digital](https://github.com/hneemann/Digital) that exposes live CPU register states, ROM/RAM memory inspection, and hardware-assisted breakpoint control over a lightweight JSON TCP interface (default port `41115`).

Designed to pair with the **DASM** custom assembler and VS Code Debug Adapter Protocol (DAP) extension, enabling full source-level debugging of custom assembly programs directly inside VS Code.

---

## Features

* **Live Register Inspection:** Captures 16-bit and 8-bit CPU registers on every clock propagation cycle and automatically derives high/low byte registers (`Al`, `Ah`, `Bl`, `Bh`).
* **Full-Speed Hardware Breakpoints:** Asserts a 1-bit `BRK` output wired to Digital's built-in `Break` component when `PC` reaches a target instruction boundary (`Step 0` / `FETCH` rising edge) or when `HALT` asserts, retaining active breakpoints across simulation restarts.
* **Heartbeat Auto-Yield:** Automatically pulses `BRK` every 5,000 propagation steps during continuous execution so idle/polling loops run indefinitely without triggering Digital's 200,000-step timeout dialog.
* **Unified ROM & Dual-Bank RAM Access:** Reads live program ROM (`0x0000`–`0x6FFF`) and dual-bank 8-bit RAM (`0x8000`–`0xFFFF`) directly from Digital's simulated memory components to power VS Code's Hex Memory Viewer, Call Stack unwinding, and Watch expressions.
* **Zero External Dependencies:** Compiles cleanly against `Digital.jar` using standard JDK 8 (`javac` + `jar`).

---

## Component Pinout

When added to a schematic (**Components → Custom CPU → Debug → DebugProbe**), the component provides the following pins:

### Inputs

| Pin Name | Width | Description |
| :--- | :---: | :--- |
| **`PC`** | 16-bit | Program Counter (address of the upcoming instruction at Step 0) |
| **`IR`** | 16-bit | Instruction Register *(holds the opcode of the previously executed instruction when paused at Step 0)* |
| **`Ax`** | 16-bit | General Purpose Register A (also exposes derived `Al` and `Ah`) |
| **`Bx`** | 16-bit | General Purpose Register B (also exposes derived `Bl` and `Bh`) |
| **`Cx`** | 16-bit | General Purpose Register C |
| **`Dx`** | 16-bit | General Purpose Register D |
| **`Ex`** | 16-bit | General Purpose Register E |
| **`Fx`** | 16-bit | General Purpose Register F |
| **`TD`** | 16-bit | Temporary / Data Register |
| **`Ix`** | 16-bit | Index Register |
| **`SP`** | 16-bit | Stack Pointer |
| **`SBP`** | 16-bit | Stack Base Pointer |
| **`SR`** | 8-bit | Status / Flags Register |
| **`FETCH`** | 1-bit | Instruction Fetch indicator (`1` during Step 0 / Fetch cycle) |
| **`HALT`** | 1-bit | Processor Halt indicator (`1` when `halt` is active; triggers `BRK` immediately) |

### Outputs

| Pin Name | Width | Description |
| :--- | :---: | :--- |
| **`BRK`** | 1-bit | High (`1`) when `PC` hits an active breakpoint, `HALT` asserts, or a heartbeat yield triggers; wire to Digital's **Break** component |

---

## Requirements

* **Java Development Kit (JDK) 8** or newer (`javac` and `jar` on `PATH`)
* **[hneemann/Digital](https://github.com/hneemann/Digital)** (`Digital.jar`)

---

## Building the JAR

`build.bat` automatically locates `Digital.jar` by checking the `DIGITAL_JAR` environment variable, system `PATH`, standard `Program Files` / `AppData` directories, and your `Documents` / `Downloads` folders—no hardcoded paths required.

1. Ensure Digital is closed (so `digital-debug-probe.jar` is not locked by `javaw.exe`).
2. Run the build script from the repository root:
   ```bat
   build.bat
   ```
   *(Optional)* If `Digital.jar` is stored in a custom drive or folder, set `DIGITAL_JAR` beforehand:
   ```bat
   set "DIGITAL_JAR=D:\Custom\Path\Digital.jar"
   build.bat
   ```

---

## Installation & Circuit Setup in Digital

1. **Load the Plugin JAR:**
   * Open **Digital** and navigate to **Edit → Settings → Advanced**.
   * Set **Java library** to your compiled `digital-debug-probe.jar`.
   * Enable **Enable remote TCP control** (default port `41114`).
   * Click **OK** and **restart Digital**.
2. **Wire the Probe in Your Top-Level Circuit:**
   * Place **Components → Custom CPU → Debug → DebugProbe** onto your main CPU schematic.
   * Connect your CPU's register buses, `FETCH`, and `HALT` signals to the corresponding input pins (using named tunnels).
   * Place a **Break** component (**Components → Simulation → Break**), ensure **Enabled** is checked, and wire `DebugProbe`'s **`BRK`** output to it.
   * Confirm your instruction ROM has **Is Program Memory** checked and your circuit uses a single top-level **Clock** component (with *Start real-time clock* unchecked).

---

## TCP JSON Protocol (Port `41115`)

When a simulation starts in Digital, `ProbeTcpServer` listens on `127.0.0.1:41115` for newline-terminated JSON commands:

| Command | Request Payload | Response |
| :--- | :--- | :--- |
| **Get Registers** | `{"cmd":"getRegisters"}` | `{"PC":32,"IR":18446,"Ax":0,...,"AUTO_YIELD":0}` |
| **Set Breakpoints** | `{"cmd":"setBreakpoints","addrs":[512,544]}` | `{"ok":true}` |
| **Skip Break / Clear Yield** | `{"cmd":"skipBreak","addr":512}` | `{"ok":true}` |
| **Reset Probe State** | `{"cmd":"reset"}` | `{"ok":true}` |
| **Get Memory Layout** | `{"cmd":"getMemoryLayout"}` | `{"base":32768,"size":32768}` |
| **Read Memory** | `{"cmd":"readMem","offset":37120,"length":32}` | `[52,0,...]` (byte array) |

---

## Project Structure

```text
digital-debug-probe/
├── src/com/customcpu/debug/
│   ├── DebugProbe.java        # Digital Element implementation, breakpoint & yield evaluator, ROM/RAM reader
│   ├── DebugProbeSource.java  # Registers component & custom shape in Digital
│   └── ProbeTcpServer.java    # Singleton JSON TCP server on port 41115
├── MANIFEST.MF                # JAR entry manifest specifying DebugProbeSource
├── build.bat                  # Zero-config Windows JDK 8 compile & package script
└── README.md
```

---

## License

This project is open-source software licensed under the [MIT License](license.md).
