package com.lime.backpacks.client;

import net.minecraft.resources.Identifier;

public interface LanternSwingRenderState {
    Identifier limesbackpacks$getLanternSprite();

    void limesbackpacks$setLanternSprite(Identifier sprite);

    LanternSwing.Pose limesbackpacks$getLanternPose();

    void limesbackpacks$setLanternPose(LanternSwing.Pose pose);

    boolean limesbackpacks$replaceDarkLanternFaces();

    void limesbackpacks$setReplaceDarkLanternFaces(boolean replace);
}
