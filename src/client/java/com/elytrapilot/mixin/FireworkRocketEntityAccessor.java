package com.elytrapilot.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.OptionalInt;

@Mixin(FireworkRocketEntity.class)
public interface FireworkRocketEntityAccessor {
	@Accessor("DATA_ATTACHED_TO_TARGET")
	static EntityDataAccessor<OptionalInt> elytrapilot$getAttachedTargetData() {
		throw new AssertionError();
	}

	@Accessor("attachedToEntity")
	LivingEntity elytrapilot$getAttachedToEntity();

	@Accessor("life")
	int elytrapilot$getLife();

	@Accessor("lifetime")
	int elytrapilot$getLifetime();
}
