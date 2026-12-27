package com.goodcontent.smolderingblocks;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class FireBlocks {
    public enum Shape {
        GROUND, SOLID, LEAVES, SLAB, STAIRS, FENCE, FENCE_GATE, DOOR, TRAPDOOR, PLANT;

        String registryPath(boolean smoldering) {
            return (smoldering ? "smoldering_" : "burnt_") + name().toLowerCase(Locale.ROOT);
        }
    }

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BetterContentFire.ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BetterContentFire.ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BetterContentFire.ID);
    private static final Map<Shape, RegistryObject<Block>> SMOLDERING = new EnumMap<>(Shape.class);
    private static final Map<Shape, RegistryObject<Block>> BURNT = new EnumMap<>(Shape.class);

    static {
        for (Shape shape : Shape.values()) {
            register(shape, true);
            register(shape, false);
        }
    }

    public static final RegistryObject<Block> REMNANT = BLOCKS.register("source_remnant", RemnantBlock::new);
    public static final RegistryObject<BlockEntityType<RemnantMemory>> REMNANT_MEMORY = BLOCK_ENTITIES.register(
            "source_remnant", () -> BlockEntityType.Builder.of(RemnantMemory::new, REMNANT.get()).build(null));

    public static final RegistryObject<BlockEntityType<GroundMemory>> GROUND_MEMORY = BLOCK_ENTITIES.register(
            "ground_memory", () -> BlockEntityType.Builder.of(GroundMemory::new,
                    SMOLDERING.get(Shape.GROUND).get(), BURNT.get(Shape.GROUND).get()).build(null));

    private static void register(Shape shape, boolean smoldering) {
        String name = shape.registryPath(smoldering);
        RegistryObject<Block> registered = BLOCKS.register(name, () -> create(shape, smoldering));
        (smoldering ? SMOLDERING : BURNT).put(shape, registered);
        ITEMS.register(name, () -> new BlockItem(registered.get(), new Item.Properties()));
    }

    private static Block create(Shape shape, boolean smoldering) {
        return switch (shape) {
            case GROUND -> new GroundBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.DIRT).randomTicks());
            case SOLID -> new ScorchedBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS));
            case LEAVES -> new ScorchedLeavesBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_LEAVES));
            case SLAB -> new ScorchedSlabBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_SLAB));
            case STAIRS -> new ScorchedStairBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_STAIRS));
            case FENCE -> new ScorchedFenceBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_FENCE));
            case FENCE_GATE -> new ScorchedFenceGateBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_FENCE_GATE));
            case DOOR -> new ScorchedDoorBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_DOOR));
            case TRAPDOOR -> new ScorchedTrapDoorBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.OAK_TRAPDOOR));
            case PLANT -> new ScorchedPlantBlock(smoldering, BlockBehaviour.Properties.copy(Blocks.POPPY));
        };
    }

    public static Block block(Shape shape, boolean smoldering) {
        return (smoldering ? SMOLDERING : BURNT).get(shape).get();
    }

    public static boolean isScorched(Block block) {
        for (Shape shape : Shape.values()) {
            if (SMOLDERING.get(shape).get() == block || BURNT.get(shape).get() == block) return true;
        }
        return false;
    }

    private FireBlocks() {}
}
