package com.koudesuk.createhammerbid.data;

import net.neoforged.neoforge.data.event.GatherDataEvent;

public final class ModDataGenerators {
    private ModDataGenerators() {}

    public static void gatherData(GatherDataEvent event) {
        event.getGenerator().addProvider(
                event.includeClient() || event.includeServer(),
                new ModDataProvider(event.getGenerator().getPackOutput(), event.includeClient(), event.includeServer())
        );
    }
}
