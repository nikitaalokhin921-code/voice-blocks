package dev.tempn.voiceblocks.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tempn.voiceblocks.VoiceBlocks;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALUtil;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.system.MemoryUtil;
import org.vosk.Model;

public final class SpeechEngine {
	public enum State { DOWNLOADING, LOADING, READY, ERROR }

	public enum Language {
		ENGLISH("en", "English", "Language: ", null, "vosk-model-small-en-us-0.15", 41205931L),
		POLISH("pl", "Polski", "Język: ", "pl_pl", "vosk-model-small-pl-0.22", 52979372L),
		RUSSIAN("ru", "Русский", "Язык: ", "ru_ru", "vosk-model-small-ru-0.22", 46236750L);

		public final String code;
		public final String label;
		public final String prefix;
		public final String langFile;
		final String model;
		final long size;

		Language(String code, String label, String prefix, String langFile, String model, long size) {
			this.code = code;
			this.label = label;
			this.prefix = prefix;
			this.langFile = langFile;
			this.model = model;
			this.size = size;
		}

		public Language next() {
			return values()[(ordinal() + 1) % values().length];
		}

		static Language of(String code) {
			for (Language l : values()) {
				if (l.code.equals(code)) return l;
			}
			return ENGLISH;
		}
	}

	private static final float[] RATES = {16000f, 48000f, 44100f, 32000f, 22050f, 96000f};
	private static final Map<String, List<String>> SOUNDS_LIKE = Map.ofEntries(
		Map.entry("deepslate", List.of("deep slate")),
		Map.entry("dripstone", List.of("drip stone")),
		Map.entry("dripleaf", List.of("drip leaf")),
		Map.entry("glowstone", List.of("glow stone")),
		Map.entry("frogspawn", List.of("frog spawn")),
		Map.entry("froglight", List.of("frog light")),
		Map.entry("eyeblossom", List.of("eye blossom")),
		Map.entry("torchflower", List.of("torch flower")),
		Map.entry("oxeye", List.of("ox eye")),
		Map.entry("netherrack", List.of("nether rack", "neither rack")),
		Map.entry("netherite", List.of("nether right", "nether rite", "neither right")),
		Map.entry("respawn", List.of("re spawn", "ree spawn", "respond")),
		Map.entry("prismarine", List.of("prism marine", "prison marine")),
		Map.entry("shulker", List.of("shulk er", "shul ker", "shocker", "skulker")),
		Map.entry("piglin", List.of("pig lin", "pig lynn", "pig lan")),
		Map.entry("purpur", List.of("pur pur", "per per", "purr purr")),
		Map.entry("bluet", List.of("blue it", "blew it")),
		Map.entry("fletching", List.of("fletch ing", "fledging")),
		Map.entry("smithing", List.of("smith ing", "smith thing")),
		Map.entry("shrieker", List.of("shriek er", "shriek her")),
		Map.entry("spawner", List.of("spawn er", "spawn her")),
		Map.entry("sculk", List.of("skulk", "sculpt")),
		Map.entry("podzol", List.of("pod sol", "pod saw")),
		Map.entry("nylium", List.of("nil ium", "nylon")),
		Map.entry("shroomlight", List.of("shroom light", "shrum light", "mushroom light")),
		Map.entry("propagule", List.of("propagate", "proper gill"))
	);

