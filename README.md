# Digital Debug Probe

A custom Java component plugin for [hneemann/Digital](https://github.com) that exposes live CPU register states, RAM inspection, and hardware-assisted breakpoint control over a lightweight JSON TCP interface (default port `41115`).

Designed to pair with the **DASM** custom assembler [dclindner/Assembler](https://github.com) and VS Code Debug Adapter Protocol (DAP) extension, enabling full source-level debugging of custom assembly programs directly inside VS Code.

---

## Features

* **Live Register Inspection:** Captures 16-bit and 8-bit CPU registers on every clock propagation cycle and automatically derives high/low byte registers (`Al`, `Ah`, `Bl`, `Bh`).
* **Full-Speed Hardware Breakpoints:** Asserts a 1-bit `BRK` output wired to Digital's built-in `Break` component when `PC` reaches a target instruction boundary, halting full-speed simulation without TCP polling overhead.
* **Direct RAM Access:** Reads arbitrary address ranges directly from Digital's simulated `RAM` components to populate VS Code's Hex Memory Viewer.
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
| **`BRK`** | 1-bit | High (`1`) when `PC` hits an active breakpoint; wire to Digital's **Break** component |

---

## Requirements

* **Java Development Kit (JDK) 8** or newer (`javac` and `jar` on `PATH`)
* **[hneemann/Digital](https://github.com)** (`Digital.jar`)

---

## Building the JAR

1. Open `build.bat` and update `DIGITAL_JAR` to point to your local `Digital.jar` path:
   ```bat
   set DIGITAL_JAR=C:\Path\To\Your\Digital\Digital.jar
   ```
2. Ensure Digital is closed (so `digital-debug-probe.jar` is not locked by `javaw.exe`).
3. Run the build script from the repository root:
   ```bat
   build.bat
   ```
   This compiles the sources and packages `digital-debug-probe.jar`.

---

## Installation & Circuit Setup in Digital

1. **Load the Plugin JAR:**
   * Open **Digital** and navigate to **Edit → Settings → Advanced**.
   * Set **Java library** to your compiled `digital-debug-probe.jar`.
   * Enable **Enable remote TCP control** (default port `41114`).
   * Click **OK** and **restart Digital**.
2. **Wire the Probe in Your Top-Level Circuit:**
   * Place **Components → Custom CPU → Debug → DebugProbe** onto your main CPU schematic.
   * Connect your CPU's register buses and `FETCH` signal to the corresponding input pins (using named tunnels).
   * Place a **Break** component (**Components → Simulation → Break**), ensure **Enabled** is checked, and wire `DebugProbe`'s **`BRK`** output to it.
   * Confirm your instruction ROM has **Is Program Memory** checked and your circuit uses a single top-level **Clock** component (with *Start real-time clock* unchecked).

---

## TCP JSON Protocol (Port `41115`)

When a simulation starts in Digital, `ProbeTcpServer` listens on `127.0.0.1:41115` for newline-terminated JSON commands:

| Command | Request Payload | Response |
| :--- | :--- | :--- |
| **Get Registers** | `{"cmd":"getRegisters"}` | `{"PC":32,"Ax":0,"Al":0,"Ah":0,...}` |
| **Set Breakpoints** | `{"cmd":"setBreakpoints","addrs":[512,544]}` | `{"ok":true}` |
| **Skip Breakpoint** | `{"cmd":"skipBreak","addr":512}` | `{"ok":true}` |
| **Read Memory** | `{"cmd":"readMem","offset":37088,"length":32}` | `[0,52,...]` (byte array) |

---

## Project Structure

```text
digital-debug-probe/
├── src/com/customcpu/debug/
│   ├── DebugProbe.java        # Digital Element implementation & breakpoint evaluator
│   ├── DebugProbeSource.java  # Registers component & custom shape in Digital
│   └── ProbeTcpServer.java    # JSON TCP server on port 41115
├── MANIFEST.MF                # JAR entry manifest specifying DebugProbeSource
├── build.bat                  # Windows JDK 8 compile & package script
└── README.md
```

---

## License

MIT License
