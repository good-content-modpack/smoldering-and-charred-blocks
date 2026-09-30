package com.bettercontent.betterwildfirefixture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod("fire_fixture")
public final class FixtureMod {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "fire_fixture");

    static {
        BLOCKS.register("violet_wood", () -> new Block(BlockBehaviour.Properties.of().strength(2.0f)) {
            @Override public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
                return 25;
            }
        });
    }

    public FixtureMod() { BLOCKS.register(FMLJavaModLoadingContext.get().getModEventBus()); }
}