	public static final int MAX_IDS = 600;
	private static final Set<String> NOT_ALONE = Set.of("block", "of", "o", "on", "the", "a", "and", "with");
	private static final Set<String> NOT_ALONE_PL = Set.of("blok", "bloku", "bloki", "z", "ze", "w", "we", "na", "i", "do", "o", "od", "po", "pod", "a");
	private static final Set<String> NOT_ALONE_RU = Set.of("блок", "блока", "блоки", "из", "с", "со", "в", "во", "на", "и", "к", "о", "об", "от", "по", "под", "а", "для");
	private static final String FILLER_RU = "а ах ага ну вот это этот эта эти тот та те там тут здесь где как что чтобы я ты мы вы он она они мне меня мой моя мои твой у в во на с со к по за из от до для и или но да нет не ни же ли бы был была было были будет есть всё все весь вся очень просто только тоже уже ещё еще потом теперь сейчас давай дай убери удали уничтожь сломай убрать удалить хочу хочешь можно надо нужно пожалуйста слушай смотри смотрите короче блин типа ладно окей ок привет пока спасибо эй эээ ммм вау круто класс нашёл нашел нашла копать копаю много мало какой какая какие такой такая такие тоже чувак бро братан быстро сюда туда снова опять вообще кстати значит";
	private static final String FILLER_PL = "a ale albo bo by być co czy do dla gdzie i ich ja jak jest już mi mnie może na nie no o od oraz po pod proszę przez się ta tak te ten to tu tutaj ty w we wszystko wszystkie z za że żeby usuń zniszcz weź daj chcę chce kurde dobra okej ok hej cześć eee yyy bla tam teraz jeszcze bardzo mój moje tego tej tym sobie mam masz ma był była było będzie coś nic tylko też więc potem gdy kiedy wow super fajnie patrz zobacz wiesz chodź idź stary ziom ziomek znalazłem znalazłam mamy tych tę tą jakiś jakieś jaki jaka cały całe całą wszędzie tamten dawaj szybko zabierz wywal wyrzuć kopać kopię zniknij niech halo dzięki dziękuję";
	private static final String FILLER = "a about after again all also always am an and any anything are around as ask at away back bad be because been before being better big blah both but by can can't come could day delete destroy did do does doing don't done down each eat even ever every everything find first for from get gets getting give go goes going gone good got gotta had has have he hello help her here hey hi him his how i i'm if in into is it it's its just keep kill kind know last let let's like look lot make man many may maybe me mean mine more most much must my need never new next nice no not now of off oh ok okay on one only or other our out over please pretty put really remove right said say see she should so some something stop take than thank thanks that that's the their them then there these they thing things think this those to too two uh um up us vanish very want wanna was way we well were what when where which while who why will with without would wow yeah yes yet you your gonna rid literally actually basically found finding lots bunch dig digging mining mined break breaking under near front behind below above there's here's i've you've we've saw seen looking guys guy bro dude cool awesome wait hold";

	public volatile State state = State.LOADING;
	public volatile String error = "";
	public volatile int progress;
	public volatile boolean enabled = true;
	public volatile boolean inWorld;
	public volatile boolean micOpen;
	public volatile String partial = "";
	public volatile float level;
	public volatile String micName = "";
	private volatile String micDevice;
	private volatile boolean reopen;
	public volatile boolean pushToTalk;
	public volatile boolean talking;
	private long lastTalk;
	private boolean flushPending;
	public final Queue<String> heard = new ConcurrentLinkedQueue<>();

	private final Path dir = FabricLoader.getInstance().getConfigDir().resolve("voiceblocks");
	private Model model;
	private VoskRecognizer recognizer;
	private volatile Language language = Language.ENGLISH;
	private volatile boolean languageChanged;
	public volatile Map<String, Map<Identifier, String>> names = Map.of();
	private TargetDataLine line;
	private int channels = 1;
	private float recognizerRate;
	private String grammar;
	private byte[] mono = new byte[0];
	private long alDevice;
	private ByteBuffer alBuf;
	private Map<String, Set<Identifier>> keys = Map.of();
	private Map<String, String> plurals = Map.of();
	private volatile Set<String> stemPieces = Set.of();
	private volatile Language stemming;
	private static final String[] PL_ENDINGS = {"owych", "owego", "owej", "owym", "ami", "ach", "owi", "ego", "emu", "ych", "ymi", "ich", "imi", "iej", "iem", "owy", "owa", "owe", "ia", "iu", "ii", "io", "ie", "ią", "ię", "om", "ów", "ej", "em", "ym", "im", "ą", "ę", "a", "e", "i", "o", "u", "y"};
	private static final String[] PL_FORMS = {"", "a", "e", "i", "o", "u", "y", "ą", "ę", "ie", "ia", "iu", "ię", "ią", "em", "om", "ów", "ami", "ach", "owi", "owy", "owa", "owe", "ej", "ego", "ym"};

