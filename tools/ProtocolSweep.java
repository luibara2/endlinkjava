/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ArgumentParser;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.CommandNode;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemExtra;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.ItemStack;
import org.endstone.endlinkjava.protocol.latest.Java776ClientboundEncoder.Particle;
import org.endstone.endlinkjava.protocol.latest.Java776Dialog;
import org.endstone.endlinkjava.protocol.latest.Java776Packets.LoginProfile;
import org.endstone.endlinkjava.protocol.latest.Java776Text;
import org.endstone.endlinkjava.protocol.latest.JavaWireVersion;
import org.endstone.endlinkjava.transport.JavaPacketWriter;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ProtocolSweep {
    private static final Set<String> NOT_IN_PLAY = Set.of("statusResponse", "pingResponse", "loginDisconnect",
            "encryptionRequest", "keyRequest", "applyOptions", "setCompression", "loginSuccess",
            "configurationKeepAlive", "configurationDisconnect", "selectKnownPacks", "enabledFeatures",
            "configurationPluginMessage", "brandMessage", "registryData", "tags", "finishConfiguration",
            "commands", "showDialog");

    private static final List<String> LINES = new ArrayList<>();
    private static final List<String> NAMES = new ArrayList<>();
    private static int skipped;

    public static void main(String[] args) throws Exception {
        int protocol = Integer.parseInt(args[0]);
        Path output = Path.of(args[1]);
        JavaWireVersion wire = JavaWireVersion.forProtocol(protocol).orElseThrow();
        Java776ClientboundEncoder encoder = new Java776ClientboundEncoder(1 << 20);
        encoder.useWire(wire);

        JavaPacketWriter hello = new JavaPacketWriter(64);
        hello.writeVarInt(0).writeVarInt(protocol).writeString("localhost", 255).writeShort(25_565).writeVarInt(2);
        line("S", "handshake", hello.toByteArray());
        line("C", "loginSuccess", encoder.loginSuccess(new LoginProfile(new UUID(1, 2), "Sweep", List.of(), new UUID(3, 4))));
        line("S", "acknowledged", new byte[] {3});
        line("C", "finishConfiguration", encoder.finishConfiguration());
        line("S", "finished", new byte[] {3});

        Method[] methods = Java776ClientboundEncoder.class.getDeclaredMethods();
        Arrays.sort(methods, Comparator.comparing(Method::toGenericString));
        for (Method method : methods) {
            if (!Modifier.isPublic(method.getModifiers()) || method.getReturnType() != byte[].class
                    || NOT_IN_PLAY.contains(method.getName())) {
                continue;
            }
            for (int variant = 0; variant < 2; variant++) {
                try {
                    Type[] types = method.getGenericParameterTypes();
                    Object[] values = new Object[types.length];
                    for (int i = 0; i < types.length; i++) {
                        values[i] = method.getName().contains("Distance") || method.getName().contains("Radius")
                                ? (Object) 8 : sample(types[i], method.getParameters()[i].getName(), variant);
                        if (types[i] == float[].class && i != 4) {
                            values[i] = new float[] {1F, 1F, 1F};
                        }
                    }
                    line("C", method.getName() + "#" + variant, (byte[]) method.invoke(encoder, values));
                } catch (InvocationTargetException exception) {
                    skipped++;
                    System.out.println("refused " + method.getName() + "#" + variant + ": " + exception.getCause());
                }
            }
        }

        for (String particle : particles()) {
            try {
                line("C", "particle " + particle,
                        encoder.levelParticles(new Particle(particle, 1, 1F), 1, 2, 3, 0, 0, 0, 0, 1));
            } catch (IllegalArgumentException exception) {
                skipped++;
                System.out.println("refused particle " + particle + ": " + exception.getMessage());
            }
        }
        List<ItemExtra> extras = List.of(new ItemExtra.Map(3), new ItemExtra.Equippable(2, null),
                new ItemExtra.Equippable(5, "minecraft:elytra"), new ItemExtra.Glint(), new ItemExtra.Potion(4),
                new ItemExtra.WritableBook(List.of("one", "two")),
                new ItemExtra.WrittenBook("Title", "Author", 1, List.of(Java776Text.literal("page"))));
        for (ItemExtra extra : extras) {
            ItemStack stack = new ItemStack(1, 1, Java776Text.literal("name"),
                    List.of(Java776Text.literal("lore")), "minecraft:stone",
                    List.of((Java776ClientboundEncoder.ItemEnchantment) sample(
                            Java776ClientboundEncoder.ItemEnchantment.class, "enchantment", 0)), 3, extra);
            line("C", "item " + extra, encoder.containerSetSlot(0, 1, 5, stack));
        }
        int parser = 0;
        for (Method method : ArgumentParser.class.getDeclaredMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())) {
                continue;
            }
            for (int variant = 0; variant < 3; variant++) {
                Object[] values = new Object[method.getParameterCount()];
                for (int i = 0; i < values.length; i++) {
                    values[i] = method.getParameterTypes()[i] == int.class ? (Object) variant : variant == 1;
                }
                ArgumentParser made = (ArgumentParser) method.invoke(null, values);
                for (String ask : new String[] {null, Java776ClientboundEncoder.ASK_SERVER}) {
                    parser++;
                    line("C", "parser " + method.getName() + " " + variant + " " + ask,
                            encoder.commands(List.of(CommandNode.root(List.of(1)),
                                    CommandNode.argument("value", true, List.of(), made, ask))));
                }
            }
        }
        Java776Text word = Java776Text.literal("x");
        List<Java776Dialog.Input> inputs = List.of(
                new Java776Dialog.Input.Text("e0", word, "a", 16),
                new Java776Dialog.Input.Toggle("e1", word, true),
                new Java776Dialog.Input.Choice("e2", word, List.of(word, word), 1),
                new Java776Dialog.Input.Range("e3", word, 0F, 10F, 2F, 4F));
        List<Java776Dialog.Button> submit = List.of(new Java776Dialog.Button(word, word, "a:b"));
        line("C", "menu dialog", encoder.showDialog(
                Java776Dialog.multiAction(word, word, submit, submit.get(0))));
        line("C", "form dialog", encoder.showDialog(
                Java776Dialog.multiAction(word, word, inputs, submit, submit.get(0))));
        line("C", "commands", encoder.commands(List.of(CommandNode.root(List.of(1, 2)),
                CommandNode.literal("first", true, List.of()), CommandNode.alias("second", false, 1))));

        Files.write(output, LINES);
        Files.write(Path.of(output + ".names"), NAMES);
        System.out.println("wrote " + LINES.size() + " packets, " + skipped + " refused by the encoder, "
                + parser + " command arguments");
    }

    private static List<String> particles() throws Exception {
        List<String> names = new ArrayList<>();
        try (var stream = JavaWireVersion.class.getResourceAsStream("java-776-particles.txt")) {
            for (String line : new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] parts = line.trim().split("\\s+");
                for (String part : parts) {
                    String name = part.replace("minecraft:", "");
                    try {
                        if (!name.isEmpty() && !name.startsWith("#")
                                && Class.forName("org.endstone.endlinkjava.protocol.latest.Java776ParticleTypes")
                                .getMethod("byName", String.class).invoke(null, name) != null
                                && !names.contains(name)) {
                            names.add(name);
                        }
                    } catch (InvocationTargetException ignored) {
                        continue;
                    }
                }
            }
        }
        System.out.println(names.size() + " particles");
        return names;
    }

    private static Object sample(Type type, String name, int variant) throws ReflectiveOperationException {
        if (type instanceof ParameterizedType generic) {
            Type[] of = generic.getActualTypeArguments();
            if (generic.getRawType() == Map.class) {
                if (of[1] == int[].class) {
                    return Map.of("minecraft:furnace_input", new int[] {1, 2});
                }
                return Map.of(sample(of[0], name, variant), sample(of[1], name, variant));
            }
            return List.of(sample(of[0], name, variant));
        }
        Class<?> kind = (Class<?>) type;
        if (kind == int.class || kind == Integer.class) {
            return name.contains("istance") ? 8 : 1 + variant;
        }
        if (kind == long.class) {
            return 5L + variant;
        }
        if (kind == float.class) {
            return 0.5F;
        }
        if (kind == double.class) {
            return 1.5;
        }
        if (kind == byte.class) {
            return (byte) 1;
        }
        if (kind == boolean.class || kind == Boolean.class) {
            return variant == 1;
        }
        if (kind == String.class) {
            return "minecraft:stone";
        }
        if (kind == UUID.class) {
            return new UUID(7, 8);
        }
        if (kind == byte[].class) {
            return new byte[] {10, 0};
        }
        if (kind == int[].class) {
            return new int[] {1, 2};
        }
        if (kind == float[].class) {
            return new float[] {1F, 1F, 1F, 1F};
        }
        if (kind == Java776Text.class) {
            return Java776Text.literal("text").withColor("red");
        }
        if (kind == Particle.class) {
            return Particle.of("flame");
        }
        if (kind == ItemExtra.class) {
            return new ItemExtra.Glint();
        }
        if (kind.isRecord()) {
            RecordComponent[] parts = kind.getRecordComponents();
            Class<?>[] types = new Class<?>[parts.length];
            Object[] values = new Object[parts.length];
            for (int i = 0; i < parts.length; i++) {
                types[i] = parts[i].getType();
                values[i] = sample(parts[i].getGenericType(), parts[i].getName(), variant);
            }
            return kind.getDeclaredConstructor(types).newInstance(values);
        }
        throw new IllegalArgumentException("no sample for " + type);
    }

    private static void line(String side, String name, byte[] packet) {
        LINES.add(side + " " + HexFormat.of().formatHex(packet));
        NAMES.add(name);
    }
}
