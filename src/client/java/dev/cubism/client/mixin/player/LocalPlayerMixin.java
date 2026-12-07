package dev.cubism.client.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.CubeFlight;
import dev.cubism.client.InvertedView;
import dev.cubism.gravity.GravityMotion;
import dev.cubism.seam.ItemAim;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin extends LivingEntity implements ItemAim.Source {
	protected LocalPlayerMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	@Override
	public Vec3 cubism$itemEye() {
		return CubeFlight.pickEye(this, 1.0F, this.getEyePosition());
	}

	/** Inside the air frame of {@link CubeFlight}, the move of vanilla still collides in the face frame. */
	@WrapMethod(method = "move")
	private void cubism$moveFromAirFrame(MoverType moverType, Vec3 delta, Operation<Void> original) {
		if (CubeFlight.inFrame()) {
			CubeFlight.moveInFaceFrame((LocalPlayer) (Object) this, delta, turned -> original.call(moverType, turned));
		} else {
			original.call(moverType, delta);
		}
	}

	// Powered ascent/descent follows its ground-relative control frame, including during a handoff.
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 cubism$flyUpInAirFrame(Vec3 velocity, double x, double y, double z, Operation<Vec3> original) {
		// On an upside-down screen, the jump key flies up the screen.
		Vec3 change = CubeFlight.upInFrame((LocalPlayer) (Object) this, new Vec3(x, InvertedView.flipped((LocalPlayer) (Object) this) ? -y : y, z));
		return original.call(velocity, change.x, change.y, change.z);
	}

	@Inject(method = "aiStep", at = @At("TAIL"))
	private void cubism$tickFlight(CallbackInfo ci) {
		CubeFlight.tick((LocalPlayer) (Object) this);
		InvertedView.tick((LocalPlayer) (Object) this);
		dev.cubism.client.debug.DebugTrace.fall((LocalPlayer) (Object) this);
	}

	@Override
	public void turn(double xo, double yo) {
		// On an upside-down screen, the world turns the other way about both axes of the screen.
		if (InvertedView.flipped((LocalPlayer) (Object) this)) {
			xo = -xo;
			yo = -yo;
		}
		if (!CubeFlight.turn((LocalPlayer) (Object) this, xo, yo)) {
			super.turn(xo, yo);
		}
	}

	@Override
	public void moveRelative(float speed, Vec3 input) {
		LocalPlayer player = (LocalPlayer) (Object) this;
		if (InvertedView.flipped(player)) {
			// The left of the screen is the right of the look.
			input = new Vec3(-input.x, input.y, input.z);
		}
		Quaternionf space = CubeFlight.airborneMoveFrame(player);
		Vec3 push = space == null ? cubism$inputVector(input, speed, CubeFlight.moveYaw(player))
			: CubeFlight.fromFrame(space, cubism$inputVector(input, speed, CubeFlight.yawInFrame(player, space)));
		SeamLayout layout = SeamLayout.of(this.level());
		boolean ordinaryAir = !player.getAbilities().flying && !player.isFallFlying()
			&& !this.onGround() && !this.isInLiquid() && !this.onClimbable();
		double density = layout != null && ordinaryAir ? GravityMotion.airDensity(player) : 1.0;
		push = push.scale(density);
		this.setDeltaMovement(this.getDeltaMovement().add(push));
	}

	// The input vector of vanilla is private to Entity.
	@Unique
	private static Vec3 cubism$inputVector(Vec3 input, float speed, float yaw) {
		double lengthSqr = input.lengthSqr();
		if (lengthSqr < 1.0E-7) {
			return Vec3.ZERO;
		}
		Vec3 scaled = (lengthSqr > 1.0 ? input.normalize() : input).scale(speed);
		float sin = Mth.sin(yaw * Mth.DEG_TO_RAD);
		float cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
		return new Vec3(scaled.x * cos - scaled.z * sin, scaled.y, scaled.z * cos + scaled.x * sin);
	}
}
