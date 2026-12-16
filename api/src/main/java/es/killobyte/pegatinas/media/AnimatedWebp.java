package es.killobyte.pegatinas.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Convierte un WebP estático en uno animado cuyos fotogramas son la misma imagen, para meterlo en un pack de
 * WhatsApp junto a stickers animados. Se monta el contenedor a mano porque libwebp (y ffmpeg) fusionan los
 * fotogramas idénticos y acaban sacando otra vez una imagen estática.
 */
public final class AnimatedWebp {

	static final int FRAMES = 2;
	static final int FRAME_MS = 1000;

	private AnimatedWebp() {
	}

	public static boolean isAnimated(Path webp) throws IOException {
		byte[] h = new byte[21];
		try (var in = Files.newInputStream(webp)) {
			if (in.readNBytes(h, 0, h.length) < h.length) {
				return false;
			}
		}
		return fourcc(h, 0).equals("RIFF") && fourcc(h, 8).equals("WEBP") && fourcc(h, 12).equals("VP8X") && (h[20] & 0x02) != 0;
	}

	public static byte[] fromStatic(byte[] webp) {
		ByteBuffer in = ByteBuffer.wrap(webp).order(ByteOrder.LITTLE_ENDIAN);
		if (webp.length < 12 || !fourcc(webp, 0).equals("RIFF") || !fourcc(webp, 8).equals("WEBP")) {
			throw new IllegalArgumentException("No es un WebP");
		}
		var image = new ByteArrayOutputStream();
		int width = 0;
		int height = 0;
		boolean alpha = false;
		for (int pos = 12; pos + 8 <= webp.length;) {
			String id = fourcc(webp, pos);
			int size = in.getInt(pos + 4);
			int data = pos + 8;
			if (size < 0 || data + size > webp.length) {
				throw new IllegalArgumentException("WebP truncado");
			}
			int end = Math.min(data + size + (size & 1), webp.length);
			switch (id) {
				case "VP8X" -> {
					if ((webp[data] & 0x02) != 0) {
						throw new IllegalArgumentException("Ya es animado");
					}
					width = u24(webp, data + 4) + 1;
					height = u24(webp, data + 7) + 1;
				}
				case "ALPH" -> {
					alpha = true;
					image.write(webp, pos, end - pos);
				}
				case "VP8 " -> {
					image.write(webp, pos, end - pos);
					if (width == 0) {
						width = in.getShort(data + 6) & 0x3fff;
						height = in.getShort(data + 8) & 0x3fff;
					}
				}
				case "VP8L" -> {
					image.write(webp, pos, end - pos);
					int bits = in.getInt(data + 1);
					width = (bits & 0x3fff) + 1;
					height = ((bits >>> 14) & 0x3fff) + 1;
					alpha |= ((bits >>> 28) & 1) == 1;
				}
				default -> {
					// ICCP, EXIF, XMP: fuera
				}
			}
			// Un tamaño impar lleva un byte de relleno que no cuenta en el tamaño
			pos = data + size + (size & 1);
		}
		if (image.size() == 0 || width == 0 || height == 0) {
			throw new IllegalArgumentException("WebP sin imagen");
		}

		var body = new ByteArrayOutputStream();
		body.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
		var vp8x = new ByteArrayOutputStream();
		vp8x.write(0x02 | (alpha ? 0x10 : 0));
		vp8x.writeBytes(new byte[3]);
		vp8x.writeBytes(u24(width - 1));
		vp8x.writeBytes(u24(height - 1));
		chunk(body, "VP8X", vp8x.toByteArray());
		// Fondo transparente, bucle infinito
		chunk(body, "ANIM", new byte[6]);
		var frame = new ByteArrayOutputStream();
		frame.writeBytes(u24(0));
		frame.writeBytes(u24(0));
		frame.writeBytes(u24(width - 1));
		frame.writeBytes(u24(height - 1));
		frame.writeBytes(u24(FRAME_MS));
		// Sin mezcla con el fotograma anterior
		frame.write(0x02);
		frame.writeBytes(image.toByteArray());
		byte[] anmf = frame.toByteArray();
		for (int i = 0; i < FRAMES; i++) {
			chunk(body, "ANMF", anmf);
		}

		var out = new ByteArrayOutputStream(body.size() + 8);
		out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
		out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size()).array());
		out.writeBytes(body.toByteArray());
		return out.toByteArray();
	}

	private static void chunk(ByteArrayOutputStream out, String id, byte[] payload) {
		out.writeBytes(id.getBytes(StandardCharsets.US_ASCII));
		out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.length).array());
		out.writeBytes(payload);
		if ((payload.length & 1) == 1) {
			out.write(0);
		}
	}

	private static String fourcc(byte[] b, int at) {
		return new String(b, at, 4, StandardCharsets.US_ASCII);
	}

	private static int u24(byte[] b, int at) {
		return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8 | (b[at + 2] & 0xff) << 16;
	}

	private static byte[] u24(int v) {
		return new byte[] { (byte) v, (byte) (v >> 8), (byte) (v >> 16) };
	}
}
