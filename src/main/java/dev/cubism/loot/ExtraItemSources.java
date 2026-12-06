package dev.cubism.loot;

import com.mojang.serialization.MapCodec;
import dev.cubism.CubismMod;
import dev.cubism.mixin.loot.AbstractVillagerInvoker;
import dev.cubism.worldgen.CubeSettings;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The trades, gifts and drops that give a finite cube the items that its structures may not generate. The setting
 * belongs to the overworld generator, so every dimension reads it there.
 */
public final class ExtraItemSources {
	/** All trades of the mod have this price multiplier, as most vanilla trades of rare items. */
	private static final float PRICE_MULTIPLIER = 0.05F;
	private static final String[] SHERDS = {
		"prize", "archer", "miner", "skull", "arms_up", "brewer", "mourner", "plenty", "explorer", "blade", "shelter", "angler",
		"snort", "heartbreak", "friend", "sheaf", "heart", "danger", "burn", "howl"
	};

	/**
	 * The trade sets by name. A set adds {@code amount} different trades, chosen at random from its list, as the vanilla
	 * sets of a level. There are no data driven trades in this version, so the sets are here.
	 */
	private static final Map<String, TradeSet> TRADE_SETS = Map.ofEntries(
		Map.entry("armorer/heavy_upgrade_smithing_template", new TradeSet(1, item(CubismMod.MOD_ID + ":heavy_upgrade_smithing_template", 1, 16, 1, 15))),
		Map.entry("armorer/level_2", new TradeSet(1,
			trim("coast", 12, 10), trim("tide", 12, 10), trim("dune", 12, 10), trim("wild", 12, 10))),
		Map.entry("armorer/level_3", new TradeSet(1,
			trim("sentry", 16, 15), trim("vex", 16, 15), trim("silence", 16, 15), trim("ward", 16, 15))),
		Map.entry("armorer/level_4", new TradeSet(1,
			trim("wayfinder", 20, 20), trim("raiser", 20, 20), trim("shaper", 20, 20), trim("host", 20, 20))),
		Map.entry("armorer/level_5", new TradeSet(1, trim("flow", 24, 25), trim("bolt", 24, 25))),
		Map.entry("cartographer/level_3", new TradeSet(1, item("minecraft:flow_banner_pattern", 1, 16, 4, 10))),
		Map.entry("cartographer/level_4", new TradeSet(1, item("minecraft:guster_banner_pattern", 1, 16, 4, 15))),
		Map.entry("fisherman/level_2", new TradeSet(2,
			item("minecraft:prismarine_shard", 2, 1, 16, 2), item("minecraft:prismarine_crystals", 2, 3, 12, 2))),
		Map.entry("fisherman/level_3", new TradeSet(1, item("minecraft:sponge", 1, 12, 4, 5))),
		Map.entry("fisherman/level_5", new TradeSet(1, item("minecraft:heart_of_the_sea", 1, 64, 1, 30))),
		Map.entry("librarian/level_3", new TradeSet(1, new BookTrade(Enchantments.SWIFT_SNEAK, 3, 30, 2, 10))),
		Map.entry("librarian/level_4", new TradeSet(1, new BookTrade(Enchantments.WIND_BURST, 3, 30, 2, 15))),
		Map.entry("weaponsmith/level_5", new TradeSet(1, item("minecraft:wind_charge", 4, 3, 6, 15))),
		Map.entry("wandering_trader/common", new TradeSet(1, sherds())),
		// Nautilus armor does not exist in this version, so the sniffer egg is the only uncommon trade.
		Map.entry("wandering_trader/uncommon", new TradeSet(1, item("minecraft:sniffer_egg", 1, 5, 1, 0))),
		Map.entry("wandering_trader/echo_shard", new TradeSet(1, item("minecraft:echo_shard", 1, 6, 1, 0)))
	);

	public static final LootItemConditionType CONDITION = new LootItemConditionType(Condition.CODEC);

	/** True in a cube world that has the setting on. Other worlds keep vanilla loot. */
	public static boolean enabled(ServerLevel level) {
		return CubeSettings.of(level.getServer().overworld().getChunkSource().getGenerator()).extraItemSources();
	}

	/** Adds the trade set {@code <path>} to the offers of a merchant, if the setting is on and the set exists. */
	public static void addTradeSet(AbstractVillagerInvoker merchant, ServerLevel level, MerchantOffers offers, String path) {
		if (enabled(level)) {
			addTrades(merchant, offers, path);
		}
	}

	/** Adds the trade set {@code <path>} to the offers of a merchant in any world, if the set exists. */
	public static void addTrades(AbstractVillagerInvoker merchant, MerchantOffers offers, String path) {
		TradeSet set = TRADE_SETS.get(path);
		if (set != null) {
			merchant.cubism$addOffersFromItemListings(offers, set.trades(), set.amount());
		}
	}

	private static VillagerTrades.ItemListing trim(String name, int emeralds, int xp) {
		return item("minecraft:" + name + "_armor_trim_smithing_template", 1, emeralds, 1, xp);
	}

	private static VillagerTrades.ItemListing[] sherds() {
		VillagerTrades.ItemListing[] trades = new VillagerTrades.ItemListing[SHERDS.length];
		for (int i = 0; i < SHERDS.length; i++) {
			trades[i] = item("minecraft:" + SHERDS[i] + "_pottery_sherd", 1, 2, 1, 0);
		}
		return trades;
	}

	private static VillagerTrades.ItemListing item(String id, int count, int emeralds, int maxUses, int xp) {
		return new ItemTrade(ResourceLocation.parse(id), count, emeralds, maxUses, xp);
	}

	private record TradeSet(int amount, VillagerTrades.ItemListing... trades) {
	}

	/** The item is looked up when the offer is made, since the items of the mod register after this class loads. */
	private record ItemTrade(ResourceLocation item, int count, int emeralds, int maxUses, int xp) implements VillagerTrades.ItemListing {
		@Override
		public @Nullable MerchantOffer getOffer(Entity trader, RandomSource random) {
			Item result = BuiltInRegistries.ITEM.get(this.item);
			if (result == Items.AIR) {
				return null;
			}
			return new MerchantOffer(new ItemCost(Items.EMERALD, this.emeralds), new ItemStack(result, this.count), this.maxUses, this.xp, PRICE_MULTIPLIER);
		}
	}

	private record BookTrade(ResourceKey<Enchantment> enchantment, int level, int emeralds, int maxUses, int xp) implements VillagerTrades.ItemListing {
		@Override
		public @Nullable MerchantOffer getOffer(Entity trader, RandomSource random) {
			return trader.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(this.enchantment)
				.map(holder -> new MerchantOffer(
					new ItemCost(Items.EMERALD, this.emeralds), EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, this.level)),
					this.maxUses, this.xp, PRICE_MULTIPLIER
				))
				.orElse(null);
		}
	}

	/** Loot tables use this as the condition {@code cubism:extra_item_sources}. */
	public record Condition() implements LootItemCondition {
		public static final MapCodec<Condition> CODEC = MapCodec.unit(new Condition());

		@Override
		public LootItemConditionType getType() {
			return CONDITION;
		}

		@Override
		public boolean test(LootContext context) {
			return enabled(context.getLevel());
		}
	}

	public static void register() {
		Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE, ResourceLocation.fromNamespaceAndPath(CubismMod.MOD_ID, "extra_item_sources"), CONDITION);
	}

	private ExtraItemSources() {
	}
}