	static String stemPl(String word) {
		String w = word;
		if (w.isEmpty()) return w;
		char last = w.charAt(w.length() - 1);
		if (last == 'ń') w = w.substring(0, w.length() - 1) + "ni";
		else if (last == 'ć') w = w.substring(0, w.length() - 1) + "ci";
		else if (last == 'ś') w = w.substring(0, w.length() - 1) + "si";
		else if (last == 'ź') w = w.substring(0, w.length() - 1) + "zi";
		for (String e : PL_ENDINGS) {
			if (w.endsWith(e) && w.length() - e.length() >= 3) {
				w = w.substring(0, w.length() - e.length());
				break;
			}
		}
		if (w.endsWith("ek") && w.length() > 4) w = w.substring(0, w.length() - 2) + "k";
		return w;
	}

	private static final String[] RU_ENDINGS = {"иями", "ями", "ами", "ыми", "ими", "ого", "его", "ому", "ему", "ешь", "ах", "ях", "ой", "ей", "ий", "ый", "ая", "яя", "ое", "ее", "ые", "ие", "ую", "юю", "ом", "ем", "ам", "ям", "ов", "ев", "ых", "их", "ым", "им", "ия", "ию", "ии", "ье", "ья", "ью", "ьи", "ь", "а", "я", "о", "е", "ы", "и", "у", "ю", "й"};
	private static final String[] RU_FORMS = {"", "а", "я", "о", "е", "ы", "и", "у", "ю", "ь", "ой", "ей", "ом", "ем", "ам", "ям", "ами", "ями", "ах", "ях", "ов", "ев", "ый", "ий", "ая", "яя", "ое", "ее", "ые", "ие", "ую", "юю", "ого", "его", "ому", "ему", "ых", "их", "ым", "им", "ыми", "ими"};

	private static final Map<String, List<String>> EXTRA_RU = Map.of(
		"grass_block", List.of("трава", "травяной блок", "блок травы"),
		"netherrack", List.of("адский камень"),
		"cobblestone", List.of("кобблстоун")
	);
	private static final Set<String> RU_ADJ = Set.of("ыми", "ими", "ого", "его", "ому", "ему", "ой", "ей", "ий", "ый", "ая", "яя", "ое", "ее", "ые", "ие", "ую", "юю", "ых", "их", "ым", "им");

	private static String stemRuBase(String word) {
		String w = word.replace('ё', 'е');
		for (String e : RU_ENDINGS) {
			if (w.endsWith(e) && w.length() - e.length() >= 3) return w.substring(0, w.length() - e.length());
		}
		return w;
	}

	static String stemRu(String word) {
		String full = word.replace('ё', 'е');
		String w = stemRuBase(full);
		boolean adj = full.length() > w.length() && RU_ADJ.contains(full.substring(w.length()));
		if (adj) {
			for (String s : new String[]{"нн", "ск", "ов", "ев", "н"}) {
				if (w.endsWith(s) && w.length() - s.length() >= 3) {
					w = w.substring(0, w.length() - s.length());
					break;
				}
			}
			if (w.endsWith("ь") && w.length() > 3) w = w.substring(0, w.length() - 1);
		}
		if (w.length() > 4 && (w.endsWith("ок") || w.endsWith("ек") || w.endsWith("ен"))) w = w.substring(0, w.length() - 2) + w.charAt(w.length() - 1);
		return w;
	}

	private static List<String> formsRu(String word) {
		String st = stemRu(word);
		List<String> bases = new ArrayList<>(List.of(st, stemRuBase(word)));
		if (st.length() > 3 && (st.endsWith("к") || st.endsWith("н"))) {
			String head = st.substring(0, st.length() - 1), tail = st.substring(st.length() - 1);
			bases.add(head + "о" + tail);
			bases.add(head + "е" + tail);
		}
		List<String> out = new ArrayList<>();
		for (String b : bases) {
			for (String e : RU_FORMS) out.add(b + e);
		}
		return out;
	}

	static String stem(Language lang, String word) {
		return lang == Language.POLISH ? stemPl(word) : lang == Language.RUSSIAN ? stemRu(word) : word;
	}

