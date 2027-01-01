/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.protocol.latest;

import org.endstone.endlinkjava.transport.JavaProtocolException;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Java text component, as much of one as translated chat needs.
 *
 * <p>Java 776 carries chat as an NBT component, not as a string. A plain string still renders, which
 * is why it was enough to begin with, but it renders <em>literally</em>: the section-sign colour
 * codes the other edition uses come out as {@code §r} in the middle of the sentence, and a message
 * the other edition sends as structured JSON comes out as its own JSON source.
 *
 * <p>A component is either a literal or a translation key with arguments, optionally styled and
 * optionally followed by more components. That is the whole shape; anything richer, such as hover text,
 * is not something a translated Bedrock message can carry. Web addresses are the exception:
 * {@link #toNbtWithLinks()} makes them open when they are clicked.
 */
public final class Java776Text {
    private static final Pattern LINK = Pattern.compile("(?i)\\bhttps?://[^\\s\u00a7<>\"]+");
    private static final String AFTER_A_LINK = ".,;:!?)]}'";

    private final String literal;
    private final String translate;
    private final List<Java776Text> with;
    /**
     * What a client that has no translation for {@link #translate} draws instead, or null.
     *
     * <p>A format string like a translation, so it still carries the arguments. It is for keys only
     * the other edition has: a Bedrock command's reply is a key Java mostly does not share, and a
     * missing key is drawn as the bare key with its arguments dropped - the one part of
     * "commands.time.query.daytime" the player asked for.
     */
    private final String fallback;
    private final String color;
    private final boolean bold;
    private final boolean italic;
    private final boolean underlined;
    private final boolean strikethrough;
    private final boolean obfuscated;
    /**
     * The font this is drawn with, or null for the client's own.
     *
     * <p>Only ever set by {@link Java776TextRows}, and only to a font an operator's resource pack
     * supplies. A client without that pack draws the text in its default font instead, which is why
     * nothing composes a component naming one until the client has said the pack loaded.
     */
    private final String font;
    private final List<Java776Text> extra;

    private Java776Text(
            String literal,
            String translate,
            List<Java776Text> with,
            String fallback,
            String color,
            boolean bold,
            boolean italic,
            boolean underlined,
            boolean strikethrough,
            boolean obfuscated,
            String font,
            List<Java776Text> extra
    ) {
        this.literal = literal;
        this.translate = translate;
        this.with = List.copyOf(with);
        this.fallback = fallback;
        this.color = color;
        this.bold = bold;
        this.italic = italic;
        this.underlined = underlined;
        this.strikethrough = strikethrough;
        this.obfuscated = obfuscated;
        this.font = font;
        this.extra = List.copyOf(extra);
    }

    /** Plain text, rendered exactly as given. */
    public static Java776Text literal(String text) {
        return new Java776Text(Objects.requireNonNull(text, "text"), null, List.of(), null, null,
                false, false, false, false, false, null, List.of());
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
        return new Java776Text(null, Objects.requireNonNull(key, "key"), arguments, null, null,
                false, false, false, false, false, null, List.of());
    }

    /** This component with {@code color} applied, or with none when it is null. */
    public Java776Text withColor(String value) {
        return new Java776Text(literal, translate, with, fallback, value,
                bold, italic, underlined, strikethrough, obfuscated, font, extra);
    }

    public Java776Text withFormats(
            boolean isBold,
            boolean isItalic,
            boolean isUnderlined,
            boolean isStrikethrough,
            boolean isObfuscated
    ) {
        return new Java776Text(literal, translate, with, fallback, color,
                isBold, isItalic, isUnderlined, isStrikethrough, isObfuscated, font, extra);
    }

    /** This component followed by {@code parts}, which inherit nothing from it that it has not set. */
    public Java776Text withExtra(List<Java776Text> parts) {
        return new Java776Text(literal, translate, with, fallback, color,
                bold, italic, underlined, strikethrough, obfuscated, font, parts);
    }

    /** This component drawn with {@code name}, which a resource pack has to supply. */
    public Java776Text withFont(String name) {
        return new Java776Text(literal, translate, with, fallback, color,
                bold, italic, underlined, strikethrough, obfuscated, name, extra);
    }

    /**
     * This translation with {@code format} drawn in its place by a client that has no translation
     * for the key. {@code format} is a format string, so {@code %s} in it takes the next argument.
     */
    public Java776Text withFallback(String format) {
        return new Java776Text(literal, translate, with, format, color,
                bold, italic, underlined, strikethrough, obfuscated, font, extra);
    }

    public boolean hasExtra() {
        return !extra.isEmpty();
    }

    /**
     * This component with every line break in it turned into a space, throughout.
     *
     * <p>For the places Java draws on one line and cannot be argued with: the action bar, a title
     * and a subtitle, and a name tag. Each is drawn by a call that never splits, so a line break
     * reaches the font as a character it has no glyph for and comes out as the small box a missing
     * glyph is drawn as - which is what a player sees, rather than a second line. <b>No resource
     * pack changes that</b>: a pack supplies glyphs, and where a line ends is layout.
     *
     * <p>A space keeps every word, which is the half of it that can be kept. Where more than that is
     * wanted - a hologram of three lines - the answer is more than one thing to draw it with, and
     * that is the caller's problem rather than this one's.
     *
     * <p>Recursive, because a line break can be in any part of a tree: a Bedrock rawtext arrives as
     * a run of parts and the break is as likely to be in the third as the first.
     */
    public Java776Text singleLine() {
        String flattened = literal == null ? null : flatten(literal);
        String flattenedKey = translate == null ? null : flatten(translate);
        List<Java776Text> flattenedWith = singleLine(with);
        List<Java776Text> flattenedExtra = singleLine(extra);
        String flattenedFallback = fallback == null ? null : flatten(fallback);
        if (flattened == literal && flattenedKey == translate && flattenedFallback == fallback
                && flattenedWith == with && flattenedExtra == extra) {
            return this;
        }
        return new Java776Text(flattened, flattenedKey, flattenedWith, flattenedFallback, color,
                bold, italic, underlined, strikethrough, obfuscated, font, flattenedExtra);
    }

    /** The same list with every part flattened, or the list itself when none of them changed. */
    private static List<Java776Text> singleLine(List<Java776Text> parts) {
        List<Java776Text> flattened = null;
        for (int index = 0; index < parts.size(); index++) {
            Java776Text part = parts.get(index);
            Java776Text single = part.singleLine();
            if (single != part && flattened == null) {
                flattened = new ArrayList<>(parts);
            }
            if (flattened != null) {
                flattened.set(index, single);
            }
        }
        return flattened == null ? parts : List.copyOf(flattened);
    }

    private static String flatten(String text) {
        if (text.indexOf('\n') < 0 && text.indexOf('\r') < 0) {
            return text;
        }
        return text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
    }

    /**
     * This component as one component per line, split wherever its text breaks.
     *
     * <p><b>The split has to happen here rather than on the string it was built from.</b> A Bedrock
     * message often arrives as rawtext - JSON with the break written inside a string as an escape -
     * so the raw message holds no line break at all and only the built component does. Splitting the
     * string found nothing and the break survived all the way to the client, which drew it as the
     * box a font has for a character it cannot print.
     *
     * <p>Style is carried into every row. A component's parts inherit from the one above them, so
     * the tree is first flattened into runs of text each carrying the style that actually applies to
     * it, and each row is then rebuilt out of the runs that fall in it. A translation key is one run
     * and is never split: what it stands for is the receiving client's business, not this side's.
     *
     * @return one component per line, never empty; a component with no break in it is one row
     */
    public List<Java776Text> lines() {
        List<Java776Text> runs = new ArrayList<>();
        collectRuns(this, this, runs);

        List<List<Java776Text>> rows = new ArrayList<>();
        List<Java776Text> row = new ArrayList<>();
        for (Java776Text run : runs) {
            if (run.literal == null) {
                row.add(run);
                continue;
            }
            String[] pieces = run.literal.split("\\r?\\n", -1);
            for (int index = 0; index < pieces.length; index++) {
                if (index > 0) {
                    rows.add(List.copyOf(row));
                    row = new ArrayList<>();
                }
                if (!pieces[index].isEmpty()) {
                    row.add(run.withLiteral(pieces[index]));
                }
            }
        }
        rows.add(List.copyOf(row));

        List<Java776Text> lines = new ArrayList<>(rows.size());
        for (List<Java776Text> parts : rows) {
            lines.add(parts.size() == 1 && !parts.get(0).hasExtra()
                    ? parts.get(0)
                    : literal("").withExtra(parts));
        }
        return List.copyOf(lines);
    }

    /** The tree as a flat run of styled pieces, each carrying the style that applies to it. */
    private static void collectRuns(Java776Text node, Java776Text style, List<Java776Text> runs) {
        Java776Text applied = style.styleOf(node);
        if (node.literal != null && !node.literal.isEmpty()) {
            runs.add(applied.withLiteral(node.literal));
        } else if (node.translate != null) {
            runs.add(applied.withTranslate(node.translate, node.with, node.fallback));
        }
        for (Java776Text part : node.extra) {
            collectRuns(part, applied, runs);
        }
    }

    /** This style with anything the child sets of its own written over it. */
    private Java776Text styleOf(Java776Text child) {
        return new Java776Text(null, null, List.of(), null,
                child.color != null ? child.color : color,
                child.bold || bold,
                child.italic || italic,
                child.underlined || underlined,
                child.strikethrough || strikethrough,
                child.obfuscated || obfuscated,
                child.font != null ? child.font : font,
                List.of());
    }

    private Java776Text withLiteral(String text) {
        return new Java776Text(text, null, List.of(), null, color,
                bold, italic, underlined, strikethrough, obfuscated, font, List.of());
    }

    private Java776Text withTranslate(String key, List<Java776Text> arguments, String fallbackFormat) {
        return new Java776Text(null, key, arguments, fallbackFormat, color,
                bold, italic, underlined, strikethrough, obfuscated, font, List.of());
    }

    /**
     * How wide this is drawn, in pixels, with {@code inheritedBold} as the boldness around it.
     *
     * <p>Only boldness changes a width, and a part inherits its parent's unless it sets its own -
     * which is Java's own rule for a component tree. Package-private and taking the font rather than
     * finding one, so the font stays the thing that knows about widths and this stays the thing that
     * knows about the tree.
     */
    int measure(Java776Font font, boolean inheritedBold) {
        boolean isBold = bold || inheritedBold;
        int width = 0;
        if (literal != null) {
            width += font.width(literal, isBold);
        }
        if (translate != null) {
            // A key this side cannot resolve is drawn as the key, which is what a client does with
            // one it does not know either.
            width += font.width(translate, isBold);
            for (Java776Text argument : with) {
                width += argument.measure(font, isBold);
            }
        }
        for (Java776Text part : extra) {
            width += part.measure(font, isBold);
        }
        return width;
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
                writeBody(output, false, false);
            }
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode an NBT text component", exception);
        }
        return bytes.toByteArray();
    }

    public byte[] toNbtUpright() throws JavaProtocolException {
        if (italic) {
            return toNbt();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(10);
            writeBody(output, true, false);
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode an NBT text component", exception);
        }
        return bytes.toByteArray();
    }

    /** Whether this is text and nothing else: no style, no arguments and nothing after it. */
    private boolean isPlainLiteral() {
        return literal != null && color == null && font == null && extra.isEmpty()
                && !bold && !italic && !underlined && !strikethrough && !obfuscated;
    }

    public byte[] toNbtWithLinks() throws JavaProtocolException {
        if (!hasLink()) {
            return toNbt();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(256);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(10);
            writeBody(output, false, true);
        } catch (IOException exception) {
            throw new JavaProtocolException("Unable to encode an NBT text component", exception);
        }
        return bytes.toByteArray();
    }

    private boolean hasLink() {
        return literal != null && LINK.matcher(literal).find()
                || with.stream().anyMatch(Java776Text::hasLink)
                || extra.stream().anyMatch(Java776Text::hasLink);
    }

    private record Piece(String text, boolean link) {
    }

    private static List<Piece> pieces(String text) {
        List<Piece> pieces = new ArrayList<>();
        Matcher matcher = LINK.matcher(text);
        int cursor = 0;
        while (matcher.find()) {
            int end = matcher.end();
            while (AFTER_A_LINK.indexOf(text.charAt(end - 1)) >= 0) {
                end--;
            }
            String link = text.substring(matcher.start(), end);
            if (!opens(link)) {
                continue;
            }
            if (matcher.start() > cursor) {
                pieces.add(new Piece(text.substring(cursor, matcher.start()), false));
            }
            pieces.add(new Piece(link, true));
            cursor = end;
        }
        if (cursor > 0 && cursor < text.length()) {
            pieces.add(new Piece(text.substring(cursor), false));
        }
        return pieces;
    }

    private static boolean opens(String link) {
        try {
            return new URI(link).getHost() != null;
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    private static void writePiece(DataOutputStream output, Piece piece) throws IOException {
        writeString(output, "type", "text");
        writeString(output, "text", piece.text());
        if (piece.link()) {
            writeFlag(output, "underlined", true);
            output.writeByte(10);
            output.writeUTF("click_event");
            writeString(output, "action", "open_url");
            writeString(output, "url", piece.text());
            output.writeByte(0);
        }
        output.writeByte(0);
    }


    private void writeBody(DataOutputStream output, boolean upright, boolean links) throws IOException {
        List<Piece> pieces = links && literal != null ? pieces(literal) : List.of();
        if (literal != null) {
            writeString(output, "type", "text");
            writeString(output, "text", pieces.isEmpty() ? literal : "");
        } else {
            writeString(output, "type", "translatable");
            writeString(output, "translate", translate);
            if (!with.isEmpty()) {
                writeList(output, "with", List.of(), with, links);
            }
            if (fallback != null) {
                writeString(output, "fallback", fallback);
            }
        }
        if (color != null) {
            writeString(output, "color", color);
        }
        if (font != null) {
            writeString(output, "font", font);
            if (font.startsWith(Java776TextRows.PANEL_FONT)) {
                output.writeByte(3);
                output.writeUTF("shadow_color");
                output.writeInt(0);
            }
        }
        writeFlag(output, "bold", bold);
        writeFlag(output, "italic", italic);
        if (upright) {
            output.writeByte(1);
            output.writeUTF("italic");
            output.writeByte(0);
        }
        writeFlag(output, "underlined", underlined);
        writeFlag(output, "strikethrough", strikethrough);
        writeFlag(output, "obfuscated", obfuscated);
        if (!extra.isEmpty() || !pieces.isEmpty()) {
            writeList(output, "extra", pieces, extra, links);
        }
        output.writeByte(0);    // end of compound
    }

    private static void writeList(
            DataOutputStream output, String name, List<Piece> pieces, List<Java776Text> parts, boolean links
    ) throws IOException {
        output.writeByte(9);
        output.writeUTF(name);
        output.writeByte(10);   // a list of compounds
        output.writeInt(pieces.size() + parts.size());
        for (Piece piece : pieces) {
            writePiece(output, piece);
        }
        for (Java776Text part : parts) {
            part.writeBody(output, false, links);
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
