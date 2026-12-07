package dev.cubism.mixin.tracking;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.seam.ItemAim;
import dev.cubism.seam.SeamCrossing;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.gravity.GravityEntityAccess;
import dev.cubism.gravity.InvertedNether;
import dev.cubism.cube.SeamLayout;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


/**
 * The movement check treats world Y as the vertical axis: it ignores errors on Y and reads Y for jumps.
 * These handlers move both rules to the local vertical axis of the player.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
	/** Minimum reach of a crossing, extended by already-known motion at orbital speeds. */
	@Unique private static final double MAX_CROSSING_MOVE = 32.0;

	@Shadow public ServerPlayer player;
	@Shadow private double lastGoodX;
	@Shadow private double lastGoodY;
	@Shadow private double lastGoodZ;
	@Shadow private double firstGoodX;
	@Shadow private double firstGoodY;
	@Shadow private double firstGoodZ;

	@Unique private ServerPlayer cubism$motionPlayer;
	@Unique private ServerLevel cubism$motionLevel;
	@Unique private double cubism$stepSpeedSqr;

	/** Server players do not simulate travel; their proxy velocity is damped before movement packets are checked. */
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V"))
	private void cubism$rememberImpulse(ServerPlayer player, Operation<Void> original) {
		this.cubism$motionPlayer = player;
		this.cubism$motionLevel = player.serverLevel();
		this.cubism$stepSpeedSqr = player.getDeltaMovement().lengthSqr();
		original.call(player);
	}

	// Vanilla forgets a fall when the player moves up. Under the roof of the Floor and Roof Nether, moving up is the fall.
	@WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetFallDistance()V"))
	private void cubism$keepFallUp(ServerPlayer player, Operation<Void> original) {
		if (!InvertedNether.inverted(player)) {
			original.call(player);
		}
	}

	/** Keep accepted motion and server impulses valid through launch, orbit and reentry. */
	@ModifyExpressionValue(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D", ordinal = 0))
	private double cubism$orbitalPlayerSpeed(double speed) {
		return cubism$planetaryFlight(this.player) ? cubism$includingAcceptedMove(this.cubism$movementSpeedSqr(this.player, speed),
			this.lastGoodX - this.firstGoodX, this.lastGoodY - this.firstGoodY, this.lastGoodZ - this.firstGoodZ) : speed;
	}

	@ModifyExpressionValue(method = "handleMoveVehicle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D", ordinal = 0))
	private double cubism$orbitalVehicleSpeed(double speed) {
		// The vehicle that vanilla checks.
		Entity vehicle = this.player.getRootVehicle();
		return cubism$planetaryFlight(vehicle) ? cubism$includingAcceptedMove(this.cubism$movementSpeedSqr(vehicle, speed),
			this.vehicleLastGoodX - this.vehicleFirstGoodX, this.vehicleLastGoodY - this.vehicleFirstGoodY,
			this.vehicleLastGoodZ - this.vehicleFirstGoodZ) : speed;
	}

	/** firstGood is a server-tick origin: more than one client tick can have been accepted since that snapshot. */
	@Unique
	private static double cubism$includingAcceptedMove(double speedSqr, double dx, double dy, double dz) {
		double reach = Math.sqrt(speedSqr) + Math.sqrt(dx * dx + dy * dy + dz * dz);
		return reach * reach;
	}

	@Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
	private void cubism$clearImpulse(CallbackInfo ci) {
		this.cubism$motionPlayer = null;
	}

	@Unique
	private double cubism$movementSpeedSqr(Entity entity, double speed) {
		if (!cubism$planetaryFlight(entity)) {
			return speed;
		}
		// getKnownMovement is recorded only after the previous move passed vanilla's speed and collision checks.
		speed = Math.max(speed, entity.getKnownMovement().lengthSqr());
		return entity == this.cubism$motionPlayer && entity.level() == this.cubism$motionLevel
			? Math.max(speed, this.cubism$stepSpeedSqr) : speed;
	}

	@Unique
	private static boolean cubism$planetaryFlight(Entity entity) {
		SeamLayout layout = SeamLayout.of(entity.level());
		return !entity.onGround() && layout != null && layout.hasSpace()
			&& layout.regionAt(entity.getBlockX(), entity.getBlockZ()) >= 0;
	}

	/** A bucket, boat or lily pad aims from the eye that the client sent for this use. */
	@WrapOperation(method = "handleUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItem(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
	private InteractionResult cubism$useFromCameraEye(ServerPlayerGameMode gameMode, ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
		Operation<InteractionResult> original, @Local(argsOnly = true) ServerboundUseItemPacket packet) {
		return ItemAim.use(player, packet.getSequence(), () -> original.call(gameMode, player, level, stack, hand));
	}

	/**
	 * A player crosses a diagonal on its own client. The first movement in the new face region makes the same crossing
	 * here, so the rest of the check sees a short move.
	 */
	@WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;updateAwaitingTeleport()Z"))
	private boolean cubism$followClientCrossing(
		ServerGamePacketListenerImpl listener, Operation<Boolean> original, @Local(argsOnly = true) ServerboundMovePlayerPacket packet
	) {
		if (original.call(listener)) {
			return true;
		}
		this.cubism$followClientCrossing(packet.getX(this.player.getX()), packet.getY(this.player.getY()), packet.getZ(this.player.getZ()));
		return false;
	}

	@Unique
	private void cubism$followClientCrossing(double requestedX, double requestedY, double requestedZ) {
		SeamLayout layout = SeamLayout.of(this.player.level());
		if (layout == null || this.player.isPassenger()) {
			return;
		}
		int face = SeamInteraction.regionFace(layout, this.player.getX(), this.player.getZ());
		int toFace = SeamInteraction.regionFace(layout, requestedX, requestedZ);
		if (face < 0 || toFace < 0 || face == toFace) {
			return;
		}
		SeamCrossing.Turned turned = SeamCrossing.turned(layout, this.player, toFace);
		double reach = this.cubism$crossingReach(this.player);
		if (turned.position().distanceToSqr(requestedX, requestedY, requestedZ) > reach * reach) {
			return;
		}
		if (toFace == SeamLayout.SPACE) {
			((GravityEntityAccess) this.player).cubism$setSpaceFace(face);
		}
		Vec3 position = turned.position();
		this.player.absMoveTo(position.x, position.y, position.z, turned.yRot(), turned.xRot());
		this.player.setDeltaMovement(turned.velocity());
		this.firstGoodX = this.lastGoodX = position.x;
		this.firstGoodY = this.lastGoodY = position.y;
		this.firstGoodZ = this.lastGoodZ = position.z;
	}

	@Shadow private double vehicleFirstGoodX;
	@Shadow private double vehicleFirstGoodY;
	@Shadow private double vehicleFirstGoodZ;
	@Shadow private double vehicleLastGoodX;
	@Shadow private double vehicleLastGoodY;
	@Shadow private double vehicleLastGoodZ;

	/** The vehicle that a player steers crosses on that client too, and the server follows the same way. */
	@Inject(method = "handleMoveVehicle", at = @At("HEAD"))
	private void cubism$followClientVehicleCrossing(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
		SeamLayout layout = SeamLayout.of(this.player.level());
		Entity vehicle = this.player.getRootVehicle();
		if (layout == null || vehicle == this.player || SeamCrossing.ridden(vehicle) != this.player) {
			return;
		}
		Vec3 requested = new Vec3(packet.getX(), packet.getY(), packet.getZ());
		int face = SeamInteraction.regionFace(layout, vehicle.getX(), vehicle.getZ());
		int toFace = SeamInteraction.regionFace(layout, requested.x, requested.z);
		if (face < 0 || toFace < 0 || face == toFace) {
			return;
		}
		SeamCrossing.Turned turned = SeamCrossing.turned(layout, vehicle, toFace);
		double reach = this.cubism$crossingReach(vehicle);
		if (turned.position().distanceToSqr(requested) > reach * reach) {
			return;
		}
		if (toFace == SeamLayout.SPACE) {
			((GravityEntityAccess) vehicle).cubism$setSpaceFace(face);
		}
		Vec3 position = turned.position();
		vehicle.absMoveTo(position.x, position.y, position.z, turned.yRot(), turned.xRot());
		vehicle.setDeltaMovement(turned.velocity());
		this.vehicleFirstGoodX = this.vehicleLastGoodX = position.x;
		this.vehicleFirstGoodY = this.vehicleLastGoodY = position.y;
		this.vehicleFirstGoodZ = this.vehicleLastGoodZ = position.z;
		vehicle.positionRider(this.player);
	}

	/** Account for an already-known orbital/escape velocity; normal movement checks still run after the handoff. */
	@Unique
	private double cubism$crossingReach(Entity entity) {
		return Math.max(MAX_CROSSING_MOVE, Math.sqrt(this.cubism$movementSpeedSqr(entity, entity.getDeltaMovement().lengthSqr())) * 2.0 + 1.0);
	}

	/**
	 * Near a diagonal, the blocks under a player can belong to the next face, where the storage holds only cleared
	 * air. Collision reads those blocks from their owner, so this check must count them too. In space, vanilla's
	 * floating detector is inapplicable: a valid orbit need never descend along storage Y. Above the middle of the
	 * Floor and Roof Nether a fall goes up, which the detector takes for flight.
	 */
	@Inject(method = "noBlocksAround", at = @At("RETURN"), cancellable = true)
	private void cubism$blocksAcrossSeam(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && InvertedNether.inverted(entity)) {
			cir.setReturnValue(false);
			return;
		}
		SeamLayout layout = SeamLayout.of(entity.level());
		if (cir.getReturnValueZ() && layout != null) {
			if (layout.regionAt(entity.getBlockX(), entity.getBlockZ()) == SeamLayout.SPACE) {
				cir.setReturnValue(false);
				return;
			}
			AABB box = entity.getBoundingBox().inflate(0.0625).expandTowards(0.0, -0.55, 0.0);
			cir.setReturnValue(entity.level().noBlockCollision(entity, box));
		}
	}
}
