package es.killobyte.pegatinas.sticker;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import es.killobyte.pegatinas.common.Page;
import es.killobyte.pegatinas.user.UserService;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/stickers")
class StickerController {

	private final StickerService stickers;
	private final UserService users;

	StickerController(StickerService stickers, UserService users) {
		this.stickers = stickers;
		this.users = users;
	}

	@GetMapping
	Page<StickerDto> list(@ModelAttribute StickerQuery query) {
		return stickers.list(query);
	}

	@GetMapping("/facets")
	StickerService.Facets facets() {
		return stickers.facets();
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	List<StickerDto> upload(@RequestParam("files") List<MultipartFile> files, HttpServletRequest request, Authentication auth) {
		String[] meta = request.getParameterValues("meta");
		return stickers.upload(users.current(auth), files, meta == null ? List.of() : List.of(meta));
	}
}
