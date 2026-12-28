package com.teamping;

import net.minecraft.util.Identifier;

public final class TeamPing {
    public static final String MOD_ID = "teamping";

    private TeamPing() {}

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }
}
