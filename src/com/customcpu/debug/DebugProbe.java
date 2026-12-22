package com.customcpu.debug;

import de.neemann.digital.core.Model;
import de.neemann.digital.core.Node;
import de.neemann.digital.core.NodeException;
import de.neemann.digital.core.ObservableValue;
import de.neemann.digital.core.ObservableValues;
import de.neemann.digital.core.element.Element;
import de.neemann.digital.core.element.ElementAttributes;
import de.neemann.digital.core.element.ElementTypeDescription;
import de.neemann.digital.core.element.Keys;
import de.neemann.digital.core.memory.DataField;
import de.neemann.digital.core.memory.RAMInterface;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static de.neemann.digital.core.element.PinInfo.input;

/**
 * DebugProbe
 * 
 * Provides a probe component for inclusion into a Digital project in support
 * of debugging DASM projects.  Supports a custom CPU architecture.
 * 
 * Copyright: 2026 
 */
public class DebugProbe extends Node implements Element {

    public static final ElementTypeDescription DESCRIPTION =
            new ElementTypeDescription(DebugProbe.class,
                    input("PC"),
                    input("IR"),
                    input("Ax"),
                    input("Bx"),
                    input("Cx"),
                    input("Dx"),
                    input("Ex"),
                    input("Fx"),
                    input("TD"),
                    input("Ix"),
                    input("SP"),
                    input("SBP"),
                    input("SR"),
                    input("FETCH"),
                    input("HALT")
            )
            .addAttribute(Keys.ROTATE)
            .addAttribute(Keys.LABEL);

    private ObservableValue pcIn;
    private ObservableValue irIn;
    private ObservableValue axIn;
    private ObservableValue bxIn;
    private ObservableValue cxIn;
    private ObservableValue dxIn;
    private ObservableValue exIn;
    private ObservableValue fxIn;
    private ObservableValue tdIn;
    private ObservableValue ixIn;
    private ObservableValue spIn;
    private ObservableValue sbpIn;
    private ObservableValue srIn;
    private ObservableValue fetchIn;
    private ObservableValue haltIn;
    private final ObservableValue brkOut;
    private final Map<String, Long> registers = new ConcurrentHashMap<>();
    private Model model;
    private boolean prevFetch = false;
    private volatile long skipBreakAddr = -1L;

    private static volatile DebugProbe activeProbe;
    private static ProbeTcpServer tcpServer;
    private static final Set<Long> breakpoints = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private int cyclesSinceBreak = 0;
    private volatile boolean autoYielded = false;
    private volatile boolean clearYieldRequested = false;

    public DebugProbe(ElementAttributes attr) {
        this.brkOut = new ObservableValue("BRK", 1).setDescription("Triggers Digital BRK on breakpoint hit");
    }

    @Override
    public void setInputs(ObservableValues inputs) throws NodeException {
        pcIn    = inputs.get(0).checkBits(16, this, 0).addObserverToValue(this);
        irIn    = inputs.get(1).checkBits(16, this, 1).addObserverToValue(this);
        axIn    = inputs.get(2).checkBits(16, this, 2).addObserverToValue(this);
        bxIn    = inputs.get(3).checkBits(16, this, 3).addObserverToValue(this);
        cxIn    = inputs.get(4).checkBits(16, this, 4).addObserverToValue(this);
        dxIn    = inputs.get(5).checkBits(16, this, 5).addObserverToValue(this);
        exIn    = inputs.get(6).checkBits(16, this, 6).addObserverToValue(this);
        fxIn    = inputs.get(7).checkBits(16, this, 7).addObserverToValue(this);
        tdIn    = inputs.get(8).checkBits(16, this, 8).addObserverToValue(this);
        ixIn    = inputs.get(9).checkBits(16, this, 9).addObserverToValue(this);
        spIn    = inputs.get(10).checkBits(16, this, 10).addObserverToValue(this);
        sbpIn   = inputs.get(11).checkBits(16, this, 11).addObserverToValue(this);
        srIn    = inputs.get(12).checkBits(7, this, 12).addObserverToValue(this);
        fetchIn = inputs.get(13).checkBits(1, this, 13).addObserverToValue(this);
        haltIn = inputs.get(14).checkBits(1, this, 14).addObserverToValue(this);
    }

    @Override
    public ObservableValues getOutputs() {
        return new ObservableValues(brkOut);
    }

    @Override
    public void init(Model model) throws NodeException {
        this.model = model;
        resetState();

        // Point the singleton TCP server to this new simulation's DebugProbe instance
        activeProbe = this;

        if (tcpServer == null) {
            tcpServer = new ProbeTcpServer(41115);
            tcpServer.start();
        }
    }

