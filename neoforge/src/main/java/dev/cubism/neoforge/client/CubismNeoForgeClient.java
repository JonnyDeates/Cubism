package dev.cubism.neoforge.client;

import dev.cubism.CubismMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * The NeoForge client entrypoint. It does not run the mod yet.
 *
 * TODO(neoforge): call {@code CubismClient.init}, then the hooks of {@code CubismClient} from the events:
 * {@code CubeSky.registerShaders} from RegisterShadersEvent (the event takes a ShaderInstance that is made with the
 * resource provider of the event), {@code registerCommands} from RegisterClientCommandsEvent (with
 * {@code CommandSourceStack::sendSystemMessage} as the feedback), {@code onLevelChanged} when the client level changes
 * (Fabric's ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE: LevelEvent.Load on a ClientLevel comes close),
 * {@code onClientTickEnd} from ClientTickEvent.Post, {@code onDisconnect} from ClientPlayerNetworkEvent.LoggingOut and
 * {@code onConnectionStart} at the start of a connection, before the server can send a payload (Fabric's
 * ClientPlayConnectionEvents.INIT).
 */
@Mod(value = CubismMod.MOD_ID, dist = Dist.CLIENT)
public final class CubismNeoForgeClient {
	public CubismNeoForgeClient(IEventBus modBus) {
	}
}
