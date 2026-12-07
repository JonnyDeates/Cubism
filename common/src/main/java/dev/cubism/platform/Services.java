package dev.cubism.platform;

import java.util.ServiceLoader;

/** Finds the implementations of the loader in {@code META-INF/services} of the loader jar. */
public final class Services {
	public static final Platform PLATFORM = load(Platform.class);

	private Services() {}

	public static <T> T load(Class<T> type) {
		return ServiceLoader.load(type, Services.class.getClassLoader()).findFirst()
			.orElseThrow(() -> new IllegalStateException("No implementation of " + type.getName() + " for this mod loader"));
	}
}