	private static List<String> formsPl(String word) {
		String st = stemPl(word);
		List<String> bases = new ArrayList<>(List.of(st));
		if (st.endsWith("k") && st.length() > 3) bases.add(st.substring(0, st.length() - 1) + "ek");
		if (st.endsWith("n")) bases.add(st.substring(0, st.length() - 1) + "ń");
		if (st.endsWith("c")) bases.add(st.substring(0, st.length() - 1) + "ć");
		if (st.endsWith("s")) bases.add(st.substring(0, st.length() - 1) + "ś");
		List<String> out = new ArrayList<>();
		for (String b : bases) {
			for (String e : PL_FORMS) out.add(b + e);
		}
		return out;
	}

	public SpeechEngine() {
		Properties p = new Properties();
		try (InputStream in = Files.newInputStream(dir.resolve("settings.properties"))) {
			p.load(in);
		} catch (IOException ignored) {
		}
		String mic = p.getProperty("mic", "");
		micDevice = mic.isEmpty() ? null : mic;
		pushToTalk = "push".equals(p.getProperty("mode"));
		language = Language.of(p.getProperty("language", "en"));
	}

	public Language getLanguage() {
		return language;
	}

	public void setLanguage(Language lang) {
		if (lang == language) return;
		language = lang;
		languageChanged = true;
		save();
	}

	public void setPushToTalk(boolean push) {
		pushToTalk = push;
		save();
	}

	public String getMicDevice() {
		return micDevice;
	}

	public void setMicDevice(String device) {
		micDevice = device;
		reopen = true;
		save();
	}

	private void save() {
		Properties p = new Properties();
		String device = micDevice;
		p.setProperty("mic", device == null ? "" : device);
		p.setProperty("mode", pushToTalk ? "push" : "auto");
		p.setProperty("language", language.code);
		try {
			Files.createDirectories(dir);
			try (OutputStream out = Files.newOutputStream(dir.resolve("settings.properties"))) {
				p.store(out, "Voice Blocks");
			}
		} catch (IOException e) {
			VoiceBlocks.LOG.warn("Could not save settings", e);
		}
	}

	public static List<String> listDevices() {
		try {
			List<String> list = ALUtil.getStringList(0L, ALC11.ALC_CAPTURE_DEVICE_SPECIFIER);
			return list == null ? List.of() : list;
		} catch (Throwable e) {
			return List.of();
		}
	}

	public static String prettyName(String device) {
		return device.startsWith("OpenAL Soft on ") ? device.substring(15) : device;
	}

	public void start() {
		Thread t = new Thread(this::run, "Voice Blocks Speech");
		t.setDaemon(true);
		t.start();
	}

	public List<Identifier> findBlocks(String text) {
		String[] words = text.replace("[unk]", " ").trim().split(" +");
		for (int w = 0; w < words.length; w++) {
			words[w] = plurals.getOrDefault(words[w], words[w]);
			Language st = stemming;
			if (st != null && !stemPieces.contains(words[w])) words[w] = stem(st, words[w]);
		}
		Set<Identifier> found = new LinkedHashSet<>();
		int i = 0;
		while (i < words.length) {
			int matched = 0;
			for (int len = Math.min(8, words.length - i); len >= 1; len--) {
				Set<Identifier> ids = keys.get(String.join(" ", Arrays.copyOfRange(words, i, i + len)));
				if (ids != null) {
					found.addAll(ids);
					matched = len;
					break;
				}
			}
			i += Math.max(1, matched);
		}
		List<Identifier> list = new ArrayList<>(found);
		return list.size() > MAX_IDS ? list.subList(0, MAX_IDS) : list;
	}

