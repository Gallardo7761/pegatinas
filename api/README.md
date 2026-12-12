# pegatinas-api

Spring Boot 4 (Java 25) + Postgres + ffmpeg. Implementa [API.md](../API.md).

## Cómo está hecho

- **Login**: la API es *cliente* OAuth2/OIDC de tu SSO (patrón BFF). El navegador solo ve la cookie de sesión `PEGATINAS_SESSION`; los tokens se quedan en el servidor. Al volver del SSO se da de alta o actualiza el usuario (`sub`, nombre, email).
- **CSRF**: cookie `XSRF-TOKEN` + cabecera `X-XSRF-TOKEN` (lo hace `src/api/http.js`).
- **Conversión** (necesita ffmpeg ≥ 9 para leer WebP animados): `ffprobe` decide si es animado; `ffmpeg` lo deja en WebP 512×512 dentro de los límites de WhatsApp, bajando calidad (y fps) por escalones si no cabe. Como mucho 2 ffmpeg a la vez. Al arrancar comprueba que ffmpeg tiene `libwebp` y `libwebp_anim`, y falla si no.
- **Base de datos**: Postgres con JDBC a pelo (`JdbcClient`) y migraciones Flyway (`src/main/resources/db/migration`). Etiquetas y emojis son `text[]`; la paginación es por keyset con índices a juego.
- **Ficheros** en `STORAGE_DIR`:
  ```
  stickers/{id}.webp    lo que se sirve y va en los packs
  trays/{id}.png        icono 96×96, por si es el del pack
  originals/{id}.{ext}  lo subido, por si hay que reconvertir algún día
  tmp/                  subidas a medias (mismo disco, para que los move sean atómicos)
  ```

## Configuración (variables de entorno)

| Variable | Por defecto | |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/pegatinas` | |
| `DB_USER` / `DB_PASSWORD` | `pegatinas` / `pegatinas` | |
| `OIDC_ISSUER_URI` | — | **Obligatoria** en producción. Ej. `https://sso.killobyte.es/realms/killobyte`. Se lee el discovery al arrancar |
| `OIDC_CLIENT_ID` / `OIDC_CLIENT_SECRET` | `pegatinas` / — | Cliente confidencial con *authorization code* y scopes `openid profile email` |
| `FRONTEND_URL` | `http://localhost:5173` | Origen de la web: a dónde se vuelve tras el login y único destino permitido en `?redirect=` |
| `STORAGE_DIR` | `/data/stickers` | En el contenedor; monta ahí `/mnt/storage/stickers` del host |
| `COOKIE_SECURE` | `true` | `false` solo si sirves por http sin TLS |
| `FFMPEG` / `FFPROBE` | `ffmpeg` / `ffprobe` | Rutas de los binarios |

En el SSO, la *redirect URI* del cliente es:

```
https://<tu dominio>/api/login/oauth2/code/sso
```

La API respeta `X-Forwarded-Proto/Host` (`server.forward-headers-strategy=framework`), así que el proxy de delante tiene que mandarlos para que esa URL salga con tu dominio y `https`.

## Imagen

[Dockerfile](Dockerfile) (el compose y el despliegue están en la raíz, ver el [README](../README.md#despliegue)):

- `eclipse-temurin:25-jre-alpine` más **ffmpeg 9.1 estático** (`mwader/static-ffmpeg`). El ffmpeg 8 de Alpine estable no lee WebP animados.
- Corre como uid 1000. Escucha en `8080`, todo bajo `/api`.
- Healthcheck en `/api/actuator/health`. Los ficheros van en `/data/stickers`.
- El stage `test` pasa los tests con el Docker del host:

  ```bash
  docker build --target test -t pegatinas-api-test .
  ```

  ```bash
  docker run --rm --network host -e TESTCONTAINERS_HOST_OVERRIDE=localhost -v /var/run/docker.sock:/var/run/docker.sock pegatinas-api-test
  ```

## Desarrollo local

Postgres en Docker y la API con el perfil `local`, que **no usa el SSO**: `/api/auth/login` te mete como un usuario `dev`.

```bash
docker run -d --name pegatinas-pg -e POSTGRES_DB=pegatinas -e POSTGRES_USER=pegatinas -e POSTGRES_PASSWORD=pegatinas -p 5432:5432 postgres:17-alpine
```

```bash
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

Y en la raíz, `npm run dev:api` (si usas otro puerto para Vite, pon `FRONTEND_URL` a juego). Los ficheros van a `api/data/stickers`.

Otra opción: `./mvnw spring-boot:test-run` arranca con un Postgres de Testcontainers que se borra al parar (sigue haciendo falta `SPRING_PROFILES_ACTIVE=local`).

## Tests

```bash
./mvnw test
```

Usan Postgres real (Testcontainers, hace falta Docker) y ffmpeg real: suben PNG y GIF, comprueban que salen a 512×512 y dentro de los límites, paginan, crean y descargan packs y abren el `.wastickers`.
