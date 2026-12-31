package org.endstone.endlinkjava.plugin;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;

final class BedState {
    enum Change { NONE, LAY_DOWN, GOT_UP }

    static final double ANCHOR_HEIGHT = 0.90625;
    private static final int SLEEPING_FLAG = 0x02;

    private Vector3i known;
    private Vector3i lyingIn;

    synchronized Change read(EntityDataMap data) {
        if (data == null) {
            return Change.NONE;
        }
        Vector3i bed = data.get(EntityDataTypes.BED_POSITION);
        if (bed != null) {
            known = bed;
        }
        Byte flags = data.get(EntityDataTypes.PLAYER_FLAGS);
        if (flags == null) {
            return Change.NONE;
        }
        boolean asleep = (flags & SLEEPING_FLAG) != 0;
        if (asleep && lyingIn == null && known != null) {
            lyingIn = known;
            return Change.LAY_DOWN;
        }
        if (!asleep && lyingIn != null) {
            lyingIn = null;
            return Change.GOT_UP;
        }
        return Change.NONE;
    }

    synchronized Vector3i lyingIn() {
        return lyingIn;
    }

    synchronized void forget() {
        known = null;
        lyingIn = null;
    }
}
