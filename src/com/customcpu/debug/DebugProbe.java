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

public class DebugProbe extends Node implements Element {

    public static final ElementTypeDescription DESCRIPTION =
            new ElementTypeDescription(DebugProbe.class,
                    input("PC"),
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
                    input("FETCH")
            )
            .addAttribute(Keys.ROTATE)
            .addAttribute(Keys.LABEL);

    private ObservableValue pcIn;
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
    private final ObservableValue brkOut;
    private final Map<String, Long> registers = new ConcurrentHashMap<>();
    private final Set<Long> breakpoints = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private volatile long skipBreakAddr = -1L;
    private Model model;
    private ProbeTcpServer tcpServer;
    private boolean prevFetch = false;

    public DebugProbe(ElementAttributes attr) {
        this.brkOut = new ObservableValue("BRK", 1).setDescription("Triggers Digital BRK on breakpoint hit");
    }

    @Override
    public void setInputs(ObservableValues inputs) throws NodeException {
        pcIn    = inputs.get(0).checkBits(16, this, 0).addObserverToValue(this);
        axIn    = inputs.get(1).checkBits(16, this, 1).addObserverToValue(this);
        bxIn    = inputs.get(2).checkBits(16, this, 2).addObserverToValue(this);
        cxIn    = inputs.get(3).checkBits(16, this, 3).addObserverToValue(this);
        dxIn    = inputs.get(4).checkBits(16, this, 4).addObserverToValue(this);
        exIn    = inputs.get(5).checkBits(16, this, 5).addObserverToValue(this);
        fxIn    = inputs.get(6).checkBits(16, this, 6).addObserverToValue(this);
        tdIn    = inputs.get(7).checkBits(16, this, 7).addObserverToValue(this);
        ixIn    = inputs.get(8).checkBits(16, this, 8).addObserverToValue(this);
        spIn    = inputs.get(9).checkBits(16, this, 9).addObserverToValue(this);
        sbpIn   = inputs.get(10).checkBits(16, this, 10).addObserverToValue(this);
        srIn    = inputs.get(11).checkBits(7, this, 11).addObserverToValue(this);
        fetchIn = inputs.get(12).checkBits(1, this, 12).addObserverToValue(this);
    }

    @Override
    public ObservableValues getOutputs() {
        return new ObservableValues(brkOut);
    }

    @Override
    public void init(Model model) throws NodeException {
        this.model = model;
        this.tcpServer = new ProbeTcpServer(this, 41115);
        this.tcpServer.start();
    }

    @Override
    public void readInputs() throws NodeException {
        long pc    = pcIn.getValue() & 0xFFFFL;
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

        registers.put("PC", pc);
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

        boolean enteredStepZero = (!prevFetch && fetch == 1L);
        prevFetch = (fetch == 1L);

        if (skipBreakAddr != -1L && pc != skipBreakAddr) {
            skipBreakAddr = -1L;
        }

        boolean bpHit = enteredStepZero && (pc != skipBreakAddr) && breakpoints.contains(pc);
        brkOut.setValue(bpHit ? 1L : 0L);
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
        String[] keys = {"PC", "Ax", "Al", "Ah", "Bx", "Bl", "Bh", "Cx", "Dx", "Ex", "Fx", "TD", "Ix", "SP", "SBP", "SR", "FETCH"};
        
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
    }

    public byte[] readMemory(int offset, int length) {
        if (model == null || length <= 0) {
            return new byte[0];
        }

        RAMInterface targetRam = null;

        for (Node n : model.getNodes()) {
            if (n instanceof RAMInterface) {
                targetRam = (RAMInterface) n;
                break;
            }
        }

        if (targetRam == null) {
            return new byte[0];
        }

        DataField memory = targetRam.getMemory();
        int maxSize = memory.getData().length;
        byte[] result = new byte[length];

        for (int i = 0; i < length; i++) {
            int addr = offset + i;
            if (addr >= 0 && addr < maxSize) {
                result[i] = (byte) (memory.getDataWord(addr) & 0xFF);
            }
        }

        return result;
    }

}
