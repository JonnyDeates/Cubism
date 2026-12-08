package dev.cubism.neoforge;

import dev.cubism.CubismMod;
import dev.cubism.platform.Platform;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * NeoForge registers and fills creative tabs, components and brewing in events, so the calls of the common code are
 * kept until {@link #listen} adds them to those events.
 */
public final class NeoForgePlatform implements Platform {
	private static final Map<ResourceKey<? extends Registry<?>>, DeferredRegister<?>> REGISTERS = new LinkedHashMap<>();
	private static IEventBus modBus;

	/** Called before {@link CubismMod#init}, so that the calls of init can add their listeners at once. */
	static void listen(IEventBus bus) {
		modBus = bus;
	}

	/** Called after {@link CubismMod#init}, when every register of the mod exists. */
	static void registerAll() {
		REGISTERS.values().forEach(register -> register.register(modBus));
	}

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

	// The registries are frozen outside RegisterEvent, so the holder binds when the deferred register runs.
	@Override
	@SuppressWarnings("unchecked")
	public <T> Holder<T> register(Registry<T> registry, String name, Supplier<? extends T> entry) {
		DeferredRegister<T> register = (DeferredRegister<T>) REGISTERS.computeIfAbsent(registry.key(), key -> DeferredRegister.create(registry, CubismMod.MOD_ID));
		return register.register(name, entry);
	}

	@Override
	public void addToCreativeTab(ResourceKey<CreativeModeTab> tab, ItemLike after, Holder<Item> item) {
		modBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
			if (event.getTabKey() == tab) {
				event.insertAfter(new ItemStack(after), new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
			}
		});
	}

	@Override
	public <T> void setDefaultComponent(Holder<Item> item, DataComponentType<T> type, T value) {
		modBus.addListener(ModifyDefaultComponentsEvent.class, event -> event.modify(item.value(), builder -> builder.set(type, value)));
	}

	@Override
	public void addBrewingMix(Holder<Potion> input, Item ingredient, Holder<Potion> output) {
		NeoForge.EVENT_BUS.addListener(RegisterBrewingRecipesEvent.class, event -> event.getBuilder().addMix(input, ingredient, output));
	}

	// The biome modifier data/cubism/neoforge/biome_modifier/core_cavern.json of this jar adds the feature.
	@Override
	public void addFeatureToAllBiomes(GenerationStep.Decoration step, ResourceKey<PlacedFeature> feature) {
	}

	// Fabric sends to a client without the mod, which drops the payload. NeoForge throws instead.
	@Override
	public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
		if (player.connection.hasChannel(payload)) {
			PacketDistributor.sendToPlayer(player, payload);
		}
	}

	// NeoForge keeps no state of its own on the climate sampler of a RandomState.
	@Override
	public void climateSamplerReplaced(Climate.Sampler old, Climate.Sampler replacement) {
	}
}
