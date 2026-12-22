/*
 * Copyright (c) 2026 EndlinkJava contributors
 * SPDX-License-Identifier: Apache-2.0
 */
package org.endstone.endlinkjava.plugin;

import java.util.Locale;
import java.util.Optional;

final class BedrockPaintings {
    record Hung(int x, int y, int z, int direction, int variant) {
    }

    private static final String[] VARIANTS = ("alban 1 1,aztec 1 1,aztec2 1 1,backyard 3 4,baroque 2 2,bomb 1 1,"
            + "bouquet 3 3,burning_skull 4 4,bust 2 2,cavebird 3 3,changing 4 2,cotan 3 3,courbet 2 1,creebet 2 1,"
            + "dennis 3 3,donkey_kong 4 3,earth 2 2,endboss 3 3,fern 3 3,fighters 4 2,finding 4 2,fire 2 2,"
            + "graham 1 2,humble 2 2,kebab 1 1,lowmist 4 2,match 2 2,meditative 1 1,orb 4 4,owlemons 3 3,"
            + "passage 4 2,pigscene 4 4,plant 1 1,pointer 4 4,pond 3 4,pool 2 1,prairie_ride 1 2,sea 2 1,"
            + "skeleton 4 3,skull_and_roses 2 2,stage 2 2,sunflowers 3 3,sunset 2 1,tides 3 3,unpacked 4 4,"
            + "void 2 2,wanderer 1 2,wasteland 1 1,water 2 2,wind 2 2,wither 2 2").split(",");
    private static final int[] JAVA_DIRECTION = {3, 4, 2, 5};
    private static final int[] OUT_X = {0, -1, 0, 1};
    private static final int[] OUT_Z = {1, 0, -1, 0};

    private BedrockPaintings() {
    }

    static int count() {
        return VARIANTS.length;
    }

    static String variant(int index) {
        return VARIANTS[index].substring(0, VARIANTS[index].indexOf(' '));
    }

    static Optional<Hung> hang(double x, double y, double z, int direction, String motif) {
        if (motif == null || direction < 0 || direction > 3) {
            return Optional.empty();
        }
        String name = motif.replace("_", "").toLowerCase(Locale.ROOT);
        for (int index = 0; index < VARIANTS.length; index++) {
            String[] parts = VARIANTS[index].split(" ");
            if (parts[0].replace("_", "").equals(name)) {
                double aside = parts[1].charAt(0) % 2 == 0 ? 0.5 : 0;
                double lift = parts[2].charAt(0) % 2 == 0 ? 0.5 : 0;
                return Optional.of(new Hung(
                        (int) Math.floor(x - OUT_Z[direction] * aside + OUT_X[direction] * 0.1),
                        (int) Math.floor(y - lift),
                        (int) Math.floor(z + OUT_X[direction] * aside + OUT_Z[direction] * 0.1),
                        JAVA_DIRECTION[direction], index));
            }
        }
        return Optional.empty();
    }
}
