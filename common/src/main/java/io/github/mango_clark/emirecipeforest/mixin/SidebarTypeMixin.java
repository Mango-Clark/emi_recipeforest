package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.config.SidebarType;
import org.spongepowered.asm.mixin.Mixin;

/** Triggers the enum extension before EMI reads its sidebar configuration. */
@Mixin(value = SidebarType.class, remap = false)
public abstract class SidebarTypeMixin {
}
