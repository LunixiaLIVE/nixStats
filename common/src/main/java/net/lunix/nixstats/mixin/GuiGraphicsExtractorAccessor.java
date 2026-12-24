package net.lunix.nixstats.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 26.4 moved the mouse position into GuiGraphicsExtractor (final fields) and dropped it from
 * Screen.extractRenderState. The config screen draws its panel scaled, so it swaps in the
 * virtual (scaled) mouse position while vanilla widgets render, then restores it.
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {

    @Mutable
    @Accessor("mouseX")
    void nixstats$setMouseX(int x);

    @Mutable
    @Accessor("mouseY")
    void nixstats$setMouseY(int y);
}
