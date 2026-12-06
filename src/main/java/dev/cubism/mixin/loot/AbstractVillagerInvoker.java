package dev.cubism.mixin.loot;

import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets {@link dev.cubism.loot.ExtraItemSources} add a trade set to the offers of a villager or a trader. */
@Mixin(AbstractVillager.class)
public interface AbstractVillagerInvoker {
	@Invoker("addOffersFromItemListings")
	void cubism$addOffersFromItemListings(MerchantOffers offers, VillagerTrades.ItemListing[] listings, int amount);
}