    public static DebugProbe getActiveProbe() {
        return activeProbe;
    }

    public void resetState() {
        this.registers.clear();
        this.skipBreakAddr = -1L;
        this.prevFetch = false;
        this.cyclesSinceBreak = 0;
        this.autoYielded = false;
        this.clearYieldRequested = true;
    }

    @Override
    public void readInputs() throws NodeException {
        long pc    = pcIn.getValue() & 0xFFFFL;
        long ir    = irIn.getValue() & 0xFFFFL;
        long ax    = axIn.getValue() & 0xFFFFL;
        long bx    = bxIn.getValue() & 0xFFFFL;
        long cx    = cxIn.getValue() & 0xFFFFL;
        long dx    = dxIn.getValue() & 0xFFFFL;
        long ex    = exIn.getValue() & 0xFFFFL;
        long fx    = fxIn.getValue() & 0xFFFFL;
        long td    = tdIn.getValue() & 0xFFFFL;
        long ix    = ixIn.getValue() & 0xFFFFL;
        long sp    = spIn.getValue() & 0xFFFFL;
        long sbp   = sbpIn.getValue() & 0xFFFFL;
        long sr    = srIn.getValue() & 0x7FL;
        long fetch = fetchIn.getValue() & 0x1L;
        long halt = haltIn.getValue() & 0x1L;

        registers.put("PC", pc);
        registers.put("IR", ir);
        registers.put("Ax", ax);
        registers.put("Al", ax & 0xFFL);
        registers.put("Ah", (ax >> 8) & 0xFFL);
        registers.put("Bx", bx);
        registers.put("Bl", bx & 0xFFL);
        registers.put("Bh", (bx >> 8) & 0xFFL);
        registers.put("Cx", cx);
        registers.put("Dx", dx);
        registers.put("Ex", ex);
        registers.put("Fx", fx);
        registers.put("TD", td);
        registers.put("Ix", ix);
        registers.put("SP", sp);
        registers.put("SBP", sbp);
        registers.put("SR", sr);
        registers.put("FETCH", fetch);
        registers.put("HALT", halt);

        boolean enteredStepZero = (!prevFetch && fetch == 1L);
        prevFetch = (fetch == 1L);

        if (skipBreakAddr != -1L && pc != skipBreakAddr) {
            skipBreakAddr = -1L;
        }
        
        boolean bpHit   = enteredStepZero && (pc != skipBreakAddr) && breakpoints.contains(pc);
        boolean haltHit = (halt == 1L);

        if (clearYieldRequested) {
            autoYielded = false;
            cyclesSinceBreak = 0;
            clearYieldRequested = false;
        }

        if (bpHit || haltHit) {
            cyclesSinceBreak = 0;
            autoYielded = false;
        } else if (!autoYielded) {
            cyclesSinceBreak++;
            if (cyclesSinceBreak >= 5000) {
                cyclesSinceBreak = 0;
                autoYielded = true;
            }
        }

        registers.put("AUTO_YIELD", autoYielded ? 1L : 0L);
        brkOut.setValue((bpHit || haltHit || autoYielded) ? 1L : 0L);
    }

    @Override
    public void writeOutputs() throws NodeException {
    }

    public void cleanup() {
        if (tcpServer != null) {
            tcpServer.stopServer();
        }
    }

    public Map<String, Long> getRegisterSnapshot() {
        Map<String, Long> ordered = new LinkedHashMap<>();
        String[] keys = {"PC", "IR", "Ax", "Al", "Ah", "Bx", "Bl", "Bh", "Cx", "Dx", "Ex", "Fx", "TD", "Ix", "SP", "SBP", "SR", "FETCH", "HALT", "AUTO_YIELD"};
        
        for (String k : keys) {
            ordered.put(k, registers.getOrDefault(k, 0L));
        }

        return ordered;
    }

    public void setBreakpoints(List<Long> addrs) {
        breakpoints.clear();

        if (addrs != null) {
            breakpoints.addAll(addrs);
        }
    }

    public void setSkipBreakAddress(long addr) {
        this.skipBreakAddr = addr;
        this.cyclesSinceBreak = 0;
        this.clearYieldRequested = true;
    }

    private List<RAMInterface> getMainRamBanks() {
        List<RAMInterface> rams = new java.util.ArrayList<>();
        if (model == null) {
            return rams;
        }
        for (Node n : model.getNodes()) {
            if (n instanceof RAMInterface) {
                RAMInterface r = (RAMInterface) n;
                if (r.getMemory().getData().length >= 1024) {
                    rams.add(r);
                }
            }
        }
        return rams;
    }

