package dev.cubism.client.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.CrossingCarts;
import dev.cubism.client.CubeFlight;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.debug.LoadTrace;
import dev.cubism.seam.SeamCrossing;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A move across a seam is too far to interpolate: vanilla puts the old position of the player on the new one, and
 * eases another entity through the void between the regions. Here the old position goes through the same face
 * motion, and the entity moves on smoothly in the new region.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	/** A seam crossing moves the entity less than this far from where the face motion puts it, in blocks. */
	@Unique private static final double MAX_CROSSING_JUMP = 8.0;
	/** Where the player was and its old position before a position packet, which sets the old position first. */
	@Unique private static Vec3 cubism$playerBefore = Vec3.ZERO;
	@Unique private static Vec3 cubism$playerOldBefore = Vec3.ZERO;

	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void cubism$traceLogin(CallbackInfo ci) {
		LoadTrace.event("client: login packet handled");
	}

	/** Vanilla runs the handler again on the main thread. The first run, on the network thread, does not reach the end. */
	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
	private void cubism$countChunk(CallbackInfo ci) {
		LoadTraceClient.CHUNK_PACKETS.incrementAndGet();
	}

	@Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V", shift = At.Shift.AFTER))
	private void cubism$traceMovePlayer(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		cubism$playerBefore = player.position();
		cubism$playerOldBefore = new Vec3(player.xo, player.yo, player.zo);
		if (LoadTrace.active()) {
			LoadTrace.event("client: player position packet " + new Vec3(packet.getX(), packet.getY(), packet.getZ()) + " passenger=" + player.isPassenger());
		}
	}

	@Inject(method = "handleTeleportEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V", shift = At.Shift.AFTER))
	private void cubism$traceTeleportEntity(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
		if (LoadTrace.active()) {
			LoadTrace.event("client: teleport entity " + packet.getId() + " to " + new Vec3(packet.getX(), packet.getY(), packet.getZ()));
		}
	}

	@WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setPos(DDD)V"))
	private void cubism$carryPlayerOldPosition(Player player, double x, double y, double z, Operation<Void> original) {
		original.call(player, x, y, z);
		CrossingCarts.Carried carried = cubism$carried(player, cubism$playerBefore, cubism$playerOldBefore);
		if (carried != null) {
			cubism$setOldPosition(player, carried.old());
		}
	}

	/**
	 * Puts an entity back where it was, carried into the new region, and eases it to where the server put it, as vanilla
	 * eases an ordinary move. A minecart goes from the rail before an edge to the rail across it, a block or two along
	 * the curve, and its client lags behind the server: the snap moved the rider and turned the edge camera at once.
	 */
	@WrapOperation(method = "handleTeleportEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;lerpTo(DDDFFI)V"))
	private void cubism$easeAcrossSeam(Entity entity, double x, double y, double z, float yRot, float xRot, int steps, Operation<Void> original) {
		SeamLayout layout = SeamLayout.of(entity.level());
		Vec3 before = entity.position();
		if (layout == null || SeamInteraction.regionMotion(layout, before.x, before.z, x, z) == null) {
			original.call(entity, x, y, z, yRot, xRot, steps);
			return;
		}
		Vec3 oldBefore = new Vec3(entity.xo, entity.yo, entity.zo);
		// The move is decided from the place the server sent, so the entity goes there first.
		entity.moveTo(x, y, z, yRot, xRot);
		CrossingCarts.Carried carried = cubism$carried(entity, before, oldBefore);
		if (carried != null) {
			entity.setPos(carried.position());
			cubism$setOldPosition(entity, carried.old());
			if (entity instanceof AbstractMinecart cart) {
				CrossingCarts.easing(cart, carried.railWay());
			}
		}
		// The interpolation of a living entity or a cart also starts again, or it went on to a target in the old region.
		original.call(entity, x, y, z, yRot, xRot, steps);
	}

	@Unique
	private static void cubism$setOldPosition(Entity entity, Vec3 old) {
		entity.xo = old.x;
		entity.yo = old.y;
		entity.zo = old.z;
		entity.xOld = old.x;
		entity.yOld = old.y;
		entity.zOld = old.z;
	}

	/**
	 * The server turns the look of a rider, but the client ignores the position and look the server sends a player who
	 * rides. The rider then kept the look and the last positions of the old region: the view turned 90 degrees at once
	 * and the camera went through the void between the regions for a tick.
	 */
	@Unique
	private static void cubism$carryRider(Entity vehicle, int from, int to, double pivotY) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && vehicle.hasIndirectPassenger(player)) {
			CubeFlight.carriedAcross(player, from, to, pivotY);
		}
	}

	/**
	 * Where the entity was and its old position, carried into the new region, or null when the move from
	 * {@code before} is no seam crossing.
	 */
	@Unique
	private static CrossingCarts.@Nullable Carried cubism$carried(Entity entity, Vec3 before, Vec3 oldBefore) {
		SeamLayout layout = SeamLayout.of(entity.level());
		int[] m = layout == null ? null : SeamInteraction.regionMotion(layout, before.x, before.z, entity.getX(), entity.getZ());
		if (m != null) {
			cubism$carryRider(entity, SeamInteraction.regionFace(layout, before.x, before.z), SeamInteraction.regionFace(layout, entity.getX(), entity.getZ()), before.y + entity.getBbHeight() / 2.0);
		}
		double maxSqr = MAX_CROSSING_JUMP * MAX_CROSSING_JUMP;
		// A new entity has no old position yet: it is at the origin.
		Vec3 turned = m == null ? null : SeamCrossing.turnedFeet(m, entity, before);
		if (turned == null || turned.distanceToSqr(entity.position()) > maxSqr || oldBefore.distanceToSqr(before) > maxSqr) {
			return null;
		}
		return new CrossingCarts.Carried(turned, SeamCrossing.turnedFeet(m, entity, oldBefore), cubism$turnedRail(m, entity, before));
	}

	/**
	 * The way along the rail that a cart left, turned into the new region, or null. The cart stands still for a few
	 * ticks after a crossing while the client waits for the server, and without a way it drew flat.
	 */
	@Unique
	private static @Nullable Vec3 cubism$turnedRail(int[] m, Entity entity, Vec3 before) {
		if (!(entity instanceof AbstractMinecart cart)) {
			return null;
		}
		// The way of vanilla, from the front to the back, but by the shape: a point 0.3 blocks along can be past the rail.
		BlockPos pos = BlockPos.containing(before);
		BlockState state = cart.level().getBlockState(pos.below()).is(BlockTags.RAILS) ? cart.level().getBlockState(pos.below()) : cart.level().getBlockState(pos);
		if (!BaseRailBlock.isRail(state)) {
			return null;
		}
		return SeamInteraction.rotate(m, SeamCrossing.railWay(SeamCrossing.railShape(state)));
	}
}
