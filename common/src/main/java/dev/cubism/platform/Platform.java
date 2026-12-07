package dev.cubism.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.nio.file.Path;
import java.util.function.Supplier;

/**
 * What the common code needs from the mod loader. Each loader has one implementation, found by {@link Services}. Events
 * go the other way: the entrypoint of each loader calls the hooks of the common code.
 */
public interface Platform {
	boolean isModLoaded(String modId);

	boolean isDevelopmentEnvironment();

	Path gameDir();

	Path configDir();

	/**
	 * Registers an entry of a built-in registry in the namespace of the mod. A loader that registers later than the
	 * call binds the holder when it does, so read it only once the game has started.
	 */
	<T> Holder<T> register(Registry<T> registry, String name, Supplier<? extends T> entry);

	/** Puts the item into a vanilla creative tab, after another item. */
	void addToCreativeTab(ResourceKey<CreativeModeTab> tab, ItemLike after, Holder<Item> item);

	<T> void setDefaultComponent(Holder<Item> item, DataComponentType<T> type, T value);

	void addBrewingMix(Holder<Potion> input, Item ingredient, Holder<Potion> output);

	void addFeatureToAllBiomes(GenerationStep.Decoration step, ResourceKey<PlacedFeature> feature);

	/** The payload must be registered for the client by the loader code. */
	void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

	/**
	 * Called when the climate sampler of a {@link net.minecraft.world.level.levelgen.RandomState} is replaced, so that a
	 * loader can carry over the state that it keeps on the old one.
	 */
	void climateSamplerReplaced(Climate.Sampler old, Climate.Sampler replacement);
}
