package dev.cubism.client.platform;

import dev.cubism.client.compat.CompatLinks;
import dev.cubism.platform.Services;

/** The client services of the loader. Apart from {@link Services} so that a server never looks them up. */
public final class ClientServices {
	public static final ClientPlatform PLATFORM = Services.load(ClientPlatform.class);
	public static final CompatLinks COMPAT = Services.load(CompatLinks.class);

	private ClientServices() {}
}
