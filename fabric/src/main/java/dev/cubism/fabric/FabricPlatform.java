package dev.cubism.fabric;

import dev.cubism.CubismMod;
import dev.cubism.platform.Platform;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.fabricmc.fabric.impl.biome.MultiNoiseSamplerHooks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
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

public final class FabricPlatform implements Platform {
	@Override
	public boolean isModLoaded(String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}

	@Override
	public boolean isDevelopmentEnvironment() {
		return FabricLoader.getInstance().isDevelopmentEnvironment();
	}

	@Override
	public Path gameDir() {
		return FabricLoader.getInstance().getGameDir();
	}

	@Override
	public Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	// Fabric registers at once, as vanilla does, so the holder is bound when this returns.
	@Override
	public <T> Holder<T> register(Registry<T> registry, String name, Supplier<? extends T> entry) {
		return Registry.registerForHolder(registry, ResourceLocation.fromNamespaceAndPath(CubismMod.MOD_ID, name), entry.get());
	}

	@Override
	public void addToCreativeTab(ResourceKey<CreativeModeTab> tab, ItemLike after, Holder<Item> item) {
		ItemGroupEvents.modifyEntriesEvent(tab).register(entries -> entries.addAfter(after, item.value()));
	}

	@Override
	public <T> void setDefaultComponent(Holder<Item> item, DataComponentType<T> type, T value) {
		DefaultItemComponentEvents.MODIFY.register(context -> context.modify(item.value(), builder -> builder.set(type, value)));
	}

	@Override
	public void addBrewingMix(Holder<Potion> input, Item ingredient, Holder<Potion> output) {
		FabricBrewingRecipeRegistryBuilder.BUILD.register(builder -> builder.addMix(input, ingredient, output));
	}

	@Override
	public void addFeatureToAllBiomes(GenerationStep.Decoration step, ResourceKey<PlacedFeature> feature) {
		BiomeModifications.addFeature(BiomeSelectors.all(), step, feature);
	}

	@Override
	public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	// The biome API of Fabric sets the seed on the sampler that the constructor builds, and reads it again in NoiseChunk.
	@Override
	public void climateSamplerReplaced(Climate.Sampler old, Climate.Sampler replacement) {
		if ((Object) old instanceof MultiNoiseSamplerHooks oldHooks && (Object) replacement instanceof MultiNoiseSamplerHooks hooks) {
			hooks.fabric_setSeed(oldHooks.fabric_getSeed());
		}
	}
}
