/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Project-owned deterministic extractor for how wide each Java glyph is, and which cell of which
 * sheet it is drawn from.
 *
 * <p><b>Why this exists.</b> Java draws an action bar, a title and a name tag on one line and never
 * splits, so a backend that writes three lines gets one line with a missing-glyph box where each
 * break was. The only way to put a second line above the first is a resource pack: a font declared
 * over the same glyphs with a larger {@code ascent} draws higher up, and a {@code space} provider
 * with negative advances winds the cursor back to the left margin between lines. Winding back
 * <em>exactly</em> is what makes the lines line up, and the game centres the whole thing by its own
 * measured width, so this side has to measure a line the way the game measures it - which needs the
 * advance of every glyph.
 *
 * <p><b>The rule, read out of the game rather than assumed.</b>
 * {@code BitmapProvider.Definition.getActualGlyphWidth} scans a glyph's cell from its right edge
 * inwards for the first column holding any non-transparent pixel and answers that column plus one,
 * or zero for an empty cell. The advance is then {@code (int)(0.5 + actualWidth * scale) + 1}, where
 * {@code scale} is the provider's declared height over the cell's pixel height. Bold adds one more,
 * which the runtime applies rather than this.
 *
 * <p><b>What is emitted, and what is not.</b> One line per codepoint carrying its advance and the
 * sheet and cell it lives in - numbers and a sheet index, nothing else. No glyph image is read out
 * and none is redistributed: the pack this feeds declares cells over the textures the client already
 * has, by the path the client already knows them by. The inputs are never committed.
 *
 * <pre>
 * java tools/GenerateJava776Font.java \
 *     --client-jar &lt;26.2.jar&gt; \
 *     --output java-protocol-latest/src/main/resources/org/endstone/endlinkjava/protocol/latest/java-776-font.txt
 * </pre>
 */
public final class GenerateJava776Font {
    /** Expected SHA-1 of the official 26.2 client jar, from Mojang's version manifest. */
    private static final String CLIENT_JAR_SHA1 = "2dc72797acbc1b63fc16a11c4ac393605f453754";

    private static final String FONT_ROOT = "assets/minecraft/font/";
    private static final String TEXTURE_ROOT = "assets/minecraft/textures/";

    /** The font a Java client draws every one of these surfaces with. */
    private static final String DEFAULT_FONT = "include/default";

    /** The font holding the space advances, which no texture carries. */
    private static final String SPACE_FONT = "include/space";

    /** A bitmap provider that does not say how tall it is is eight pixels tall. */
    private static final int DEFAULT_PROVIDER_HEIGHT = 8;

    private GenerateJava776Font() {
    }

    /** One sheet of glyphs: the texture it is drawn from and the shape of its grid. */
    private record Sheet(String texture, int height, int ascent, int rows, int columns) {
    }

    /** One glyph: how far the cursor moves past it, and where its picture is. */
    private record Glyph(int advance, int sheet, int row, int column) {
    }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = parseOptions(arguments);
        Path clientJar = Path.of(require(options, "--client-jar"));
        Path output = Path.of(require(options, "--output"));
        requireDigest(clientJar, CLIENT_JAR_SHA1);

        List<Sheet> sheets = new ArrayList<>();
        Map<Integer, Glyph> glyphs = new TreeMap<>();
        Map<Integer, Integer> spaces = new TreeMap<>();