	private void run() {
		while (true) {
			Language lang = language;
			languageChanged = false;
			closeMic();
			if (recognizer != null) {
				recognizer.close();
				recognizer = null;
			}
			if (model != null) {
				model.close();
				model = null;
			}
			try {
				Path modelDir = dir.resolve(lang.model);
				if (!Files.exists(modelDir.resolve("am").resolve("final.mdl"))) {
					state = State.DOWNLOADING;
					progress = 0;
					download(lang);
				}
				state = State.LOADING;
				VoskRecognizer.lib();
				model = new Model(modelDir.toString());
				buildRecognizer(lang);
				state = State.READY;
				error = "";
			} catch (Throwable e) {
				VoiceBlocks.LOG.error("Speech setup failed", e);
				error = e.getClass().getSimpleName() + ": " + e.getMessage();
				state = State.ERROR;
				while (!languageChanged) {
					try {
						Thread.sleep(200);
					} catch (InterruptedException ie) {
						return;
					}
				}
				continue;
			}
			if (!listen()) return;
		}
	}

	private boolean listen() {
		byte[] buf = new byte[0];
		while (!languageChanged) {
			try {
				if (!enabled || !inWorld || reopen) {
					reopen = false;
					closeMic();
					Thread.sleep(100);
					continue;
				}
				if (line == null && alDevice == 0) {
					openMic();
					int frameBytes = 2 * channels;
					buf = new byte[Math.max(frameBytes, (int) (recognizerRate / 10) * frameBytes)];
				}
				int n = alDevice != 0 ? readOpenAl(buf) : line.read(buf, 0, buf.length);
				if (n <= 0) continue;
				int monoLen = toMono(buf, n);
				int peak = 0;
				for (int i = 0; i + 1 < monoLen; i += 2) peak = Math.max(peak, Math.abs((short) ((mono[i] & 0xff) | (mono[i + 1] << 8))));
				level = Math.max(peak / 32768f, level * 0.85f);
				long now = System.currentTimeMillis();
				if (talking) lastTalk = now;
				if (pushToTalk && now - lastTalk > 300) {
					if (flushPending) {
						flushPending = false;
						String text = textOf(recognizer.finalResult(), "text");
						if (!text.isBlank()) heard.add(text);
						recognizer.reset();
					}
					partial = "";
					continue;
				}
				flushPending = pushToTalk;
				if (recognizer.accept(mono, monoLen)) {
					partial = "";
					String text = textOf(recognizer.result(), "text");
					if (!text.isBlank()) heard.add(text);
				} else {
					partial = textOf(recognizer.partialResult(), "partial").replace("[unk]", "").trim();
				}
			} catch (InterruptedException e) {
				return false;
			} catch (Throwable e) {
				VoiceBlocks.LOG.error("Microphone error", e);
				error = "Mic: " + e.getMessage();
				closeMic();
				enabled = false;
			}
		}
		return true;
	}

