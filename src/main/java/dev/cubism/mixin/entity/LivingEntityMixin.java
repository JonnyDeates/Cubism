package dev.cubism.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.cubism.gravity.GravityMotion;
import dev.cubism.gravity.InvertedNether;
import dev.cubism.seam.SeamContact;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity {
	/** The gravity of this travel, as vanilla works it out after the slow falling. */
	@Unique private double cubism$travelGravity;

	public LivingEntityMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	// The friction of the ground past the wedge is the friction of the block across the seam (see SeamContact).
	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState cubism$frictionAcrossSeam(Level level, BlockPos pos, Operation<BlockState> original) {
		return SeamContact.acting(level, pos, original.call(level, pos));
	}

	/** A mob sees a target across a seam along the ray that the seam rendering shows, through the blocks of both faces. */
	@Inject(method = "hasLineOfSight", at = @At("HEAD"), cancellable = true)
	private void cubism$lineOfSightAcrossSeams(Entity target, CallbackInfoReturnable<Boolean> cir) {
		SeamLayout layout = target.level() == this.level() ? SeamLayout.of(this.level()) : null;
		int[] m = layout == null ? null : SeamInteraction.regionMotion(layout, target.getX(), target.getZ(), this.getX(), this.getZ());
		if (m == null) {
			return;
		}
		Vec3 from = new Vec3(this.getX(), this.getEyeY(), this.getZ());
		Vec3 to = SeamInteraction.move(m, new Vec3(target.getX(), target.getEyeY(), target.getZ()));
		cir.setReturnValue(
			to.distanceTo(from) <= 128.0
				&& SeamInteraction.clip(this.level(), layout, new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS
		);
	}

	// The knockback points away from where the attacker shows, also when it is stored in another face region.
	@ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/DamageSource;getSourcePosition()Lnet/minecraft/world/phys/Vec3;"))
	private @Nullable Vec3 cubism$sourceInOwnRegion(@Nullable Vec3 source) {
		SeamLayout layout = source == null ? null : SeamLayout.of(this.level());
		return layout == null ? source : SeamInteraction.intoRegionOf(layout, source, this.getX(), this.getZ());
	}

	/**
	 * Falling is motion along gravity, including after a crossing where storage Y can have changed sign. Travel reads
	 * this flag for slow falling and for the sinking in fluids. The gravity of the tick follows from it as in vanilla,
	 * and the handlers below read it here, as the locals of travel have no names outside the development game.
	 */
	@ModifyVariable(method = "travel", at = @At("STORE"))
	private boolean cubism$fallingAlongGravity(boolean falling) {
		Vec3 pull = GravityMotion.pull(this);
		boolean along = pull == null ? falling : this.getDeltaMovement().dot(pull) >= 0.0;
		double gravity = this.getGravity();
		this.cubism$travelGravity = along && ((LivingEntity) (Object) this).hasEffect(MobEffects.SLOW_FALLING) ? Math.min(gravity, 0.01) : gravity;
		return along;
	}

	/**
	 * Drift first, then kick: vanilla's travel order is a symplectic step when vacuum drag is one. Travel subtracts its
	 * own gravity from the vertical part next, so that part gets the gravity back and the vertical pull instead.
	 */
	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;handleRelativeFrictionAndCalculateMovement(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 cubism$physicalMovement(LivingEntity self, Vec3 input, float friction, Operation<Vec3> original,
		@Share("acceleration") LocalRef<Vec3> shared, @Share("movement") LocalRef<Vec3> sharedMovement, @Share("blockFriction") LocalFloatRef blockFriction) {
		// Travel took the block friction while the entity still stood, so the takeoff tick keeps it.
		blockFriction.set(this.onGround() ? friction : 1.0F);
		Vec3 movement = original.call(self, input, friction);
		double gravity = this.cubism$travelGravity;
		Vec3 pull = self.hasEffect(MobEffects.LEVITATION) || self instanceof Player player && player.getAbilities().flying
			? null : GravityMotion.acceleration(this, gravity);
		if (pull == null) {
			return movement;
		}
		pull = GravityMotion.supported(this, pull, movement);
		shared.set(pull);
		sharedMovement.set(movement.add(pull.x, 0.0, pull.z));
		return movement.add(pull.x, pull.y + gravity, pull.z);
	}

	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V", ordinal = 3))
	private void cubism$physicalAirDrag(LivingEntity self, double x, double y, double z, Operation<Void> original,
		@Share("acceleration") LocalRef<Vec3> shared, @Share("movement") LocalRef<Vec3> sharedMovement, @Share("blockFriction") LocalFloatRef sharedFriction) {
		Vec3 pull = shared.get();
		if (pull == null || this.onGround()) {
			original.call(self, x, y, z);
		} else {
			// On the takeoff tick blockFriction still belongs to the supporting face. Folding it into gravity-frame
			// drag transferred normal jump lift into horizontal speed, driving sprint jumps into the obstacle.
			float airDrag = 0.91F;
			float blockFriction = sharedFriction.get();
			float verticalFriction = self instanceof FlyingAnimal ? airDrag : 0.98F;
			// Vanilla scaled the vertical part by the drag of a flying animal times the block friction.
			double movementY = y / (self instanceof FlyingAnimal ? blockFriction * airDrag : verticalFriction);
			Vec3 movement = sharedMovement.get();
			Vec3 contact = new Vec3(movement.x * blockFriction, movementY, movement.z * blockFriction);
			double density = GravityMotion.airDensity(this);
			Vec3 dragged = GravityMotion.drag(contact, GravityMotion.pull(this), Math.pow(airDrag, density), Math.pow(verticalFriction, density));
			original.call(self, dragged.x, dragged.y, dragged.z);
		}
	}

	/** Gravity and lift act along physical up. The strength is the field's, which can differ from vanilla's in space. */
	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;", ordinal = 1))
	private Vec3 cubism$glidePull(Vec3 movement, double x, double y, double z, Operation<Vec3> original) {
		double gravity = this.cubism$travelGravity;
		Vec3 pull = gravity == 0.0 ? null : GravityMotion.acceleration(this, gravity);
		return pull == null || pull.lengthSqr() < 1.0E-16 ? original.call(movement, x, y, z)
			: movement.subtract(pull.scale(y / gravity));
	}

	/** Wings require air for lift, steering and drag. In vacuum they follow the same kick-drift orbit as a projectile. */
	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", ordinal = 6))
	private void cubism$glideAtmosphere(LivingEntity self, Vec3 glided, Operation<Void> original) {
		double density = GravityMotion.airDensity(this);
		Vec3 acceleration = density < 1.0 ? GravityMotion.acceleration(this, this.cubism$travelGravity) : null;
		if (acceleration == null) {
			original.call(self, glided);
			return;
		}
		// The glide starts from the velocity that is still set.
		Vec3 ballistic = this.getDeltaMovement().add(acceleration);
		original.call(self, density == 0.0 ? ballistic : ballistic.lerp(glided, density));
	}

	/** Snapping small storage-axis components to zero bends a ballistic path near its apex. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V", ordinal = 0))
	private void cubism$keepAirMomentum(LivingEntity self, double x, double y, double z, Operation<Void> original) {
		if (!this.onGround() && !self.isInLiquid() && !self.onClimbable() && SeamLayout.of(this.level()) != null) {
			// The velocity is still the one that vanilla snapped.
			Vec3 movement = self.getDeltaMovement();
			original.call(self, movement.x, movement.y, movement.z);
		} else {
			original.call(self, x, y, z);
		}
	}

	// Vanilla sets the jump power as the vertical speed.
	@WrapOperation(method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V"))
	private void cubism$jumpAlongUp(LivingEntity self, double x, double y, double z, Operation<Void> original) {
		Vec3 pull = GravityMotion.pull(this);
		// A grounded jump pushes away from the supporting collision face, preserving tangential momentum.
		// Tilting this impulse with gravity launched the body into uphill blocks before its feet cleared them.
		if (pull == null || this.onGround()) {
			// Above the middle of the Floor and Roof Nether the ground is the roof overhead, so the jump goes down.
			original.call(self, x, InvertedNether.inverted(this) ? -y : y, z);
		} else {
			Vec3 jumped = GravityMotion.jump(this.getDeltaMovement(), y, pull);
			original.call(self, jumped.x, jumped.y, jumped.z);
		}
	}


	/** Grounded sprint follows the supporting surface; a gravity-tangent boost was pushing uphill jumps into it. */
	@WrapOperation(method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void cubism$sprintJump(LivingEntity self, Vec3 impulse, Operation<Void> original) {
		Vec3 down = GravityMotion.pull(this);
		if (down != null && down.lengthSqr() >= 1.0E-16) {
			Vec3 look = self.getLookAngle();
			Vec3 tangent = look.subtract(down.scale(look.dot(down) / down.lengthSqr()));
			if (tangent.lengthSqr() < 1.0E-4) {
				tangent = impulse.subtract(down.scale(impulse.dot(down) / down.lengthSqr()));
			}
			if (this.onGround()) {
				tangent = new Vec3(tangent.x, 0.0, tangent.z);
			}
			if (tangent.lengthSqr() >= 1.0E-4) {
				impulse = tangent.normalize().scale(impulse.length());
			}
		}
		original.call(self, impulse);
	}

	/** Fluid drag and its small sinking impulse keep their vanilla strength, directed along the same field. */
	@WrapMethod(method = "getFluidFallingAdjustedMovement")
	private Vec3 cubism$fluidPull(double gravity, boolean falling, Vec3 movement, Operation<Vec3> original) {
		Vec3 pull = GravityMotion.pull(this);
		Vec3 adjusted = original.call(gravity, pull == null ? falling : movement.dot(pull) >= 0.0, movement);
		return pull == null ? adjusted : movement.subtract(pull.scale(adjusted.y - movement.y));
	}

	// The sinking in lava, the first add of travel.
	@WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;", ordinal = 0))
	private Vec3 cubism$lavaPull(Vec3 movement, double x, double y, double z, Operation<Vec3> original) {
		Vec3 pull = GravityMotion.pull(this);
		return pull == null ? original.call(movement, x, y, z) : movement.subtract(pull.scale(y));
	}
}
