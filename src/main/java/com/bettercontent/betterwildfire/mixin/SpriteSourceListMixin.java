package com.bettercontent.betterwildfire.mixin;

import com.bettercontent.betterwildfire.CharredSpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Mojmap 1.20.1 calls the atlas definition loader SpriteResourceLoader. */
@Mixin(SpriteResourceLoader.class)
public abstract class SpriteSourceListMixin {
    @Shadow @Final private List<SpriteSource> sources;

    @Inject(method = "load", at = @At("RETURN"))
    private static void betterWildfire$appendCharredSource(ResourceManager manager, ResourceLocation atlas,
            CallbackInfoReturnable<SpriteResourceLoader> callback) {
        if (atlas.equals(new ResourceLocation("minecraft", "blocks"))) {
            ((SpriteSourceListMixin) (Object) callback.getReturnValue()).sources.add(new CharredSpriteSource());
        }
    }
}