    public String getMemoryLayoutJson() {
        List<RAMInterface> rams = getMainRamBanks();
        if (rams.isEmpty()) {
            return "{\"base\":0,\"size\":0}";
        }
        int bankWords = rams.get(0).getMemory().getData().length;
        int totalBankBytes = bankWords * (rams.size() >= 2 ? 2 : 1);
        int ramSize = Math.min(0x10000, totalBankBytes);
        int ramBase = (ramSize < 0x10000) ? (0x10000 - ramSize) : 0x0000;
        return String.format("{\"base\":%d,\"size\":%d}", ramBase, ramSize);
    }

    public byte[] readMemory(int offset, int length) {
        if (model == null || length <= 0 || offset > 0xFFFF) {
            return new byte[0];
        }

        int effectiveEnd = Math.min(0xFFFF, offset + length - 1);
        int actualLen = effectiveEnd - offset + 1;
        if (actualLen <= 0) {
            return new byte[0];
        }

        DataField romMem = findProgramRom();
        List<RAMInterface> rams = getMainRamBanks();
        DataField evenRam = rams.size() >= 2 ? rams.get(1).getMemory() : (rams.isEmpty() ? null : rams.get(0).getMemory());
        DataField oddRam  = rams.isEmpty() ? null : rams.get(0).getMemory();

        byte[] result = new byte[actualLen];
        for (int i = 0; i < actualLen; i++) {
            int cpuAddr = offset + i;

            if (cpuAddr <= 0x6FFF && romMem != null) {
                // ROM space (0x0000 - 0x6FFF): 16-bit word addressed (cpuAddr >> 1), little-endian
                int wordIdx = cpuAddr >> 1;
                if (wordIdx >= 0 && wordIdx < romMem.getData().length) {
                    long word = romMem.getDataWord(wordIdx) & 0xFFFFL;
                    result[i] = (byte) ((cpuAddr & 1) == 0 ? (word & 0xFFL) : ((word >> 8) & 0xFFL));
                }
            } else if (cpuAddr >= 0x8000 && evenRam != null && oddRam != null) {
                // RAM space (0x8000 - 0xFFFF): dual 8-bit banks addressed by cpuAddr >> 1
                int bankIdx = cpuAddr >> 1;
                if (bankIdx >= 0 && bankIdx < evenRam.getData().length) {
                    if (rams.size() >= 2) {
                        result[i] = (byte) (((cpuAddr & 1) == 0
                                ? evenRam.getDataWord(bankIdx)
                                : oddRam.getDataWord(bankIdx)) & 0xFFL);
                    } else {
                        result[i] = (byte) (evenRam.getDataWord(bankIdx) & 0xFFL);
                    }
                }
            }
            // 0x7000 - 0x7FFF (I/O) returns 0x00 bytes so scrolling across 0x0000..0xFFFF is seamless
        }
        return result;
    }

    public String inspectRamNodes() {
        if (model == null) return "model=null";
        StringBuilder sb = new StringBuilder();
        int idx = 0;
        for (Node n : model.getNodes()) {
            if (n instanceof RAMInterface) {
                RAMInterface r = (RAMInterface) n;
                long[] data = r.getMemory().getData();
                int firstNonZeroIdx = -1;
                long firstNonZeroVal = 0;
                for (int i = 0; i < data.length; i++) {
                    if (data[i] != 0) {
                        firstNonZeroIdx = i;
                        firstNonZeroVal = data[i];
                        break;
                    }
                }
                sb.append(String.format("RAM[%d]: class=%s, len=%d, firstNonZero=@0x%x=0x%x; ",
                        idx, n.getClass().getSimpleName(), data.length, firstNonZeroIdx, firstNonZeroVal));
                idx++;
            }
        }
        return sb.length() == 0 ? "No RAMInterface nodes found" : sb.toString();
    }
    
    private DataField findProgramRom() {
        if (model == null) return null;
        for (Node n : model.getNodes()) {
            if (n instanceof RAMInterface) continue;

            Class<?> cls = n.getClass();
            while (cls != null && cls != Object.class) {
                // 1. Check fields (e.g., ROM.data)
                for (java.lang.reflect.Field f : cls.getDeclaredFields()) {
                    if (DataField.class.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            DataField df = (DataField) f.get(n);
                            if (df != null && df.getData().length >= 1024) {
                                return df;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
                // 2. Check methods
                for (java.lang.reflect.Method m : cls.getDeclaredMethods()) {
                    if (m.getParameterCount() == 0 && DataField.class.isAssignableFrom(m.getReturnType())) {
                        try {
                            m.setAccessible(true);
                            DataField df = (DataField) m.invoke(n);
                            if (df != null && df.getData().length >= 1024) {
                                return df;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
                cls = cls.getSuperclass();
            }
        }
        return null;
    }
}
