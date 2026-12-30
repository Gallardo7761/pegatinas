package es.killobyte.pegatinas;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

/**
 * Contrato que espera WhatsApp (github.com/WhatsApp/stickers):
 *   content://<authority>/metadata                  todos los packs
 *   content://<authority>/metadata/<id>             uno
 *   content://<authority>/stickers/<id>             sus stickers
 *   content://<authority>/stickers_asset/<id>/<f>   el fichero (tray.png o .webp)
 */
public class StickerProvider extends ContentProvider {

	private static final int METADATA = 1, METADATA_ONE = 2, STICKERS = 3, ASSET = 4;

	private static final String[] PACK_COLUMNS = {
		"sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
		"android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
		"sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
		"sticker_pack_license_agreement_website", "image_data_version", "whatsapp_will_not_cache_stickers",
		"animated_sticker_pack",
	};
	private static final String[] STICKER_COLUMNS = { "sticker_file_name", "sticker_emoji", "sticker_accessibility_text" };

	private UriMatcher matcher;

	static String authority(Context ctx) {
		return ctx.getPackageName() + ".stickers";
	}

	@Override
	public boolean onCreate() {
		String auth = authority(getContext());
		matcher = new UriMatcher(UriMatcher.NO_MATCH);
		matcher.addURI(auth, "metadata", METADATA);
		matcher.addURI(auth, "metadata/*", METADATA_ONE);
		matcher.addURI(auth, "stickers/*", STICKERS);
		matcher.addURI(auth, "stickers_asset/*/*", ASSET);
		return true;
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
		Context ctx = getContext();
		switch (matcher.match(uri)) {
			case METADATA:
				return packs(Packs.all(ctx), uri);
			case METADATA_ONE: {
				Packs.Pack p = Packs.read(ctx, uri.getLastPathSegment());
				return packs(p == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(p), uri);
			}
			case STICKERS: {
				var c = new MatrixCursor(STICKER_COLUMNS);
				Packs.Pack p = Packs.read(ctx, uri.getLastPathSegment());
				if (p != null) for (String f : p.stickers()) c.addRow(new Object[] { f, Packs.DEFAULT_EMOJI, null });
				c.setNotificationUri(ctx.getContentResolver(), uri);
				return c;
			}
			default:
				throw new IllegalArgumentException("URI desconocida: " + uri);
		}
	}

	private Cursor packs(List<Packs.Pack> list, Uri uri) {
		var c = new MatrixCursor(PACK_COLUMNS);
		for (Packs.Pack p : list) {
			c.addRow(new Object[] {
				p.id(), p.title(), p.author(), "tray.png",
				"", "", "",
				"https://pegatinas.killobyte.es", "", "",
				Integer.toString(p.version()), 0, p.animated() ? 1 : 0,
			});
		}
		c.setNotificationUri(getContext().getContentResolver(), uri);
		return c;
	}

	@Override
	public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException {
		if (matcher.match(uri) != ASSET) throw new FileNotFoundException(uri.toString());
		List<String> seg = uri.getPathSegments();
		String id = seg.get(1), name = seg.get(2);
		Packs.Pack p = Packs.UUID.matcher(id).matches() ? Packs.read(getContext(), id) : null;
		if (p == null || !(name.equals("tray.png") || p.stickers().contains(name))) throw new FileNotFoundException(uri.toString());
		File f = new File(Packs.dir(getContext(), id), name);
		var pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
		return new AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
	}

	@Override
	public String getType(Uri uri) {
		String auth = authority(getContext());
		switch (matcher.match(uri)) {
			case METADATA: return "vnd.android.cursor.dir/vnd." + auth + ".metadata";
			case METADATA_ONE: return "vnd.android.cursor.item/vnd." + auth + ".metadata";
			case STICKERS: return "vnd.android.cursor.dir/vnd." + auth + ".stickers";
			case ASSET: return uri.getLastPathSegment().endsWith(".png") ? "image/png" : "image/webp";
			default: throw new IllegalArgumentException("URI desconocida: " + uri);
		}
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		throw new UnsupportedOperationException();
	}

	@Override
	public int delete(Uri uri, String selection, String[] args) {
		throw new UnsupportedOperationException();
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] args) {
		throw new UnsupportedOperationException();
	}
}
