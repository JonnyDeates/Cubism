package dev.cubism.neoforge;

import dev.cubism.CubismMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * The NeoForge entrypoint. It does not run the mod yet.
 *
 * TODO(neoforge): call {@link CubismMod#init} so that {@link NeoForgePlatform#register} can fill its deferred
 * registers, and register those registers on {@code modBus}. Then call the hooks of the common code from the events:
 * {@code CubismMod.registerCommands} from RegisterCommandsEvent, {@code CubismMod.onChunkLoad} from ChunkEvent.Load
 * on a ServerLevel (a LevelChunk), {@code CubismMod.onLevelTickEnd} from LevelTickEvent.Post on a ServerLevel,
 * {@code CubeNetworking.onPlayerJoin} from PlayerEvent.PlayerLoggedInEvent and {@code CubeNetworking.onServerStopped}
 * from ServerStoppedEvent. Register the four payloads of {@code CubeNetworking} in RegisterPayloadHandlersEvent:
 * ItemEyePayload to the server ({@code CubeNetworking.receiveItemEye}), SeamPayload, MovingBlockPayload and
 * PlanetPayload to the client (the {@code receive} methods of {@code CubismClient}). See CubismNeoForgeClient for the
 * client events.
 */
@Mod(CubismMod.MOD_ID)
public final class CubismNeoForge {
	public CubismNeoForge(IEventBus modBus) {
	}
}
