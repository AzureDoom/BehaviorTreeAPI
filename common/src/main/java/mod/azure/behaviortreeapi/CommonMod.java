package mod.azure.behaviortreeapi;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public class CommonMod {
    public static final String MOD_ID = "behaviortreeapi";

    public static final TagKey<Block> DANGER_BLOCKS = TagKey.create(
            Registries.BLOCK,
            CommonMod.modResource("danger_blocks")
    );

    public static final TagKey<Fluid> DANGER_FLUIDS = TagKey.create(
            Registries.FLUID,
            CommonMod.modResource("danger_fluids")
    );

    public static final TagKey<EntityType<?>> DANGER_ENTITIES = TagKey.create(
            Registries.ENTITY_TYPE,
            CommonMod.modResource("danger_entities")
    );

    public static final ResourceLocation modResource(String name) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
    }
}
