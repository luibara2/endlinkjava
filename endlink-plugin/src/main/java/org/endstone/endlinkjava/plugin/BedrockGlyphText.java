/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import org.endstone.endlinkjava.protocol.latest.Java776Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A line of text a backend draws glyph by glyph, read back into words.
 *
 * <p>Some servers draw floating text without a single string on the wire: one entity per row, one
 * integer property per character slot, and a render controller that turns each value into a glyph
 * geometry and a colour texture. The mapping says how - which properties are the slots, what each
 * glyph index stands for, what each colour is - and this reads the values an entity carries back
 * into the component a Java text display draws. Nothing here knows any server.
 *
 * <p>A slot value is {@code glyph + colour * multiplier}. Blank slots at either end are padding the
 * backend centred the row with, and are dropped: a Java text display centres its own text.
 */
final class BedrockGlyphText {
    private BedrockGlyphText() {
    }

    /** The row one entity is drawing, or an empty component when every slot is blank. */
    static Java776Text render(EndlinkJavaContent.TextSpec spec, Map<String, Number> values) {
        Objects.requireNonNull(spec, "spec");
        int count = spec.slots().size();
        int[] glyphs = new int[count];
        int[] colours = new int[count];
        int first = -1;
        int last = -1;
        for (int slot = 0; slot < count; slot++) {
            Number value = values == null ? null : values.get(spec.slots().get(slot));
            int raw = value == null ? 0 : Math.max(0, value.intValue());
            glyphs[slot] = raw % spec.multiplier();
            colours[slot] = raw / spec.multiplier();
            if (glyphs[slot] != 0) {
                if (first < 0) {
                    first = slot;
                }
                last = slot;
            }
        }
        if (first < 0) {
            return Java776Text.literal("");
        }
        List<Java776Text> runs = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        String runColour = null;
        for (int slot = first; slot <= last; slot++) {
            int code = glyphs[slot] < spec.glyphs().length ? spec.glyphs()[glyphs[slot]] : ' ';
            if (code <= 0 || !Character.isValidCodePoint(code)) {
                code = ' ';
            }
            // A space takes whatever colour is running, so a coloured word is one run, not three.
            String colour = code == ' ' ? runColour : colourOf(spec, colours[slot]);
            if (run.length() > 0 && !Objects.equals(colour, runColour)) {
                runs.add(Java776Text.literal(run.toString()).withColor(runColour));
                run.setLength(0);
            }
            runColour = colour;
            run.appendCodePoint(code);
        }
        runs.add(Java776Text.literal(run.toString()).withColor(runColour));
        return runs.size() == 1 ? runs.get(0) : Java776Text.literal("").withExtra(runs);
    }

    /** How large the row is drawn, in Java's text display scale, or one when nothing says. */
    static float scale(EndlinkJavaContent.TextSpec spec, Map<String, Number> values) {
        Number value = spec.scaleProperty() == null || values == null
                ? null : values.get(spec.scaleProperty());
        if (value == null || !(value.floatValue() > 0)) {
            return 1.0F;
        }
        return value.floatValue() * spec.scaleFactor();
    }

    /** Whether the line is turned half way round, which the backend asks for with one flag bit. */
    static boolean flipped(EndlinkJavaContent.TextSpec spec, Map<String, Number> values) {
        if (spec.flipProperty() == null || values == null) {
            return false;
        }
        Number flags = values.get(spec.flipProperty());
        return flags != null && (flags.intValue() / spec.flipBit()) % 2 != 0;
    }

    /** How far the line is tilted about its own width, in degrees, or zero. */
    static float pitch(EndlinkJavaContent.TextSpec spec, Map<String, Number> values) {
        if (spec.pitchProperty() == null || values == null) {
            return 0F;
        }
        Number pitch = values.get(spec.pitchProperty());
        float degrees = pitch == null ? 0F : pitch.floatValue();
        return Float.isFinite(degrees) ? Math.max(-90F, Math.min(90F, degrees)) : 0F;
    }

    private static String colourOf(EndlinkJavaContent.TextSpec spec, int index) {
        return index >= 0 && index < spec.colours().length ? "#" + spec.colours()[index] : null;
    }
}
