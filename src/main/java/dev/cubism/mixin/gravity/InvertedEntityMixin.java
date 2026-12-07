package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.gravity.InvertedNether;
import it.unimi.dsi.fastutil.floats.FloatArraySet;
import it.unimi.dsi.fastutil.floats.FloatSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Above the middle of the Floor and Roof Nether, vanilla turned upside down: the ground of an entity is over it, it steps
 * down onto a lower roof as vanilla steps up onto a block, it takes fall damage from a fall up, and its eye is at the
 * same distance under the top of its body as the vanilla eye is over the bottom.
 */
@Mixin(Entity.class)
public abstract class InvertedEntityMixin {
	@Shadow public boolean verticalCollision;
	@Shadow public boolean verticalCollisionBelow;
	@Shadow public Optional<BlockPos> mainSupportingBlockPos;
	@Shadow private Level level;
	@Shadow private Vec3 position;
	@Shadow protected boolean firstTick;

	@Shadow public abstract AABB getBoundingBox();
	@Shadow public abstract float getBbHeight();
	@Shadow public abstract float getEyeHeight();
	@Shadow public abstract float maxUpStep();
	@Shadow public abstract boolean onGround();
	@Shadow public abstract void setPos(double x, double y, double z);
	@Shadow private static List<VoxelShape> collectColliders(@Nullable Entity entity, Level level, List<VoxelShape> list, AABB box) { return list; }
	@Shadow private static Vec3 collideWithShapes(Vec3 movement, AABB box, List<VoxelShape> shapes) { return movement; }

	@Unique private float cubism$heightBefore;

	@WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setOnGroundWithMovement(ZLnet/minecraft/world/phys/Vec3;)V"))
	private void cubism$groundOverhead(Entity self, boolean onGround, Vec3 moved, Operation<Void> original, @Local(argsOnly = true) Vec3 movement) {
		if (InvertedNether.inverted(self)) {
			// The field keeps its vanilla meaning: the collision was toward the ground.
			this.verticalCollisionBelow = this.verticalCollision && movement.y > 0.0;
			onGround = this.verticalCollisionBelow;
		}
		original.call(self, onGround, moved);
	}

