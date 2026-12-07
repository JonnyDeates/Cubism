package dev.cubism.mixin.loot;

import dev.cubism.loot.ExtraItemSources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A villager adds the trade set {@code <profession>/level_<level>} after the vanilla set of its level, in a
 * world with extra item sources. Other offers keep their vanilla chance. An armorer of level 2 always adds the heavy upgrade template,
 * in every world, because the heavy boots have no other recipe.
 */
@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Inject(method = "updateTrades", at = @At("TAIL"))
	private void cubism$addExtraItemTrades(CallbackInfo ci) {
		Villager self = (Villager) (Object) this;
		// Offers are only made on the server, see AbstractVillager.getOffers.
		ServerLevel level = (ServerLevel) self.level();
		VillagerData data = self.getVillagerData();
		ExtraItemSources.addTradeSet(
			(AbstractVillagerInvoker) self, level, self.getOffers(),
			BuiltInRegistries.VILLAGER_PROFESSION.getKey(data.getProfession()).getPath() + "/level_" + data.getLevel()
		);
		if (data.getLevel() == 2 && data.getProfession() == VillagerProfession.ARMORER) {
			ExtraItemSources.addTrades((AbstractVillagerInvoker) self, self.getOffers(), "armorer/heavy_upgrade_smithing_template");
		}
	}
}