        try (ZipFile jar = new ZipFile(clientJar.toFile())) {
            readSpaces(jar, spaces);
            for (Map<String, Object> provider : providersOf(jar, DEFAULT_FONT)) {
                if (!"bitmap".equals(provider.get("type"))) {
                    throw new IllegalStateException(
                            "the default font holds a " + provider.get("type") + " provider, which"
                                    + " this does not measure; the font's shape has changed");
                }
                readSheet(jar, provider, sheets, glyphs);
            }
        }
        if (glyphs.isEmpty()) {
            throw new IllegalStateException("no glyph was measured");
        }
        write(output, sheets, glyphs, spaces);
        System.out.println("Wrote " + glyphs.size() + " glyphs over " + sheets.size()
                + " sheets and " + spaces.size() + " spaces to " + output);
    }

    /** The providers of one font file, following a {@code reference} to the file it names. */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> providersOf(ZipFile jar, String font) throws Exception {
        Object parsed = Json.parse(read(jar, FONT_ROOT + font + ".json"));
        List<Object> declared = (List<Object>) ((Map<String, Object>) parsed).get("providers");
        List<Map<String, Object>> providers = new ArrayList<>();
        for (Object entry : declared) {
            Map<String, Object> provider = (Map<String, Object>) entry;
            if ("reference".equals(provider.get("type"))) {
                providers.addAll(providersOf(jar, identifierPath((String) provider.get("id"))));
            } else {
                providers.add(provider);
            }
        }
        return providers;
    }

    @SuppressWarnings("unchecked")
    private static void readSpaces(ZipFile jar, Map<Integer, Integer> spaces) throws Exception {
        for (Map<String, Object> provider : providersOf(jar, SPACE_FONT)) {
            if (!"space".equals(provider.get("type"))) {
                continue;
            }
            Map<String, Object> advances = (Map<String, Object>) provider.get("advances");
            for (Map.Entry<String, Object> advance : advances.entrySet()) {
                spaces.put(advance.getKey().codePointAt(0), ((Number) advance.getValue()).intValue());
            }
        }
    }

    /** Measures every glyph of one bitmap provider and records the sheet it came from. */
    @SuppressWarnings("unchecked")
    private static void readSheet(
            ZipFile jar,
            Map<String, Object> provider,
            List<Sheet> sheets,
            Map<Integer, Glyph> glyphs) throws Exception {
        String texture = identifierPath((String) provider.get("file"));
        List<Object> rows = (List<Object>) provider.get("chars");
        int height = provider.get("height") == null
                ? DEFAULT_PROVIDER_HEIGHT
                : ((Number) provider.get("height")).intValue();
        int ascent = ((Number) provider.get("ascent")).intValue();

        BufferedImage image;
        try (InputStream stream = jar.getInputStream(entry(jar, TEXTURE_ROOT + texture))) {
            image = ImageIO.read(stream);
        }
        int rowCount = rows.size();
        int columnCount = ((String) rows.get(0)).codePointCount(0, ((String) rows.get(0)).length());
        int cellWidth = image.getWidth() / columnCount;
        int cellHeight = image.getHeight() / rowCount;
        float scale = (float) height / cellHeight;

        int sheetIndex = sheets.size();
        sheets.add(new Sheet(texture, height, ascent, rowCount, columnCount));

        for (int row = 0; row < rowCount; row++) {
            int[] codepoints = ((String) rows.get(row)).codePoints().toArray();
            if (codepoints.length != columnCount) {
                throw new IllegalStateException("row " + row + " of " + texture + " holds "
                        + codepoints.length + " cells where the first holds " + columnCount);
            }
            for (int column = 0; column < columnCount; column++) {
                int codepoint = codepoints[column];
                if (codepoint == 0) {
                    continue;
                }
                int actual = actualGlyphWidth(image, cellWidth, cellHeight, column, row);
                int advance = (int) (0.5 + actual * scale) + 1;
                // The FIRST provider that has a codepoint wins, not the last: FontSet walks its
                // providers in declaration order and takes the first that answers. It is worth
                // being sure of rather than assuming, and the space is what says which way round it
                // is - the space provider is declared before the sheets and gives U+0020 an advance
                // of four, while the ASCII sheet's own cell for it is empty and would give one.
                glyphs.putIfAbsent(codepoint, new Glyph(advance, sheetIndex, row, column));
            }
        }
    }

    /**
     * The rightmost column of a cell holding anything at all, plus one; zero for an empty cell.
     *
     * <p>{@code BitmapProvider.Definition.getActualGlyphWidth}, which scans inwards from the right
     * edge and stops at the first column with a pixel in it.
     */
    private static int actualGlyphWidth(
            BufferedImage image, int cellWidth, int cellHeight, int column, int row) {
        for (int x = cellWidth - 1; x >= 0; x--) {
            int pixelX = column * cellWidth + x;
            for (int y = 0; y < cellHeight; y++) {
                int pixelY = row * cellHeight + y;
                if ((image.getRGB(pixelX, pixelY) >>> 24) != 0) {
                    return x + 1;
                }
            }
        }
        return 0;
    }

    private static void write(
            Path output,
            List<Sheet> sheets,
            Map<Integer, Glyph> glyphs,
            Map<Integer, Integer> spaces) throws Exception {
        StringBuilder text = new StringBuilder();
        text.append("# EndlinkJava Java font facts. Generated: do not edit by hand.\n");
        text.append("# Generator: tools/GenerateJava776Font.java\n");
        text.append("# Input: official Minecraft client jar, SHA-1 ").append(CLIENT_JAR_SHA1)
                .append('\n');
        text.append("sheets ").append(sheets.size()).append('\n');
        for (Sheet sheet : sheets) {
            text.append("sheet ").append(sheet.texture()).append(' ').append(sheet.height())
                    .append(' ').append(sheet.ascent()).append(' ').append(sheet.rows())
                    .append(' ').append(sheet.columns()).append('\n');
        }
        for (Map.Entry<Integer, Integer> space : spaces.entrySet()) {
            text.append("space ").append(space.getKey()).append(' ').append(space.getValue())
                    .append('\n');
        }
        text.append("glyphs ").append(glyphs.size()).append('\n');
        for (Map.Entry<Integer, Glyph> glyph : glyphs.entrySet()) {
            Glyph value = glyph.getValue();
            text.append("g ").append(glyph.getKey()).append(' ').append(value.advance())
                    .append(' ').append(value.sheet()).append(' ').append(value.row())
                    .append(' ').append(value.column()).append('\n');
        }
        Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            writer.write(text.toString());
        }
    }

    private static String identifierPath(String identifier) {
        int colon = identifier.indexOf(':');
        String path = colon < 0 ? identifier : identifier.substring(colon + 1);
        if (path.contains("..") || path.startsWith("/")) {
            throw new IllegalArgumentException("suspicious resource path: " + identifier);
        }
        return path;
    }

    private static ZipEntry entry(ZipFile jar, String name) {
        ZipEntry found = jar.getEntry(name);
        if (found == null) {
            throw new IllegalStateException("the client jar has no " + name);
        }
        return found;
    }

    private static String read(ZipFile jar, String name) throws Exception {
        try (InputStream stream = jar.getInputStream(entry(jar, name))) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void requireDigest(Path file, String expected) throws Exception {
        String actual = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file)));
        if (!expected.equals(actual)) {
            throw new IllegalStateException("client jar is not the pinned 26.2 artifact: expected "
                    + expected + " but found " + actual);
        }
    }

    private static Map<String, String> parseOptions(String[] arguments) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 0; index + 1 < arguments.length; index += 2) {
            options.put(arguments[index], arguments[index + 1]);
        }
        return options;
    }

    private static String require(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing " + name);
        }
        return value;
    }

    /** A JSON reader small enough to read a font file and nothing more. */
    private static final class Json {
        private final String text;
        private int at;

        private Json(String text) {
            this.text = text;
        }

        static Object parse(String text) {
            Json json = new Json(text);
            json.skipWhitespace();
            Object value = json.value();
            json.skipWhitespace();
            if (json.at != text.length()) {
                throw new IllegalArgumentException("trailing text in JSON at " + json.at);
            }
            return value;
        }

        private Object value() {
            char next = text.charAt(at);
            return switch (next) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object() {
            Map<String, Object> values = new LinkedHashMap<>();
            at++;
            skipWhitespace();
            if (text.charAt(at) == '}') {
                at++;
                return values;
            }
            while (true) {
                skipWhitespace();
                String key = string();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                values.put(key, value());
                skipWhitespace();
                char next = text.charAt(at++);
                if (next == '}') {
                    return values;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("expected , or } at " + (at - 1));
                }
            }
        }

        private List<Object> array() {
            List<Object> values = new ArrayList<>();
            at++;
            skipWhitespace();
            if (text.charAt(at) == ']') {
                at++;
                return values;
            }
            while (true) {
                skipWhitespace();
                values.add(value());
                skipWhitespace();
                char next = text.charAt(at++);
                if (next == ']') {
                    return values;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("expected , or ] at " + (at - 1));
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder built = new StringBuilder();
            while (true) {
                char next = text.charAt(at++);
                if (next == '"') {
                    return built.toString();
                }
                if (next != '\\') {
                    built.append(next);
                    continue;
                }
                char escape = text.charAt(at++);
                switch (escape) {
                    case '"', '\\', '/' -> built.append(escape);
                    case 'b' -> built.append('\b');
                    case 'f' -> built.append('\f');
                    case 'n' -> built.append('\n');
                    case 'r' -> built.append('\r');
                    case 't' -> built.append('\t');
                    case 'u' -> {
                        built.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                        at += 4;
                    }
                    default -> throw new IllegalArgumentException("bad escape at " + (at - 1));
                }
            }
        }

        private Number number() {
            int start = at;
            while (at < text.length() && "-+.eE0123456789".indexOf(text.charAt(at)) >= 0) {
                at++;
            }
            String literal = text.substring(start, at);
            return literal.contains(".") || literal.contains("e") || literal.contains("E")
                    ? Double.valueOf(literal)
                    : Long.valueOf(literal);
        }

        private Object literal(String word, Object value) {
            if (!text.startsWith(word, at)) {
                throw new IllegalArgumentException("bad literal at " + at);
            }
            at += word.length();
            return value;
        }

        private void expect(char character) {
            if (text.charAt(at) != character) {
                throw new IllegalArgumentException(
                        "expected " + character + " at " + at + " but found " + text.charAt(at));
            }
            at++;
        }

        private void skipWhitespace() {
            while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
                at++;
            }
        }
    }
}
