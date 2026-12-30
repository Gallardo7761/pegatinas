package es.killobyte.pegatinas;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import android.content.Context;

final class Packs {

	static final Pattern UUID = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
	private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]{1,100}");

	private static final int MAX_STICKERS = 30;
	private static final int MAX_FILE = 1024 * 1024;
	private static final int MAX_TEXT = 1024;
	static final String DEFAULT_EMOJI = "🙂";

	record Pack(String id, String title, String author, int version, boolean animated, List<String> stickers) {}

	private Packs() {}

	static File root(Context ctx) {
		return new File(ctx.getFilesDir(), "packs");
	}

	static File dir(Context ctx, String id) {
		return new File(root(ctx), id);
	}

	static Pack download(Context ctx, String id) throws IOException {
		if (!UUID.matcher(id).matches()) throw new IOException("Pack no válido");

		var conn = (HttpURLConnection) new URL(BuildConfig.API_URL + "/packs/" + id + "/download").openConnection();
		conn.setConnectTimeout(10_000);
		conn.setReadTimeout(30_000);
		try {
			int code = conn.getResponseCode();
			if (code == 404) throw new IOException("Ese pack ya no existe");
			if (code != 200) throw new IOException("El servidor respondió " + code);

			File tmp = new File(root(ctx), id + ".tmp");
			deleteTree(tmp);
			if (!tmp.mkdirs()) throw new IOException("No se pudo crear " + tmp);
			try (var in = conn.getInputStream()) {
				unzip(in, tmp);
			}

			Pack old = read(ctx, id);
			Pack pack = finish(tmp, id, old == null ? 1 : old.version() + 1);
			swap(tmp, dir(ctx, id));
			return pack;
		}
		finally {
			conn.disconnect();
		}
	}

	private static void unzip(InputStream in, File dest) throws IOException {
		int webps = 0;
		try (var zip = new ZipInputStream(in)) {
			ZipEntry e;
			while ((e = zip.getNextEntry()) != null) {
				String name = e.getName();
				if (e.isDirectory() || !SAFE_NAME.matcher(name).matches()) continue;
				boolean webp = name.endsWith(".webp");
				boolean text = name.equals("title.txt") || name.equals("author.txt");
				if (!webp && !text && !name.equals("tray.png")) continue;
				if (webp && ++webps > MAX_STICKERS) throw new IOException("El pack tiene más de " + MAX_STICKERS + " stickers");
				copy(zip, new File(dest, name), text ? MAX_TEXT : MAX_FILE);
			}
		}
	}

	private static Pack finish(File dir, String id, int version) throws IOException {
		String[] names = dir.list((d, n) -> n.endsWith(".webp"));
		if (names == null || names.length < 3) throw new IOException("El pack necesita al menos 3 stickers");
		if (!new File(dir, "tray.png").isFile()) throw new IOException("El pack no trae icono");
		Arrays.sort(names);

		int animatedCount = 0;
		for (String n : names) if (isAnimatedWebp(new File(dir, n))) animatedCount++;

		if (animatedCount != 0 && animatedCount != names.length)
			throw new IOException("El pack mezcla stickers animados y estáticos y WhatsApp no lo acepta");
		boolean animated = animatedCount > 0;

		String title = readText(new File(dir, "title.txt"), "Pegatinas");
		String author = readText(new File(dir, "author.txt"), "Pegatinas");

		var p = new Properties();
		p.setProperty("title", title);
		p.setProperty("author", author);
		p.setProperty("version", Integer.toString(version));
		p.setProperty("animated", Boolean.toString(animated));
		p.setProperty("stickers", String.join("/", names));
		try (OutputStream out = new FileOutputStream(new File(dir, "meta.properties"))) {
			p.store(new java.io.OutputStreamWriter(out, StandardCharsets.UTF_8), null);
		}
		return new Pack(id, title, author, version, animated, Arrays.asList(names));
	}

	private static void swap(File tmp, File dest) throws IOException {
		File old = new File(dest.getPath() + ".old");
		deleteTree(old);
		if (dest.exists() && !dest.renameTo(old)) throw new IOException("No se pudo reemplazar el pack");
		if (!tmp.renameTo(dest)) throw new IOException("No se pudo guardar el pack");
		deleteTree(old);
	}

	static Pack read(Context ctx, String id) {
		File meta = new File(dir(ctx, id), "meta.properties");
		if (!meta.isFile()) return null;
		var p = new Properties();
		try (var in = new java.io.InputStreamReader(new FileInputStream(meta), StandardCharsets.UTF_8)) {
			p.load(in);
		}
		catch (IOException e) {
			return null;
		}
		return new Pack(id, p.getProperty("title"), p.getProperty("author"),
			Integer.parseInt(p.getProperty("version", "1")), Boolean.parseBoolean(p.getProperty("animated")),
			Arrays.asList(p.getProperty("stickers", "").split("/")));
	}

	static List<Pack> all(Context ctx) {
		var out = new ArrayList<Pack>();
		String[] ids = root(ctx).list();
		if (ids == null) return out;
		for (String id : ids) {
			if (!UUID.matcher(id).matches()) continue;
			Pack p = read(ctx, id);
			if (p != null) out.add(p);
		}
		return out;
	}

	private static boolean isAnimatedWebp(File f) throws IOException {
		byte[] h = new byte[21];
		try (var in = new FileInputStream(f)) {
			if (readFully(in, h) < h.length) return false;
		}
		return new String(h, 12, 4, StandardCharsets.US_ASCII).equals("VP8X") && (h[20] & 0x02) != 0;
	}

	private static String readText(File f, String fallback) throws IOException {
		if (!f.isFile()) return fallback;
		byte[] b = new byte[MAX_TEXT];
		int n;
		try (var in = new FileInputStream(f)) {
			n = readFully(in, b);
		}
		String s = new String(b, 0, n, StandardCharsets.UTF_8).trim();
		if (s.isEmpty()) return fallback;
		return s.length() > 128 ? s.substring(0, 128) : s;
	}

	private static int readFully(InputStream in, byte[] b) throws IOException {
		int off = 0, n;
		while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
		return off;
	}

	private static void copy(InputStream in, File dest, int max) throws IOException {
		var buf = new byte[8192];
		int total = 0;
		try (OutputStream out = new FileOutputStream(dest)) {
			int n;
			while ((n = in.read(buf)) > 0) {
				total += n;
				if (total > max) throw new IOException(dest.getName() + " es demasiado grande");
				out.write(buf, 0, n);
			}
		}
	}

	static void deleteTree(File f) {
		File[] kids = f.listFiles();
		if (kids != null) for (File k : kids) deleteTree(k);
		f.delete();
	}
}
