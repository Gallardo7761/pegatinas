package es.killobyte.pegatinas.user;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserDto(String id, String name, String email, String color) {

	public UserDto withoutEmail() {
		return new UserDto(id, name, null, color);
	}
}
