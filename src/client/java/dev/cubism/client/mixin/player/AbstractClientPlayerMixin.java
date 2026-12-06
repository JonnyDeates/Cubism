package dev.cubism.client.mixin.player;

import dev.cubism.client.TurnableAvatarState;
import dev.cubism.seam.SeamInteraction;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The glide pose reads the velocity of the last tick, and the cape trails the position of the player. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin implements TurnableAvatarState {
	@Shadow protected Vec3 deltaMovementOnPreviousTick;

	@Override
	public void cubism$turn(int[] motion, double halfHeight) {
		AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
		this.deltaMovementOnPreviousTick = SeamInteraction.rotate(motion, this.deltaMovementOnPreviousTick);
		Vec3 cloak = SeamInteraction.move(motion, new Vec3(player.xCloak, player.yCloak + halfHeight, player.zCloak));
		Vec3 cloakO = SeamInteraction.move(motion, new Vec3(player.xCloakO, player.yCloakO + halfHeight, player.zCloakO));
		player.xCloak = cloak.x;
		player.yCloak = cloak.y - halfHeight;
		player.zCloak = cloak.z;
		player.xCloakO = cloakO.x;
		player.yCloakO = cloakO.y - halfHeight;
		player.zCloakO = cloakO.z;
	}
}
