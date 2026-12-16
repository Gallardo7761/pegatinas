package es.killobyte.pegatinas.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import es.killobyte.pegatinas.config.PegatinasProperties;
import jakarta.annotation.PostConstruct;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class MediaService {

	private static final Logger log = LoggerFactory.getLogger(MediaService.class);

	static final int SIZE = 512;
	static final int TRAY = 96;
	static final long STATIC_MAX = 100_000;
	static final long ANIMATED_MAX = 500_000;
	static final int MAX_SECONDS = 10;

	private static final String FIT = "scale=%1$d:%1$d:force_original_aspect_ratio=decrease:flags=lanczos,format=rgba,"
			+ "pad=%1$d:%1$d:(ow-iw)/2:(oh-ih)/2:color=0x00000000";
	private static final int[] STATIC_QUALITY = { 90, 80, 70, 55, 40, 25 };
	private static final int[][] ANIMATED_STEPS = { { 75, 15 }, { 60, 15 }, { 50, 12 }, { 40, 10 }, { 30, 10 }, { 20, 8 }, { 15, 8 } };

	private static final Map<String, String> FORMATS = Map.ofEntries(
			Map.entry("png", "png"), Map.entry("apng", "png"), Map.entry("mjpeg", "jpg"),
			Map.entry("webp", "webp"), Map.entry("webp_anim", "webp"), Map.entry("gif", "gif"),
			Map.entry("vp8", "webm"), Map.entry("vp9", "webm"),
			Map.entry("h264", "mp4"), Map.entry("hevc", "mp4"), Map.entry("av1", "mp4"));

	private static final Map<String, String> ALPHA_DECODERS = Map.of("vp8", "libvpx", "vp9", "libvpx-vp9");

	private final PegatinasProperties.Media cfg;
	private final Storage storage;
	private final ObjectMapper json;
	private final Semaphore slots;
	private Set<String> decoders = Set.of();

	MediaService(PegatinasProperties props, Storage storage, ObjectMapper json) {
		this.cfg = props.media();
		this.storage = storage;
		this.json = json;
		this.slots = new Semaphore(Math.max(1, cfg.concurrency()), true);
	}

	@PostConstruct
	void checkFfmpeg() {
		String encoders = run(List.of(cfg.ffmpeg(), "-hide_banner", "-encoders")).stdout();
		if (!encoders.contains("libwebp_anim") || !encoders.contains(" libwebp ")) {
			throw new IllegalStateException(cfg.ffmpeg() + " no tiene los codificadores libwebp / libwebp_anim");
		}
		String all = run(List.of(cfg.ffmpeg(), "-hide_banner", "-decoders")).stdout();
		decoders = Set.copyOf(ALPHA_DECODERS.values().stream().filter(d -> all.contains(" " + d + " ")).toList());
		log.info("ffmpeg listo (decodificadores con alfa: {})", decoders);
	}

	public record Result(boolean animated, String format, long sizeBytes) {
	}

	/** Si falla, borra lo que haya escrito de {@code id}. */
	public Result convert(Path input, UUID id) {
		try {
			if (!slots.tryAcquire(cfg.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
				throw new MediaException("El servidor está ocupado convirtiendo otros stickers, prueba en un momento");
			}
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new MediaException("Conversión interrumpida");
		}
		Path out = storage.newTemp(".webp");
		try {
			Probe probe = probe(input);
			boolean animated = probe.animated();
			long size;
			if (animated) {
				size = encodeAnimated(input, probe, out);
				if (!AnimatedWebp.isAnimated(out)) {
					animated = false;
					size = encodeStatic(input, probe, out);
				}
			}
			else {
				size = encodeStatic(input, probe, out);
			}
			storage.publish(out, storage.sticker(id));
			run(List.of(cfg.ffmpeg(), "-v", "error", "-y", "-i", storage.sticker(id).toString(), "-frames:v", "1",
					"-vf", "scale=%1$d:%1$d:flags=lanczos".formatted(TRAY), "-c:v", "png", "-compression_level", "9",
					"-f", "image2", storage.tray(id).toString()));
			storage.publish(input, storage.original(id, probe.format()));
			return new Result(animated, probe.format(), size);
		}
		catch (IOException e) {
			storage.delete(id);
			throw new UncheckedIOException(e);
		}
		catch (RuntimeException e) {
			storage.delete(id);
			throw e;
		}
		finally {
			Storage.deleteQuietly(out);
			slots.release();
		}
	}

	record Probe(String codec, String format, int width, int height, boolean animated) {
	}

	Probe probe(Path input) {
		Run r;
		try {
			r = run(List.of(cfg.ffprobe(), "-v", "error", "-select_streams", "v:0", "-count_packets",
					"-show_entries", "stream=codec_name,width,height,nb_read_packets", "-of", "json", input.toString()));
		}
		catch (MediaException e) {
			throw new MediaException("No es una imagen ni un vídeo que se pueda leer");
		}
		JsonNode streams = json.readTree(r.stdout()).path("streams");
		if (!streams.isArray() || streams.isEmpty()) {
			throw new MediaException("No tiene imagen (¿es un audio?)");
		}
		JsonNode s = streams.get(0);
		String codec = s.path("codec_name").asString("");
		String format = FORMATS.get(codec);
		if (format == null) {
			throw new MediaException("Formato no soportado (" + codec + "). Sube WebP, PNG, JPG, GIF, WebM o MP4");
		}
		int w = s.path("width").asInt(0);
		int h = s.path("height").asInt(0);
		if (w <= 0 || h <= 0 || w > cfg.maxDimension() || h > cfg.maxDimension()) {
			throw new MediaException("Dimensiones no válidas (%d×%d, máximo %d px de lado)".formatted(w, h, cfg.maxDimension()));
		}
		int packets = Integer.parseInt(s.path("nb_read_packets").asString("1"));
		return new Probe(codec, format, w, h, packets > 1);
	}

	private long encodeStatic(Path input, Probe p, Path out) throws IOException {
		for (int q : STATIC_QUALITY) {
			var cmd = ffmpegInput(p, input);
			cmd.addAll(List.of("-frames:v", "1", "-vf", FIT.formatted(SIZE),
					"-c:v", "libwebp", "-lossless", "0", "-quality", String.valueOf(q), "-compression_level", "4",
					"-f", "webp", out.toString()));
			run(cmd);
			long size = Files.size(out);
			if (size <= STATIC_MAX) {
				return size;
			}
		}
		throw new MediaException("No se ha podido dejar por debajo de 100 KB sin destrozarlo; prueba con una imagen más sencilla");
	}

	private long encodeAnimated(Path input, Probe p, Path out) throws IOException {
		for (int[] step : ANIMATED_STEPS) {
			var cmd = ffmpegInput(p, input);
			cmd.addAll(List.of("-t", String.valueOf(MAX_SECONDS), "-an",
					"-vf", "fps=" + step[1] + "," + FIT.formatted(SIZE),
					"-c:v", "libwebp_anim", "-lossless", "0", "-quality", String.valueOf(step[0]),
					"-compression_level", "4", "-loop", "0", "-f", "webp", out.toString()));
			run(cmd);
			long size = Files.size(out);
			if (size <= ANIMATED_MAX) {
				return size;
			}
		}
		throw new MediaException("Animación demasiado pesada incluso a baja calidad; recórtala o simplifícala");
	}

	private List<String> ffmpegInput(Probe p, Path input) {
		var cmd = new ArrayList<>(List.of(cfg.ffmpeg(), "-v", "error", "-y"));
		String decoder = ALPHA_DECODERS.get(p.codec());
		if (decoder != null && decoders.contains(decoder)) {
			cmd.addAll(List.of("-c:v", decoder));
		}
		cmd.addAll(List.of("-i", input.toString()));
		return cmd;
	}

	record Run(String stdout, String stderr) {
	}

	// stdout y stderr se leen a la vez: si uno llena su buffer, el proceso se queda bloqueado
	private Run run(List<String> cmd) {
		Process proc;
		try {
			proc = new ProcessBuilder(cmd).start();
		}
		catch (IOException e) {
			throw new IllegalStateException("No se puede ejecutar " + cmd.getFirst() + ": ¿está instalado?", e);
		}
		var out = new ByteArrayOutputStream();
		var err = new ByteArrayOutputStream();
		Thread t1 = Thread.ofVirtual().start(() -> copy(proc.getInputStream(), out));
		Thread t2 = Thread.ofVirtual().start(() -> copy(proc.getErrorStream(), err));
		try {
			if (!proc.waitFor(cfg.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
				proc.destroyForcibly();
				throw new MediaException("La conversión ha tardado demasiado");
			}
			t1.join();
			t2.join();
		}
		catch (InterruptedException e) {
			proc.destroyForcibly();
			Thread.currentThread().interrupt();
			throw new MediaException("Conversión interrumpida");
		}
		var result = new Run(out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
		if (proc.exitValue() != 0) {
			log.debug("{} salió con {}: {}", cmd.getFirst(), proc.exitValue(), result.stderr());
			throw new MediaException("ffmpeg no ha podido procesar el fichero");
		}
		return result;
	}

	private static void copy(InputStream in, ByteArrayOutputStream out) {
		try (in) {
			in.transferTo(out);
		}
		catch (IOException ignored) {
			// el proceso murió
		}
	}
}
