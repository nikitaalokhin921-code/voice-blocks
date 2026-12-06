package dev.tempn.voiceblocks.client;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class MicScreen extends Screen {
	private final Screen parent;
	private final SpeechEngine engine;
	private int listBottom;

	public MicScreen(Screen parent, SpeechEngine engine) {
		super(Text.literal("Voice Blocks - Microphone"));
		this.parent = parent;
		this.engine = engine;
	}

	@Override
	protected void init() {
		List<String> devices = SpeechEngine.listDevices();
		int w = Math.min(320, width - 40);
		int x = width / 2 - w / 2;
		int top = 40;
		int room = height - top - 114;
		int step = Math.max(21, Math.min(24, room / Math.max(1, devices.size() + 1)));
		int y = top;
		addDrawableChild(ButtonWidget.builder(label("System default", engine.getMicDevice() == null), b -> pick(null)).dimensions(x, y, w, 20).build());
		for (String d : devices) {
			y += step;
			if (y > height - 114) break;
			boolean selected = d.equals(engine.getMicDevice());
			addDrawableChild(ButtonWidget.builder(label(SpeechEngine.prettyName(d), selected), b -> pick(d)).dimensions(x, y, w, 20).build());
		}
		listBottom = y + 24;
		Text mode = engine.pushToTalk ? Text.literal("Push to talk (hold " + VoiceBlocksClient.talkKeyName() + ")").formatted(Formatting.AQUA) : Text.literal("Mode: Automatic").formatted(Formatting.AQUA);
		addDrawableChild(ButtonWidget.builder(mode, b -> {
			engine.setPushToTalk(!engine.pushToTalk);
			clearAndInit();
		}).dimensions(width / 2 - 154, height - 52, 204, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal((engine.getLanguage() == SpeechEngine.Language.POLISH ? "Język: " : "Language: ") + engine.getLanguage().label).formatted(Formatting.GOLD), b -> {
			engine.setLanguage(engine.getLanguage().next());
			clearAndInit();
		}).dimensions(width / 2 + 54, height - 52, 100, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Refresh list"), b -> clearAndInit()).dimensions(width / 2 - 154, height - 28, 100, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal(engine.enabled ? "Listening: ON" : "Listening: OFF"), b -> {
			engine.enabled = !engine.enabled;
			if (engine.enabled) engine.error = "";
			clearAndInit();
		}).dimensions(width / 2 - 50, height - 28, 100, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close()).dimensions(width / 2 + 54, height - 28, 100, 20).build());
	}

	private Text label(String name, boolean selected) {
		return selected ? Text.literal("● " + name).formatted(Formatting.GREEN) : Text.literal(name);
	}

	private void pick(String device) {
		engine.setMicDevice(device);
		engine.error = "";
		engine.enabled = true;
		clearAndInit();
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFFFFF);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Pick the mic Voice Blocks listens to").formatted(Formatting.GRAY), width / 2, 26, 0xAAAAAA);
		int w = Math.min(320, width - 40);
		int x = width / 2 - w / 2;
		int y = Math.min(listBottom, height - 86);
		String status;
		int color;
		if (engine.state == SpeechEngine.State.DOWNLOADING) {
			status = "Downloading " + engine.getLanguage().label + " speech model " + engine.progress + "%";
			color = 0xFFFF55;
		} else if (engine.state == SpeechEngine.State.LOADING) {
			status = "Loading " + engine.getLanguage().label + " speech model...";
			color = 0xFFFF55;
		} else if (engine.state == SpeechEngine.State.ERROR) {
			status = "Error: " + engine.error;
			color = 0xFF5555;
		} else if (!engine.enabled) {
			status = "Listening is off";
			color = 0x888888;
		} else if (!engine.error.isEmpty()) {
			status = engine.error;
			color = 0xFF5555;
		} else if (engine.micOpen) {
			status = "Using: " + engine.micName;
			color = 0x55FF55;
		} else {
			status = "Opening mic...";
			color = 0xFFFF55;
		}
		ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(status, w), x, y, color);
		int barY = y + 12;
		ctx.fill(x, barY, x + w, barY + 8, 0xFF202020);
		int fill = (int) (Math.min(1f, engine.level * 3f) * (w - 2));
		int barColor = engine.level > 0.25f ? 0xFFFF5555 : engine.level > 0.08f ? 0xFFFFFF55 : 0xFF55FF55;
		if (engine.micOpen && fill > 0) ctx.fill(x + 1, barY + 1, x + 1 + fill, barY + 7, barColor);
		ctx.drawTextWithShadow(textRenderer, Text.literal(engine.pushToTalk ? "Push to talk is paused in menus - bar shows mic" : "Talk to test - the bar should move").formatted(Formatting.DARK_GRAY), x, barY + 11, 0x555555);
		String partial = engine.partial;
		if (!partial.isEmpty()) ctx.drawTextWithShadow(textRenderer, "Hearing: " + partial, x + w / 2, barY + 11, 0xCCCCCC);
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
