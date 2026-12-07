package dev.cubism.neoforge;

import dev.cubism.platform.Platform;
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
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.file.Path;
import java.util.function.Supplier;

public final class NeoForgePlatform implements Platform {
	@Override
	public boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	@Override
	public boolean isDevelopmentEnvironment() {
		return !FMLEnvironment.production;
	}

	@Override
	public Path gameDir() {
		return FMLPaths.GAMEDIR.get();
	}

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public <T> Holder<T> register(Registry<T> registry, String name, Supplier<? extends T> entry) {
		// TODO(neoforge): add the entry to a DeferredRegister of the registry and return its DeferredHolder. The
		// registers must be registered on the mod bus by CubismNeoForge.
		throw new UnsupportedOperationException("TODO(neoforge): register " + name);
	}

	@Override
	public void addToCreativeTab(ResourceKey<CreativeModeTab> tab, ItemLike after, Holder<Item> item) {
		// TODO(neoforge): keep the entry and add it in BuildCreativeModeTabContentsEvent, after the given item.
		throw new UnsupportedOperationException("TODO(neoforge): creative tab entries");
	}

	@Override
	public <T> void setDefaultComponent(Holder<Item> item, DataComponentType<T> type, T value) {
		// TODO(neoforge): keep the component and set it in ModifyDefaultComponentsEvent.
		throw new UnsupportedOperationException("TODO(neoforge): default components");
	}

	@Override
	public void addBrewingMix(Holder<Potion> input, Item ingredient, Holder<Potion> output) {
		// TODO(neoforge): keep the mix and add it in RegisterBrewingRecipesEvent.
		throw new UnsupportedOperationException("TODO(neoforge): brewing mixes");
	}

	@Override
	public void addFeatureToAllBiomes(GenerationStep.Decoration step, ResourceKey<PlacedFeature> feature) {
		// TODO(neoforge): NeoForge adds features with a biome modifier in data, for example
		// data/cubism/neoforge/biome_modifier/core_cavern.json of type neoforge:add_features with all biomes. Then this
		// can do nothing.
		throw new UnsupportedOperationException("TODO(neoforge): biome features");
	}

	@Override
	public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
		PacketDistributor.sendToPlayer(player, payload);
	}

	@Override
	public void climateSamplerReplaced(Climate.Sampler old, Climate.Sampler replacement) {
		// TODO(neoforge): check that NeoForge keeps no state of its own on the climate sampler of a RandomState.
	}
}
