package dev.tempn.voiceblocks.client;

import com.sun.jna.Function;
import com.sun.jna.Library;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;

final class VoskRecognizer implements AutoCloseable {
	private static NativeLibrary lib;
	private Pointer handle;

	static synchronized NativeLibrary lib() {
		if (lib == null) {
			LibVosk.setLogLevel(LogLevel.WARNINGS);
			lib = NativeLibrary.getInstance("libvosk", Map.of(Library.OPTION_CLASSLOADER, LibVosk.class.getClassLoader()));
		}
		return lib;
	}

	static Function fn(String name) {
		return lib().getFunction(name);
	}

	static byte[] utf8(String s) {
		return (s + "\0").getBytes(StandardCharsets.UTF_8);
	}

	static boolean knows(Model model, String word) {
		return fn("vosk_model_find_word").invokeInt(new Object[]{model.getPointer(), utf8(word)}) >= 0;
	}

	VoskRecognizer(Model model, float rate, String grammar) {
		handle = (Pointer) fn("vosk_recognizer_new_grm").invoke(Pointer.class, new Object[]{model.getPointer(), rate, utf8(grammar)});
		if (handle == null) throw new IllegalStateException("could not create speech recognizer");
	}

	boolean accept(byte[] data, int len) {
		return fn("vosk_recognizer_accept_waveform").invokeInt(new Object[]{handle, data, len}) != 0;
	}

	String result() {
		return text(fn("vosk_recognizer_result").invokePointer(new Object[]{handle}));
	}

	String partialResult() {
		return text(fn("vosk_recognizer_partial_result").invokePointer(new Object[]{handle}));
	}

	String finalResult() {
		return text(fn("vosk_recognizer_final_result").invokePointer(new Object[]{handle}));
	}

	void reset() {
		fn("vosk_recognizer_reset").invokeVoid(new Object[]{handle});
	}

	@Override
	public void close() {
		if (handle != null) {
			fn("vosk_recognizer_free").invokeVoid(new Object[]{handle});
			handle = null;
		}
	}

	private static String text(Pointer p) {
		return p == null ? "{}" : p.getString(0, "UTF-8");
	}
}