	private static String textOf(String json, String field) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		return o.has(field) ? o.get(field).getAsString() : "";
	}

	private void openMic() throws Exception {
		String alError = openOpenAl();
		if (alError == null) return;
		try {
			openJavaSound();
		} catch (Exception e) {
			throw new IllegalStateException("OpenAL: " + alError + " / Java: " + e.getMessage());
		}
	}

	private String openOpenAl() {
		try {
			int samples = 1600;
			String wanted = micDevice;
			long dev = wanted == null ? 0 : ALC11.alcCaptureOpenDevice(wanted, 16000, AL10.AL_FORMAT_MONO16, samples * 4);
			if (dev == 0 && wanted != null) VoiceBlocks.LOG.warn("Selected mic not available, using default: {}", wanted);
			if (dev == 0) dev = ALC11.alcCaptureOpenDevice((ByteBuffer) null, 16000, AL10.AL_FORMAT_MONO16, samples * 4);
			if (dev == 0) return "no capture device";
			ALC11.alcCaptureStart(dev);
			alDevice = dev;
			alBuf = MemoryUtil.memAlloc(samples * 2);
			channels = 1;
			useRate(16000f);
			micName = prettyName(String.valueOf(ALC10.alcGetString(dev, ALC11.ALC_CAPTURE_DEVICE_SPECIFIER)));
			micOpen = true;
			error = "";
			VoiceBlocks.LOG.info("Microphone opened with OpenAL: {}", micName);
			return null;
		} catch (Throwable e) {
			VoiceBlocks.LOG.warn("OpenAL capture failed", e);
			return e.getClass().getSimpleName() + " " + e.getMessage();
		}
	}

	private int readOpenAl(byte[] buf) throws InterruptedException {
		int samples = alBuf.capacity() / 2;
		while (ALC10.alcGetInteger(alDevice, ALC11.ALC_CAPTURE_SAMPLES) < samples) {
			if (!enabled || !inWorld || reopen) return 0;
			Thread.sleep(10);
		}
		alBuf.clear();
		ALC11.alcCaptureSamples(alDevice, alBuf, samples);
		int n = Math.min(buf.length, samples * 2);
		alBuf.get(0, buf, 0, n);
		return n;
	}

	private void openJavaSound() throws Exception {
		List<Mixer.Info> mixers = new ArrayList<>();
		mixers.add(null);
		for (Mixer.Info info : AudioSystem.getMixerInfo()) {
			if (AudioSystem.getMixer(info).isLineSupported(new Line.Info(TargetDataLine.class))) mixers.add(info);
		}
		Exception last = null;
		for (Mixer.Info mixer : mixers) {
			for (int ch = 1; ch <= 2; ch++) {
				for (float rate : RATES) {
					AudioFormat fmt = new AudioFormat(rate, 16, ch, true, false);
					DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
					try {
						TargetDataLine l = (TargetDataLine) (mixer == null ? AudioSystem.getLine(info) : AudioSystem.getMixer(mixer).getLine(info));
						l.open(fmt, (int) rate * ch);
						l.start();
						line = l;
						channels = ch;
						useRate(rate);
						micOpen = true;
						error = "";
						micName = mixer == null ? "Default device" : mixer.getName();
						VoiceBlocks.LOG.info("Microphone opened: {} on {}", fmt, mixer == null ? "default device" : mixer.getName());
						return;
					} catch (Exception e) {
						last = e;
					}
				}
			}
		}
		throw last != null ? last : new IllegalStateException("no microphone found");
	}

	private void useRate(float rate) throws IOException {
		if (recognizer != null && recognizerRate == rate) return;
		if (recognizer != null) recognizer.close();
		recognizer = new VoskRecognizer(model, rate, grammar);
		recognizerRate = rate;
	}

	private int toMono(byte[] buf, int n) {
		if (channels == 1) {
			if (mono.length < n) mono = new byte[n];
			System.arraycopy(buf, 0, mono, 0, n);
			return n;
		}
		int frames = n / (2 * channels);
		if (mono.length < frames * 2) mono = new byte[frames * 2];
		for (int i = 0; i < frames; i++) {
			int sum = 0;
			for (int c = 0; c < channels; c++) {
				int o = (i * channels + c) * 2;
				sum += (short) ((buf[o] & 0xff) | (buf[o + 1] << 8));
			}
			int v = sum / channels;
			mono[i * 2] = (byte) v;
			mono[i * 2 + 1] = (byte) (v >> 8);
		}
		return frames * 2;
	}

	private void closeMic() {
		if (alDevice != 0) {
			ALC11.alcCaptureStop(alDevice);
			ALC11.alcCaptureCloseDevice(alDevice);
			alDevice = 0;
			MemoryUtil.memFree(alBuf);
			alBuf = null;
		}
		if (line != null) {
			line.stop();
			line.close();
			line = null;
		}
		if (recognizer != null) recognizer.reset();
		micOpen = false;
		partial = "";
		level = 0;
	}

	private void buildRecognizer(Language lang) throws IOException {
		boolean nativeNames = lang.langFile != null;
		Map<Identifier, String> langNames = names.getOrDefault(lang.code, Map.of());
		Set<String> notAlone = lang == Language.POLISH ? NOT_ALONE_PL : lang == Language.RUSSIAN ? NOT_ALONE_RU : NOT_ALONE;
		Map<String, Set<Identifier>> k = new HashMap<>();
		Set<String> fullNames = new LinkedHashSet<>();
		Set<String> singleWords = new LinkedHashSet<>();
		Set<String> pieces = new HashSet<>();
		List<String> skipped = new ArrayList<>();
		for (Identifier id : Registries.BLOCK.getIds()) {
			if (Registries.BLOCK.get(id).getDefaultState().isAir()) continue;
			List<List<String>> variants = nativeNames ? new ArrayList<>(speakableNative(langNames.get(id))) : speakable(id.getPath());
			if (lang == Language.RUSSIAN) {
				List<String> extra = new ArrayList<>(EXTRA_RU.getOrDefault(id.getPath(), List.of()));
				if (id.getPath().endsWith("_leaves")) extra.add("листва");
				for (String e : extra) variants.addAll(speakableNative(e));
			}
			if (variants.isEmpty()) {
				skipped.add(id.getPath());
				continue;
			}
			for (List<String> units : variants) {
				fullNames.add(String.join(" ", units));
				List<String> ku = new ArrayList<>();
				for (String u : units) {
					if (u.contains(" ") && lang == Language.RUSSIAN) {
						List<String> st = new ArrayList<>();
						for (String piece : u.split(" ")) st.add(stem(lang, piece));
						ku.add(String.join(" ", st));
					} else if (u.contains(" ")) {
						pieces.addAll(Arrays.asList(u.split(" ")));
						ku.add(u);
					} else {
						ku.add(stem(lang, u));
					}
				}
				for (int a = 0; a < units.size(); a++) {
					for (int b = a + 1; b <= units.size(); b++) {
						if (b - a == 1 && notAlone.contains(units.get(a))) continue;
						k.computeIfAbsent(String.join(" ", ku.subList(a, b)), x -> new LinkedHashSet<>()).add(id);
					}
					if (!units.get(a).contains(" ")) singleWords.add(units.get(a));
				}
			}
		}
		Map<String, String> pl = new HashMap<>();
		for (String w : nativeNames ? Set.<String>of() : singleWords) {
			List<String> forms = new ArrayList<>(List.of(w + "s", w + "es"));
			if (w.endsWith("y")) forms.add(w.substring(0, w.length() - 1) + "ies");
			if (w.endsWith("f")) forms.add(w.substring(0, w.length() - 1) + "ves");
			for (String f : forms) {
				if (!singleWords.contains(f) && !pl.containsKey(f) && known(f)) pl.put(f, w);
			}
		}
		keys = k;
		plurals = pl;
		JsonArray g = new JsonArray();
		for (String p : fullNames) g.add(p);
		for (String w : singleWords) g.add(w);
		for (String w : pl.keySet()) g.add(w);
		int fillers = 0;
		for (String w : (lang == Language.POLISH ? FILLER_PL : lang == Language.RUSSIAN ? FILLER_RU : FILLER).split(" ")) {
			if (!w.isEmpty() && !singleWords.contains(w) && !pl.containsKey(w) && known(w)) {
				g.add(w);
				fillers++;
			}
		}
		int forms = 0;
		if (nativeNames) {
			Set<String> inGrammar = new HashSet<>(singleWords);
			for (String w : singleWords) {
				for (String f : lang == Language.POLISH ? formsPl(w) : formsRu(w)) {
					if (inGrammar.add(f) && known(f)) {
						g.add(f);
						forms++;
					}
				}
			}
		}
		stemPieces = lang == Language.RUSSIAN ? Set.of() : pieces;
		stemming = nativeNames ? lang : null;
		VoiceBlocks.LOG.info("Voice Blocks added {} word forms", forms);
		g.add("[unk]");
		grammar = g.toString();
		if (recognizer != null) recognizer.close();
		recognizer = null;
		recognizerRate = 0;
		useRate(16000f);
		VoiceBlocks.LOG.info("Voice Blocks [{}] knows {} blocks, {} trigger phrases, {} plurals, {} filler words, can't say {}: {}", lang.label, fullNames.size(), k.size(), pl.size(), fillers, skipped.size(), skipped);
	}

	private List<List<String>> speakable(String path) {
		List<List<String>> results = new ArrayList<>();
		results.add(List.of());
		for (String word : path.split("_")) {
			if (word.isEmpty()) continue;
			List<String> options = new ArrayList<>();
			for (String alt : SOUNDS_LIKE.getOrDefault(word, List.of())) {
				if (allKnown(alt)) options.add(alt);
			}
			if (options.isEmpty() && known(word)) options.add(word);
			if (options.isEmpty()) {
				String split = split(word);
				if (split != null) options.add(split);
			}
			if (options.isEmpty()) return List.of();
			List<List<String>> next = new ArrayList<>();
			for (List<String> r : results) {
				for (String o : options) {
					if (next.size() >= 6) break;
					List<String> units = new ArrayList<>(r);
					units.add(o);
					next.add(units);
				}
			}
			results = next;
		}
		results.removeIf(List::isEmpty);
		return results;
	}

	private List<List<String>> speakableNative(String name) {
		if (name == null) return List.of();
		List<String> units = new ArrayList<>();
		for (String word : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim().split(" ")) {
			if (word.isEmpty()) continue;
			if (!known(word) && word.indexOf('ё') >= 0 && known(word.replace('ё', 'е'))) word = word.replace('ё', 'е');
			String unit = known(word) ? word : segment(word);
			if (unit != null) units.add(unit);
		}
		return units.isEmpty() ? List.of() : List.of(units);
	}

	private String segment(String word) {
		int n = word.length();
		int[] best = new int[n + 1];
		int[] from = new int[n + 1];
		Arrays.fill(best, Integer.MAX_VALUE);
		best[0] = 0;
		for (int e = 1; e <= n; e++) {
			for (int st = Math.max(0, e - 15); st < e; st++) {
				if (best[st] == Integer.MAX_VALUE || best[st] + 1 >= best[e]) continue;
				String piece = word.substring(st, e);
				if (piece.length() < 2 && "aiouwzавикосяу".indexOf(piece.charAt(0)) < 0) continue;
				if (!known(piece)) continue;
				best[e] = best[st] + 1;
				from[e] = st;
			}
		}
		if (best[n] > 4) return null;
		List<String> parts = new ArrayList<>();
		for (int e = n; e > 0; e = from[e]) parts.add(0, word.substring(from[e], e));
		return String.join(" ", parts);
	}

	private boolean allKnown(String phrase) {
		for (String w : phrase.split(" ")) {
			if (!known(w)) return false;
		}
		return true;
	}

	private String split(String word) {
		for (int i = 3; i <= word.length() - 3; i++) {
			String a = word.substring(0, i), b = word.substring(i);
			if (known(a) && known(b)) {
				VoiceBlocks.LOG.info("Split {} -> {} {}", word, a, b);
				return a + " " + b;
			}
		}
		for (int i = word.length() - 2; i >= 2; i--) {
			String a = word.substring(0, i), b = word.substring(i);
			if (known(a) && known(b)) {
				VoiceBlocks.LOG.info("Split {} -> {} {}", word, a, b);
				return a + " " + b;
			}
		}
		return null;
	}

	private boolean known(String word) {
		return VoskRecognizer.knows(model, word);
	}

	private void download(Language lang) throws Exception {
		Files.createDirectories(dir);
		Path zip = dir.resolve(lang.model + ".zip.part");
		HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
		HttpResponse<InputStream> res = http.send(HttpRequest.newBuilder(URI.create("https://alphacephei.com/vosk/models/" + lang.model + ".zip")).build(), HttpResponse.BodyHandlers.ofInputStream());
		if (res.statusCode() != 200) throw new IOException("Model download failed: HTTP " + res.statusCode());
		long total = res.headers().firstValueAsLong("content-length").orElse(lang.size);
		try (InputStream in = res.body(); OutputStream out = Files.newOutputStream(zip)) {
			byte[] b = new byte[65536];
			long done = 0;
			int n;
			while ((n = in.read(b)) > 0) {
				out.write(b, 0, n);
				done += n;
				progress = (int) (done * 100 / total);
			}
		}
		Path root = dir.toAbsolutePath().normalize();
		try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(zip))) {
			ZipEntry e;
			while ((e = zin.getNextEntry()) != null) {
				Path target = root.resolve(e.getName()).normalize();
				if (!target.startsWith(root)) continue;
				if (e.isDirectory()) {
					Files.createDirectories(target);
				} else {
					Files.createDirectories(target.getParent());
					Files.copy(zin, target, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		Files.deleteIfExists(zip);
	}
}