	@WrapOperation(method = "checkSupportingBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;findSupportingBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/Optional;"))
	private Optional<BlockPos> cubism$supportOverhead(Level level, Entity entity, AABB under, Operation<Optional<BlockPos>> original) {
		// The thin box under the feet, moved to over the head.
		return original.call(level, entity, InvertedNether.inverted(entity) ? under.move(0.0, entity.getBbHeight() + 1.0E-6, 0.0) : under);
	}

	/**
	 * The block that an entity stands on, and that gives its friction, step sounds and jump, is over its head. Vanilla
	 * keeps the supporting block of a fence or wall that reaches up into the feet; a roof block reaches down into no head
	 * that way, so that case is left out.
	 */
	@Inject(method = "getOnPos(F)Lnet/minecraft/core/BlockPos;", at = @At("HEAD"), cancellable = true)
	private void cubism$onPosOverhead(float depth, CallbackInfoReturnable<BlockPos> cir) {
		Entity self = (Entity) (Object) this;
		if (!InvertedNether.inverted(self)) {
			return;
		}
		double top = this.position.y + this.getBbHeight();
		if (this.mainSupportingBlockPos.isPresent()) {
			BlockPos support = this.mainSupportingBlockPos.get();
			cir.setReturnValue(depth > 1.0E-5F ? support.atY(Mth.floor(top + depth)) : support);
		} else {
			cir.setReturnValue(BlockPos.containing(this.position.x, top + depth, this.position.z));
		}
	}

	// Vanilla counts a fall from the movement down. The move of a fall up is the same distance.
	@ModifyVariable(method = "checkFallDamage", at = @At("HEAD"), argsOnly = true)
	private double cubism$fallUp(double moved) {
		return InvertedNether.inverted((Entity) (Object) this) ? -moved : moved;
	}

	/** The step of vanilla, mirrored: a body that walks into a lower part of the roof steps down to it. */
	@Inject(method = "collide", at = @At("HEAD"), cancellable = true)
	private void cubism$stepOverhead(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
		Entity self = (Entity) (Object) this;
		float step = this.maxUpStep();
		if (step <= 0.0F || !InvertedNether.inverted(self)) {
			return;
		}
		AABB box = this.getBoundingBox();
		List<VoxelShape> entities = this.level.getEntityCollisions(self, box.expandTowards(movement));
		Vec3 moved = movement.lengthSqr() == 0.0 ? movement : Entity.collideBoundingBox(self, movement, box, this.level, entities);
		boolean blockedX = movement.x != moved.x;
		boolean blockedZ = movement.z != moved.z;
		boolean landed = movement.y != moved.y && movement.y > 0.0;
		if ((landed || this.onGround()) && (blockedX || blockedZ)) {
			AABB start = landed ? box.move(0.0, moved.y, 0.0) : box;
			AABB reach = start.expandTowards(movement.x, -step, movement.z);
			if (!landed) {
				reach = reach.expandTowards(0.0, 1.0E-5F, 0.0);
			}
			List<VoxelShape> colliders = collectColliders(self, this.level, entities, reach);
			for (float height : cubism$stepHeights(start, colliders, step, -(float) moved.y)) {
				Vec3 stepped = collideWithShapes(new Vec3(movement.x, -height, movement.z), start, colliders);
				if (stepped.horizontalDistanceSqr() > moved.horizontalDistanceSqr()) {
					cir.setReturnValue(stepped.add(0.0, start.maxY - box.maxY, 0.0));
					return;
				}
			}
		}
		cir.setReturnValue(moved);
	}

	/** The heights under the top of the box at which a collider has a face, up to the step height, from the smallest. */
	@Unique
	private static float[] cubism$stepHeights(AABB box, List<VoxelShape> colliders, float step, float skip) {
		FloatSet heights = new FloatArraySet(4);
		for (VoxelShape shape : colliders) {
			for (double y : shape.getCoords(Direction.Axis.Y)) {
				float height = (float) (box.maxY - y);
				if (height >= 0.0F && height <= step && height != skip) {
					heights.add(height);
				}
			}
		}
		float[] sorted = heights.toFloatArray();
		Arrays.sort(sorted);
		return sorted;
	}

	@ModifyReturnValue(method = "getEyeY", at = @At("RETURN"))
	private double cubism$eyeOverhead(double eye) {
		return InvertedNether.inverted((Entity) (Object) this) ? eye + this.getBbHeight() - 2.0 * this.getEyeHeight() : eye;
	}

	@ModifyReturnValue(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"))
	private Vec3 cubism$eyePositionOverhead(Vec3 eye) {
		return InvertedNether.inverted((Entity) (Object) this) ? eye.add(0.0, this.getBbHeight() - 2.0 * this.getEyeHeight(), 0.0) : eye;
	}

	@Inject(method = "refreshDimensions", at = @At("HEAD"))
	private void cubism$rememberHeight(CallbackInfo ci) {
		this.cubism$heightBefore = this.getBbHeight();
	}

	/**
	 * A player that crouches or stands up under the roof keeps the top of its body at the roof, as vanilla keeps the
	 * feet on the ground. Vanilla moves a grown mob out of the blocks itself. A body loaded from disk had its size
	 * already, so the first tick is left alone.
	 */
	@Inject(method = "refreshDimensions", at = @At("TAIL"))
	private void cubism$keepTopAtRoof(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		float shrink = this.cubism$heightBefore - this.getBbHeight();
		if (shrink != 0.0F && !this.firstTick && self instanceof Player && InvertedNether.inverted(self)) {
			this.setPos(this.position.x, this.position.y + shrink, this.position.z);
		}
	}
}
