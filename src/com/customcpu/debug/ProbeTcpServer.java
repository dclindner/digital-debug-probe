package com.customcpu.debug;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ProbeTcpServer extends Thread {

    private final int port;
    private volatile boolean running = true;
    private ServerSocket serverSocket;

    public ProbeTcpServer(int port) {
        super("Digital-DebugProbe-TCP");
        this.port = port;
        setDaemon(true);
    }

    @Override
    public void run() {
        try {
            serverSocket = new ServerSocket(port);
            while (running) {
                Socket client = serverSocket.accept();
                handleClient(client);
            }
        } catch (Exception ignored) {
        }
    }

    private void handleClient(Socket client) {
        DebugProbe probe = DebugProbe.getActiveProbe();

        if (probe == null) return;

        try (Socket s = client;
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            String line = in.readLine();

            if (line == null) return;

            String cmd = extractString(line, "cmd");

            if ("getRegisters".equals(cmd)) {
                out.println(buildRegistersJson(probe.getRegisterSnapshot()));
            } else if ("setBreakpoints".equals(cmd)) {
                probe.setBreakpoints(extractLongArray(line, "addrs"));
                out.println("{\"ok\":true}");
            } else if ("skipBreak".equals(cmd)) {
                long addr = extractLong(line, "addr", -1L);
                probe.setSkipBreakAddress(addr);
                out.println("{\"ok\":true}");
            } else if ("readMem".equals(cmd)) {
                int offset = (int) extractLong(line, "offset", 0L);
                int length = (int) extractLong(line, "length", 0L);
                byte[] bytes = probe.readMemory(offset, length);
                out.println(buildByteArrayJson(bytes));
            } else if ("inspectRam".equals(cmd)) {
                out.println("{\"info\":\"" + probe.inspectRamNodes() + "\"}");
            } else if ("getMemoryLayout".equals(cmd)) {
                out.println(probe.getMemoryLayoutJson());
            } else if ("reset".equals(cmd)) {
                probe.resetState();
                out.println("{\"ok\":true}");
            } else {
                out.println("{\"error\":\"unknown command\"}");
            }

        } catch (Exception ignored) {
        }
    }

    public void stopServer() {
        running = false;
        
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
    }

    private static String extractString(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);

        return m.find() ? m.group(1) : "";
    }

    private static long extractLong(String json, String key, long def) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(json);

        return m.find() ? Long.parseLong(m.group(1)) : def;
    }

    private static List<Long> extractLongArray(String json, String key) {
        List<Long> list = new ArrayList<>();
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);

        if (m.find()) {
            String inside = m.group(1).trim();
            if (!inside.isEmpty()) {
                for (String part : inside.split(",")) {
                    list.add(Long.parseLong(part.trim()));
                }
            }
        }

        return list;
    }

    private static String buildRegistersJson(Map<String, Long> regs) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;

        for (Map.Entry<String, Long> e : regs.entrySet()) {
            if (!first) sb.append(",");
            sb.append("\"").append(e.getKey()).append("\":").append(e.getValue());
            first = false;
        }

        sb.append("}");

        return sb.toString();
    }

    private static String buildByteArrayJson(byte[] bytes) {
        StringBuilder sb = new StringBuilder("[");

        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(bytes[i] & 0xFF);
        }

        sb.append("]");

        return sb.toString();
    }
}
