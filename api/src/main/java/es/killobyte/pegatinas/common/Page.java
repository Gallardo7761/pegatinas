package es.killobyte.pegatinas.common;

import java.util.List;

public record Page<T>(List<T> items, String nextCursor, long total) {
}
