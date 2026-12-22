package org.endstone.endlinkjava.plugin;

final class MovementTests {
    private MovementTests() {
    }

    static void feetOnTheFloor() {
        for (int sixteenth = -64 * 16; sixteenth <= 320 * 16; sixteenth++) {
            double floor = sixteenth / 16.0;
            float eyes = (float) floor + (float) BedrockFeet.EYE_HEIGHT;
            check(BedrockFeet.fromEyes(eyes) == floor, "a floor at " + floor + " gave " + BedrockFeet.fromEyes(eyes));
        }
        check(Math.abs(BedrockFeet.fromEyes(71.67) - 70.05) < 1.0E-9, "a player in the air stays where they are");
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }

    static void brokenGround() {
        long ms = 1_000_000L;
        BrokenGround.Spot top = new BrokenGround.Spot(4.5, 65, 4.5);

        BrokenGround silent = new BrokenGround();
        silent.predicted(4, 64, 4, 7, top, ms);
        silent.moved(4.5, 62.1, 4.5);
        check(silent.due(500 * ms) == null, "a slow answer is waited for");
        check(top.equals(silent.due(1100 * ms)), "silence is a refusal");
        check(silent.due(5000 * ms) == null, "and is acted on once");

        BrokenGround refused = new BrokenGround();
        refused.predicted(4, 64, 4, 7, top, ms);
        refused.moved(4.5, 64.2, 4.5);
        check(refused.backendSays(4, 64, 4, 7, 50 * ms) == null && refused.due(200 * ms) == null,
                "a restatement may be older than the break");
        check(top.equals(refused.due(310 * ms)), "a restated block was never broken");

        BrokenGround late = new BrokenGround();
        late.predicted(4, 64, 4, 7, top, ms);
        late.moved(4.5, 63, 4.5);
        late.backendSays(4, 64, 4, 7, 50 * ms);
        late.backendSays(4, 64, 4, 0, 200 * ms);
        check(late.due(2000 * ms) == null, "an honest miner is left alone");
        late.moved(4.5, 64, 4.5);
        check(top.equals(late.backendSays(4, 64, 4, 7, 2100 * ms)), "a block grown back over them lifts them");

        BrokenGround gone = new BrokenGround();
        gone.predicted(4, 64, 4, 7, top, ms);
        gone.backendSays(4, 64, 4, 0, 60 * ms);
        gone.moved(4.5, 60, 4.5);
        check(gone.backendSays(4, 64, 4, 7, 900 * ms) == null, "a block grown back above them does not");

        BrokenGround deeper = new BrokenGround();
        deeper.predicted(4, 64, 4, 7, top, ms);
        deeper.moved(4.5, 64, 4.5);
        deeper.predicted(4, 63, 4, 8, new BrokenGround.Spot(4.5, 64, 4.5), 100 * ms);
        deeper.moved(4.5, 63, 4.5);
        deeper.backendSays(4, 63, 4, 8, 150 * ms);
        check(top.equals(deeper.due(450 * ms)), "digging on goes back to where it began");

        BrokenGround beside = new BrokenGround();
        beside.predicted(4, 64, 4, 7, new BrokenGround.Spot(4.5, 65, 6.5), ms);
        beside.moved(4.5, 65, 7.5);
        check(beside.due(4000 * ms) == null, "a hole nobody entered moves nobody");
    }

    static void crouching() {
        org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap data =
                new org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap();
        check(!BedrockEntityAppearance.read(data).mentionsPose(), "nothing said is no pose");
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.SNEAKING, true);
        check(BedrockEntityAppearance.read(data).javaPose() == 5, "sneaking crouches");
        data.setFlag(org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag.SNEAKING, false);
        BedrockEntityAppearance up = BedrockEntityAppearance.read(data);
        check(up.mentionsPose() && up.javaPose() == 0, "and letting go stands up again");
    }
}
