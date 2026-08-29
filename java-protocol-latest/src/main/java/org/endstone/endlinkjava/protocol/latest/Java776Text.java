/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A Java text component, as much of one as translated chat needs.
 *
 * <p>Java 776 carries chat as an NBT component, not as a string. A plain string still renders, which
 * is why it was enough to begin with, but it renders <em>literally</em>: the section-sign colour
 * codes the other edition uses come out as {@code §r} in the middle of the sentence, and a message
 * the other edition sends as structured JSON comes out as its own JSON source.
 *
 * <p>A component is either a literal or a translation key with arguments, optionally styled and
 * optionally followed by more components. That is the whole shape; anything richer - hover text,
 * click actions, fonts - is not something a translated Bedrock message can carry.
 */
public final class Java776Text {
    private final String literal;
    private final String translate;
    private final List<Java776Text> with;
    private final String color;
    private final boolean bold;
    private final boolean italic;
    private final boolean underlined;
    private final boolean strikethrough;
    private final boolean obfuscated;
    private final List<Java776Text> extra;

    private Java776Text(
            String literal,
            String translate,
            List<Java776Text> with,
            String color,
            boolean bold,
            boolean italic,
            boolean underlined,
            boolean strikethrough,
            boolean obfuscated,
            List<Java776Text> extra
    ) {
        this.literal = literal;
        this.translate = translate;
        this.with = List.copyOf(with);
        this.color = color;
        this.bold = bold;
        this.italic = italic;
        this.underlined = underlined;
        this.strikethrough = strikethrough;
        this.obfuscated = obfuscated;
        this.extra = List.copyOf(extra);
    }

    /** Plain text, rendered exactly as given. */
    public static Java776Text literal(String text) {
        return new Java776Text(Objects.requireNonNull(text, "text"), null, List.of(), null,
                false, false, false, false, false, List.of());
    }

    /**
     * A translation key resolved by the receiving client.
     *
     * <p>Worth preferring over the resolved sentence because the two editions share most vanilla
     * keys, so a join or death message translated this way arrives in the player's own language. A
     * key this client does not know renders as the key itself, which is what vanilla does too and is
     * still better than a wall of JSON.
     */
    public static Java776Text translatable(String key, List<Java776Text> arguments) {
        return new Java776Text(null, Objects.requireNonNull(key, "key"), arguments, null,
                false, false, false, false, false, List.of());
    }

    /** This component with {@code color} applied, or with none when it is null. */
    public Java776Text withColor(String value) {
        return new Java776Text(literal, translate, with, value,
                bold, italic, underlined, strikethrough, obfuscated, extra);
    }

    public Java776Text withFormats(
            boolean isBold,
            boolean isItalic,
            boolean isUnderlined,
            boolean isStrikethrough,
            boolean isObfuscated
    ) {
        return new Java776Text(literal, translate, with, color,
                isBold, isItalic, isUnderlined, isStrikethrough, isObfuscated, extra);
    }

    /** This component followed by {@code parts}, which inherit nothing from it that it has not set. */
    public Java776Text withExtra(List<Java776Text> parts) {
        return new Java776Text(literal, translate, with, color,
                bold, italic, underlined, strikethrough, obfuscated, parts);
    }

    public boolean hasExtra() {
        return !extra.isEmpty();
    }

    /**
     * The component as an unnamed root tag, the form every 776 packet carries it in.
     *
     * <p><b>A plain literal is a bare string, not a compound.</b> That is what the game itself
     * writes - its component codec has a case for a literal with no style and nothing after it, and
     * writes the text alone - and it was read off the game encoding one rather than assumed. Both
     * forms decode, so the compound was never wrong; writing what the game writes is what lets a
     * packet built here be compared byte for byte against a packet built by the game, which is the
     * only check that says every field of it is right at once.
     */
    public byte[] toNbt() throws JavaProtocolException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            if (isPlainLiteral()) {
                output.writeByte(8);    // unnamed root string
                output.writeUTF(literal);
            } else {
                output.writeByte(10);   // unnamed root compound
                writeBody(output);
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode an NBT text component", exception);
        }
        return bytes.toByteArray();
    }

    /** Whether this is text and nothing else: no style, no arguments and nothing after it. */
    private boolean isPlainLiteral() {
        return literal != null && color == null && extra.isEmpty()
                && !bold && !italic && !underlined && !strikethrough && !obfuscated;
    }

    private void writeBody(DataOutputStream output) throws IOException {
        if (literal != null) {
            writeString(output, "type", "text");
            writeString(output, "text", literal);
        } else {
            writeString(output, "type", "translatable");
            writeString(output, "translate", translate);
            if (!with.isEmpty()) {
                writeList(output, "with", with);
            }
        }
        if (color != null) {
            writeString(output, "color", color);
        }
        writeFlag(output, "bold", bold);
        writeFlag(output, "italic", italic);
        writeFlag(output, "underlined", underlined);
        writeFlag(output, "strikethrough", strikethrough);
        writeFlag(output, "obfuscated", obfuscated);
        if (!extra.isEmpty()) {
            writeList(output, "extra", extra);
        }
        output.writeByte(0);    // end of compound
    }

    private static void writeList(DataOutputStream output, String name, List<Java776Text> parts)
            throws IOException {
        output.writeByte(9);
        output.writeUTF(name);
        output.writeByte(10);   // a list of compounds
        output.writeInt(parts.size());
        for (Java776Text part : parts) {
            part.writeBody(output);
        }
    }

    private static void writeString(DataOutputStream output, String name, String value)
            throws IOException {
        output.writeByte(8);
        output.writeUTF(name);
        output.writeUTF(value);
    }

    /**
     * Writes a style flag only when it is set. An unset flag is left out rather than written false,
     * so a component nested inside another still inherits that other one's style.
     */
    private static void writeFlag(DataOutputStream output, String name, boolean value)
            throws IOException {
        if (!value) {
            return;
        }
        output.writeByte(1);
        output.writeUTF(name);
        output.writeByte(1);
    }

    /** The parts of {@code components} as a mutable list, for building an {@code extra} chain. */
    public static List<Java776Text> parts(Java776Text... components) {
        return new ArrayList<>(List.of(components));
    }
}
