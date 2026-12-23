package dev.tempn.voiceblocks.client;

import dev.tempn.voiceblocks.VanishPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.tempn.voiceblocks.VoiceBlocks;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class VoiceBlocksClient implements ClientModInitializer {
	private static final SpeechEngine engine = new SpeechEngine();
	private static KeyBinding toggleKey;
	private static KeyBinding menuKey;
	private static KeyBinding talkKey;
	private static String lastText = "";
	private static int lastColor = 0xFFFFFF;
	private static long lastTime;
	private static List<Identifier> lastSent;
	private static long lastSentTime;

	@Override
	public void onInitializeClient() {
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voiceblocks.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.voiceblocks"));
		menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voiceblocks.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, "category.voiceblocks"));
		talkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.voiceblocks.talk", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.voiceblocks"));
		ClientTickEvents.END_CLIENT_TICK.register(VoiceBlocksClient::tick);
		HudRenderCallback.EVENT.register((ctx, tickCounter) -> render(ctx));
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			Map<String, Map<Identifier, String>> all = new java.util.HashMap<>();
			for (SpeechEngine.Language l : SpeechEngine.Language.values()) {
				if (l.langFile != null) all.put(l.code, loadNames(client, l.langFile));
			}
			engine.names = all;
			engine.start();
		});
	}

	private static void tick(MinecraftClient client) {
		engine.inWorld = client.player != null && client.world != null;
		engine.talking = engine.pushToTalk && client.currentScreen == null && talkKey.isPressed();
		while (menuKey.wasPressed()) {
			if (client.currentScreen == null) client.setScreen(new MicScreen(null, engine));
		}
		while (toggleKey.wasPressed()) {
			engine.enabled = !engine.enabled;
			if (engine.enabled) engine.error = "";
		}
		String text;
		while ((text = engine.heard.poll()) != null) {
			if (!engine.inWorld) continue;
			List<Identifier> ids = engine.findBlocks(text);
			if (ids.isEmpty()) {
				if (engine.pushToTalk) show("Heard \"" + text + "\" - no block name", 0xAAAAAA);
				continue;
			}
			long now = System.currentTimeMillis();
			if (!ClientPlayNetworking.canSend(VanishPayload.ID)) {
				show("This server doesn't have Voice Blocks installed", 0xFF5555);
				continue;
			}
			lastSent = ids;
			lastSentTime = now;
			ClientPlayNetworking.send(new VanishPayload(ids));
			show("Heard \"" + text + "\"", 0x55FF55);
		}
	}

	private static Map<Identifier, String> loadNames(MinecraftClient client, String lang) {
		Map<String, String> translations = new HashMap<>();
		ResourceManager rm = client.getResourceManager();
		for (String ns : rm.getAllNamespaces()) {
			for (Resource r : rm.getAllResources(Identifier.of(ns, "lang/" + lang + ".json"))) {
				try (Reader reader = r.getReader()) {
					for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
						if (e.getValue().isJsonPrimitive()) translations.put(e.getKey(), e.getValue().getAsString());
					}
				} catch (Exception e) {
					VoiceBlocks.LOG.warn("Could not read {} names from {}", lang, ns, e);
				}
			}
		}
		Map<Identifier, String> names = new HashMap<>();
		for (Block block : Registries.BLOCK) {
			String name = translations.get(block.getTranslationKey());
			if (name != null) names.put(Registries.BLOCK.getId(block), name);
		}
		VoiceBlocks.LOG.info("Loaded {} {} block names", names.size(), lang);
		return names;
	}

	public static String talkKeyName() {
		return talkKey.getBoundKeyLocalizedText().getString();
	}

	private static void show(String text, int color) {
		lastText = text;
		lastColor = color;
		lastTime = System.currentTimeMillis();
	}

	private static void render(DrawContext ctx) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.currentScreen instanceof MicScreen) return;
		if (client.options.hudHidden || client.getDebugHud().shouldShowDebugHud()) return;
		TextRenderer tr = client.textRenderer;
		String key = toggleKey.getBoundKeyLocalizedText().getString();
		String status;
		int color;
		switch (engine.state) {
			case DOWNLOADING -> { status = "Voice Blocks: downloading " + engine.getLanguage().label + " speech model " + engine.progress + "%"; color = 0xFFFF55; }
			case LOADING -> { status = "Voice Blocks: loading speech model..."; color = 0xFFFF55; }
			case ERROR -> { status = "Voice Blocks error: " + engine.error; color = 0xFF5555; }
			default -> {
				if (!engine.enabled) {
					status = engine.error.isEmpty() ? "○ Voice off [" + key + "]" : "○ " + engine.error + " [" + key + "]";
					color = engine.error.isEmpty() ? 0x888888 : 0xFF5555;
				} else if (engine.micOpen && engine.pushToTalk && !engine.talking) {
					status = "○ Push to talk - hold [" + talkKeyName() + "]";
					color = 0xAAAAAA;
				} else if (engine.micOpen && engine.pushToTalk) {
					status = "● Talking - say a block";
					color = 0x55FF55;
				} else if (engine.micOpen) {
					status = "● Listening - say a block [" + key + "]";
					color = 0x55FF55;
				} else {
					status = "Voice Blocks: opening mic...";
					color = 0xFFFF55;
				}
			}
		}
		ctx.drawTextWithShadow(tr, status, 4, 4, color);
		if (engine.state == SpeechEngine.State.READY && engine.enabled && engine.micOpen && (!engine.pushToTalk || engine.talking)) {
			int bx = 4 + tr.getWidth(status) + 4;
			int fill = (int) (Math.min(1f, engine.level * 3f) * 30);
			ctx.fill(bx, 4, bx + 32, 11, 0x80000000);
			if (fill > 0) ctx.fill(bx + 1, 5, bx + 1 + fill, 10, 0xFF55FF55);
		}
		int y = 15;
		String partial = engine.partial;
		if (engine.enabled && engine.micOpen && !partial.isEmpty()) {
			ctx.drawTextWithShadow(tr, "... " + partial, 4, y, 0xCCCCCC);
			y += 11;
		}
		if (!lastText.isEmpty() && System.currentTimeMillis() - lastTime < 3000) {
			ctx.drawTextWithShadow(tr, lastText, 4, y, lastColor);
		}
	}
}
