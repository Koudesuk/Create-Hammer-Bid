package com.koudesuk.createhammerbid.client;

import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;

public class GlassCasingCTBehaviour extends EncasedCTBehaviour {
    public GlassCasingCTBehaviour(CTSpriteShiftEntry shift) {
        super(shift);
    }

    @Override
    public boolean buildContextForOccludedDirections() {
        // Double-sided glass models have back-facing quads whose directions are normally culled from CT data.
        return true;
    }
}
