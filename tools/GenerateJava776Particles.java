/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GenerateJava776Particles {
    private static final String SERVER_JAR_SHA1 = "823e2250d24b3ddac457a60c92a6a941943fcd6a";
    private static final String CLASS = "net.minecraft.core.particles.ParticleTypes";
    private static final Pattern NAME = Pattern.compile("ldc\\S*\\s+#\\d+\\s+// String ([a-z0-9_]+)$");
    private static final Pattern REGISTER = Pattern.compile("// Method register:\\(Ljava/lang/String;Z(.*)\\)");

    private GenerateJava776Particles() {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 0; index + 1 < arguments.length; index += 2) {
            options.put(arguments[index], arguments[index + 1]);
        }
        Path serverJar = Path.of(options.get("--server-jar"));
        Path output = Path.of(options.get("--output"));
        String digest = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(serverJar)));
        if (!digest.equals(SERVER_JAR_SHA1) && !"true".equals(options.get("--allow-inner-jar"))) {
            throw new IllegalStateException("unexpected server jar " + digest);
        }
        Path javap = Path.of(System.getProperty("java.home"), "bin", "javap");
        Process process = new ProcessBuilder(javap.toString(), "-c", "-p", "-cp", serverJar.toString(), CLASS)
                .redirectErrorStream(true)
                .start();
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean initialiser = false;
            String name = null;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("  static {}")) {
                    initialiser = true;
                    continue;
                }
                if (!initialiser) {
                    continue;
                }
                Matcher named = NAME.matcher(line);
                if (named.find()) {
                    name = named.group(1);
                    continue;
                }
                Matcher registered = REGISTER.matcher(line);
                if (registered.find() && name != null) {
                    lines.add(name + (registered.group(1).isEmpty() ? " simple" : " options"));
                    name = null;
                }
            }
        }
        if (process.waitFor() != 0 || lines.isEmpty()) {
            throw new IllegalStateException("javap found no particle types");
        }
        StringBuilder text = new StringBuilder();
        text.append("# EndlinkJava Java particle types. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Particles.java\n");
        text.append("# One particle type per line in protocol id order.\n");
        for (String line : lines) {
            text.append(line).append('\n');
        }
        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        Files.write(output, bytes);
        System.out.println("wrote " + output + " with " + lines.size() + " types");
        System.out.println("sha256 " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
    }
}
