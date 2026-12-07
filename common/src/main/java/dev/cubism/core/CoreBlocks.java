package dev.cubism.core;

import dev.cubism.platform.Services;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.function.Function;

/** The blocks of the core cavern, see {@link CoreCavern}. */
public final class CoreBlocks {
	/** Acts as bedrock in every way except that it grows heavy cores. */
	public static final Holder<Block> BUDDING_BEDROCK = block("budding_bedrock", BlockBehaviour.Properties.ofFullCopy(Blocks.BEDROCK).randomTicks(), BuddingBedrockBlock::new);
	public static final Holder<Item> BUDDING_BEDROCK_ITEM = item("budding_bedrock", BUDDING_BEDROCK);

	private CoreBlocks() {}

	public static void register() {
		Services.PLATFORM.addToCreativeTab(CreativeModeTabs.NATURAL_BLOCKS, Items.BUDDING_AMETHYST, BUDDING_BEDROCK_ITEM);
	}

	private static Holder<Block> block(String name, BlockBehaviour.Properties properties, Function<BlockBehaviour.Properties, Block> factory) {
		return Services.PLATFORM.register(BuiltInRegistries.BLOCK, name, () -> factory.apply(properties));
	}

	// A loader may register the block later than this, so the item takes its name and not the key of the block.
	private static Holder<Item> item(String name, Holder<Block> block) {
		return Services.PLATFORM.register(BuiltInRegistries.ITEM, name, () -> new BlockItem(block.value(), new Item.Properties()));
	}
}
