# Pegatinas para Android

App sin interfaz que mete packs de [Pegatinas](https://pegatinas.killobyte.es) en WhatsApp de un toque.

La web abre `pegatinas://importar?pack=<uuid>` y la app:

1. descarga `/api/packs/<uuid>/download` (el mismo `.wastickers`),
2. lo descomprime en su almacenamiento interno,
3. lanza `com.whatsapp.intent.action.ENABLE_STICKER_PACK` y se cierra.

WhatsApp lee luego los stickers del `StickerProvider`, así que si se desinstala la app los packs desaparecen de WhatsApp.

## Compilar

```bash
./gradlew assembleDebug
```

Necesita el SDK de Android (`ANDROID_HOME` o `sdk.dir` en `local.properties`).

## Probar sin la web

```bash
adb shell am start -a android.intent.action.VIEW -d "pegatinas://importar?pack=<uuid>"
```
