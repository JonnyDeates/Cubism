package dev.cubism.mixin.entity;

import dev.cubism.cube.SeamLayout;
import dev.cubism.gravity.GravityMotion;
import dev.cubism.seam.SeamCrossing;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A cart on its way across an edge moves along the gap there in place of the minecart physics (SeamCrossing.guideAcross).
 * Both parts of vanilla rail acceleration use the local ground-normal strength (SeamCrossing.slopePull).
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin extends Entity {
	/** Less than this part of a tick left on arrival is not worth a run of the physics, which scales the speed by its inverse. */
	@Unique private static final double MIN_REST = 0.25;
	@Unique private static final double SLIDE_SPEED = 0.0078125;

	/** The part of this tick that the physics moves a guided cart that got to the rail, else -1. */
	@Unique private double cubism$rest = -1.0;

	protected AbstractMinecartMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	/**
	 * Track speed limits must not clip a free body's sideways orbital velocity in vacuum. The limit is the first local,
	 * as NeoForge reads it off the ground from its own getter and not from getMaxSpeed.
	 */
	@ModifyVariable(method = "comeOffTrack", at = @At("STORE"), ordinal = 0)
	private double cubism$vacuumSpeed(double speed) {
		return !this.onGround() && GravityMotion.airDensity(this) == 0.0 ? Double.MAX_VALUE : speed;
	}

	/**
	 * The air drag off the rails fades in vacuum, as for items and projectiles (AirDragMixin). The second scale is the
	 * drag: NeoForge reads it from a getter, so it is not a constant there.
	 */
	@ModifyArg(method = "comeOffTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;", ordinal = 1))
	private double cubism$atmosphericDrag(double drag) {
		return GravityMotion.airDrag(this, drag);
	}

	/** The minecart physics of the server runs from the gravity after the portal to the fluid push. */
	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;handlePortal()V", shift = At.Shift.AFTER), cancellable = true)
	private void cubism$guideAcross(CallbackInfo ci) {
		AbstractMinecart self = (AbstractMinecart) (Object) this;
		double rest = this.level().isClientSide() ? -1.0 : SeamCrossing.guideAcross(self);
		if (rest < 0.0) {
			return;
		}
		if (rest >= MIN_REST) {
			// The rest of the tick goes along the rail at the part of the speed that is left, which then comes back.
			this.cubism$rest = rest;
			self.setDeltaMovement(self.getDeltaMovement().scale(rest));
			return;
		}
		// The end of the vanilla tick after the physics.
		this.updateInWaterStateAndDoFluidPushing();
		if (this.isInLava()) {
			this.lavaHurt();
			this.fallDistance *= 0.5F;
		}
		this.firstTick = false;
		ci.cancel();
	}

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;updateInWaterStateAndDoFluidPushing()Z"))
	private void cubism$restoreSpeed(CallbackInfo ci) {
		if (this.cubism$rest > 0.0) {
			this.setDeltaMovement(this.getDeltaMovement().scale(1.0 / this.cubism$rest));
			this.cubism$rest = -1.0;
		}
	}

	// The slide speed is the fourth double local, after the position. NeoForge reads it from a getter, so it is not a
	// constant there. The store in water scales a zero and stays zero.
	@ModifyVariable(method = "moveAlongTrack", at = @At("STORE"), ordinal = 3)
	private double cubism$noStraightSlide(double slideSpeed) {
		return this.cubism$railGravity() != null ? 0.0 : slideSpeed;
	}

	/**
	 * Vanilla's height-change term accelerates downhill travel and brakes uphill travel in addition to its initial
	 * slide impulse. Ground-normal gravity agrees with that slope: scale the term instead of deleting it everywhere.
	 */
	@ModifyConstant(method = "moveAlongTrack", require = 1, constant = @Constant(doubleValue = 0.05))
	private double cubism$scaledHeightChange(double rate) {
		Vec3 pull = this.cubism$railGravity();
		return pull == null ? rate : rate * -pull.y;
	}

	@Unique
	private @Nullable Vec3 cubism$railGravity() {
		SeamLayout layout = SeamLayout.of(this.level());
		if (layout == null) {
			return null;
		}
		Vec3 center = this.getBoundingBox().getCenter();
		return layout.gravity.accelerationAt(center.x, center.y, center.z);
	}

	/** Before vanilla reads the speed: it keeps the speed in a local and sets it back after the slope. */
	@Inject(method = "moveAlongTrack", at = @At("HEAD"))
	private void cubism$turnedSlide(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (!(state.getBlock() instanceof BaseRailBlock rail)) {
			return;
		}
		Vec3 pull = SeamCrossing.slopePull((AbstractMinecart) (Object) this, state.getValue(rail.getShapeProperty()), this.isInWater() ? SLIDE_SPEED * 0.2 : SLIDE_SPEED);
		if (pull != null) {
			this.setDeltaMovement(this.getDeltaMovement().add(pull));
		}
	}
}
