package es.killobyte.pegatinas;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

public class ImportActivity extends Activity {

	private static final String TAG = "Pegatinas";
	private static final int ADD_PACK = 1;
	private static final String WHATSAPP = "com.whatsapp";
	private static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";

	@Override
	protected void onCreate(Bundle saved) {
		super.onCreate(saved);
		if (saved != null) return;

		Uri uri = getIntent().getData();
		String id = uri == null ? null : uri.getQueryParameter("pack");
		if (id == null || !Packs.UUID.matcher(id).matches()) {
			fail("Enlace no válido");
			return;
		}
		boolean wa = installed(WHATSAPP), business = installed(WHATSAPP_BUSINESS);
		if (!wa && !business) {
			fail("No tienes WhatsApp instalado");
			return;
		}

		Toast.makeText(this, "Importando pack…", Toast.LENGTH_SHORT).show();
		new Thread(() -> {
			try {
				Packs.Pack pack = Packs.download(this, id);
				runOnUiThread(() -> addToWhatsApp(pack, wa, business));
			}
			catch (Exception e) {
				Log.w(TAG, "No se pudo descargar " + id, e);
				runOnUiThread(() -> fail(e.getMessage() != null ? e.getMessage() : "No se pudo descargar el pack"));
			}
		}, "import-" + id).start();
	}

	private void addToWhatsApp(Packs.Pack pack, boolean wa, boolean business) {
		if (isFinishing() || isDestroyed()) return;
		var intent = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
			.putExtra("sticker_pack_id", pack.id())
			.putExtra("sticker_pack_authority", StickerProvider.authority(this))
			.putExtra("sticker_pack_name", pack.title());
		Intent launch = wa && business ? Intent.createChooser(intent, "Añadir a…")
			: intent.setPackage(wa ? WHATSAPP : WHATSAPP_BUSINESS);
		try {
			startActivityForResult(launch, ADD_PACK);
		}
		catch (ActivityNotFoundException e) {
			fail("Tu WhatsApp no admite packs de otras apps");
		}
	}

	@Override
	protected void onActivityResult(int request, int result, Intent data) {
		super.onActivityResult(request, result, data);
		if (request == ADD_PACK && result == RESULT_CANCELED && data != null) {
			String error = data.getStringExtra("validation_error");
			if (error != null) {
				Log.w(TAG, "WhatsApp rechazó el pack: " + error);
				Toast.makeText(this, "WhatsApp no aceptó el pack: " + error, Toast.LENGTH_LONG).show();
			}
		}
		finish();
	}

	private boolean installed(String pkg) {
		try {
			return getPackageManager().getApplicationInfo(pkg, 0).enabled;
		}
		catch (PackageManager.NameNotFoundException e) {
			return false;
		}
	}

	private void fail(String msg) {
		Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
		finish();
	}
}
