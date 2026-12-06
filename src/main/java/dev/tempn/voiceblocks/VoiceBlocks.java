package dev.tempn.voiceblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VoiceBlocks implements ModInitializer {
	public static final String MOD_ID = "voiceblocks";
	public static final Logger LOG = LoggerFactory.getLogger("Voice Blocks");
	public static final GameRules.Key<GameRules.BooleanRule> ENABLED = GameRuleRegistry.register("voiceBlocks", GameRules.Category.PLAYER, GameRuleFactory.createBooleanRule(true));

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.playC2S().register(VanishPayload.ID, VanishPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(VanishPayload.ID, (payload, context) -> handle(context.player(), payload.blockIds()));
	}

	private static void handle(ServerPlayerEntity player, List<Identifier> ids) {
		if (player.isSpectator()) return;
		ServerWorld world = player.getServerWorld();
		if (!world.getGameRules().getBoolean(ENABLED)) {
			player.sendMessage(Text.literal("Voice Blocks is turned off on this server").formatted(Formatting.RED), true);
			return;
		}
		Set<Block> targets = new HashSet<>();
		for (Identifier id : ids) {
			if (!Registries.BLOCK.containsId(id)) continue;
			Block block = Registries.BLOCK.get(id);
			if (!block.getDefaultState().isAir()) targets.add(block);
		}
		if (targets.isEmpty()) return;
		Map<Block, Integer> removed = vanish(world, player.getChunkPos(), targets);
		if (removed.isEmpty()) {
			MutableText msg = Text.literal("Nothing like that in this chunk").formatted(Formatting.GRAY);
			if (targets.size() == 1) msg = Text.literal("No ").formatted(Formatting.GRAY).append(targets.iterator().next().getName().copy().formatted(Formatting.WHITE)).append(Text.literal(" in this chunk").formatted(Formatting.GRAY));
			player.sendMessage(msg, true);
			return;
		}
		List<Map.Entry<Block, Integer>> sorted = new ArrayList<>(removed.entrySet());
		sorted.sort(Map.Entry.<Block, Integer>comparingByValue().reversed());
		MutableText msg = Text.literal("Vanished ").formatted(Formatting.LIGHT_PURPLE);
		for (int i = 0; i < Math.min(4, sorted.size()); i++) {
			if (i > 0) msg.append(Text.literal(", ").formatted(Formatting.LIGHT_PURPLE));
			msg.append(Text.literal(sorted.get(i).getValue() + " ").formatted(Formatting.LIGHT_PURPLE)).append(sorted.get(i).getKey().getName().copy().formatted(Formatting.WHITE));
		}
		if (sorted.size() > 4) msg.append(Text.literal(" +" + (sorted.size() - 4) + " more types").formatted(Formatting.LIGHT_PURPLE));
		world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.7f, 1.3f);
		player.sendMessage(msg, true);
	}

	private static Map<Block, Integer> vanish(ServerWorld world, ChunkPos cp, Set<Block> targets) {
		WorldChunk chunk = world.getChunk(cp.x, cp.z);
		ChunkSection[] sections = chunk.getSectionArray();
		List<BlockPos> hits = new ArrayList<>();
		Map<Block, Integer> counts = new HashMap<>();
		for (int i = 0; i < sections.length; i++) {
			ChunkSection section = sections[i];
			if (section == null || section.isEmpty() || !section.hasAny(s -> targets.contains(s.getBlock()))) continue;
			int baseY = ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(i));
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						Block b = section.getBlockState(x, y, z).getBlock();
						if (targets.contains(b)) {
							hits.add(new BlockPos(cp.getStartX() + x, baseY + y, cp.getStartZ() + z));
							counts.merge(b, 1, Integer::sum);
						}
					}
				}
			}
		}
		BlockState air = Blocks.AIR.getDefaultState();
		int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
		for (BlockPos pos : hits) world.setBlockState(pos, air, flags);
		return counts;
	}
}
