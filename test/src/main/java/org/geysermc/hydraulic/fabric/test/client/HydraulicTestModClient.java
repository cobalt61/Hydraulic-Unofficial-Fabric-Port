package org.geysermc.hydraulic.fabric.test.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.geysermc.hydraulic.fabric.test.HydraulicTestMod;
import org.geysermc.hydraulic.fabric.test.ModEntities;

public class HydraulicTestModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModelLayerRegistry.registerModelLayer(CritterModel.LAYER, CritterModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(GolemModel.LAYER, GolemModel::createBodyLayer);

        Registry.register(
                BuiltInClientRegistries.ENTITY_RENDERER,
                Identifier.fromNamespaceAndPath(HydraulicTestMod.MOD_ID, "critter"),
                context -> new CritterRenderer<>(context, CritterModel::new)
        );
        Registry.register(
                BuiltInClientRegistries.ENTITY_RENDERER,
                Identifier.fromNamespaceAndPath(HydraulicTestMod.MOD_ID, "golem"),
                GolemRenderer::new
        );
    }
}
