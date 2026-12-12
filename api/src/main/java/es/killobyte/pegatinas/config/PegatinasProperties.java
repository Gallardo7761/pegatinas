package es.killobyte.pegatinas.config;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param frontendUrl origen del front: destino por defecto tras el login y único origen al que se permite volver
 * @param devLogin    solo perfil local
 */
@ConfigurationProperties("pegatinas")
public record PegatinasProperties(
		Path storageDir,
		URI frontendUrl,
		@DefaultValue("false") boolean devLogin,
		@DefaultValue Media media) {

	/**
	 * @param concurrency    ffmpeg simultáneos como mucho (convertir vídeo es caro)
	 * @param maxDimension   lado máximo aceptado en la entrada, contra imágenes "bomba"
	 */
	public record Media(
			@DefaultValue("ffmpeg") String ffmpeg,
			@DefaultValue("ffprobe") String ffprobe,
			@DefaultValue("60s") Duration timeout,
			@DefaultValue("2") int concurrency,
			@DefaultValue("30") int maxFiles,
			@DefaultValue("4096") int maxDimension) {
	}
}
