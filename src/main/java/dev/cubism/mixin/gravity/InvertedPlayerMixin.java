package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sneaking at the edge of the roof and the room to stand up, above the middle of the Floor and Roof Nether. */
@Mixin(Player.class)
public abstract class InvertedPlayerMixin extends LivingEntity {
	protected InvertedPlayerMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	// A body under the roof keeps the top of its box at the roof when its pose changes, see InvertedEntityMixin.
	@WrapOperation(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityDimensions;makeBoundingBox(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/AABB;"))
	private AABB cubism$fitUnderRoof(EntityDimensions dimensions, Vec3 position, Operation<AABB> original) {
		return original.call(dimensions, InvertedNether.inverted(this) ? position.add(0.0, this.getBbHeight() - dimensions.height(), 0.0) : position);
	}

	// Vanilla backs off from an edge only for a move that is not up. Under the roof, the move is checked mirrored.
	@ModifyVariable(method = "maybeBackOffFromEdge", at = @At("HEAD"), argsOnly = true)
	private Vec3 cubism$mirrorEdgeMove(Vec3 movement) {
		return InvertedNether.inverted(this) ? new Vec3(movement.x, -movement.y, movement.z) : movement;
	}

	@ModifyReturnValue(method = "maybeBackOffFromEdge", at = @At("RETURN"))
	private Vec3 cubism$unmirrorEdgeMove(Vec3 movement) {
		return InvertedNether.inverted(this) ? new Vec3(movement.x, -movement.y, movement.z) : movement;
	}

	// The room to fall is over the head.
	@Inject(method = "canFallAtLeast", at = @At("HEAD"), cancellable = true)
	private void cubism$fallUpAtLeast(double x, double z, float distance, CallbackInfoReturnable<Boolean> cir) {
		if (InvertedNether.inverted(this)) {
			AABB box = this.getBoundingBox();
			cir.setReturnValue(this.level().noCollision(this, new AABB(box.minX + x, box.maxY, box.minZ + z, box.maxX + x, box.maxY + distance + 1.0E-5F, box.maxZ + z)));
		}
	}
}
