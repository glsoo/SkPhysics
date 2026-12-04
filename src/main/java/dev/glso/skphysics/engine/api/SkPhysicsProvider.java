package dev.glso.skphysics.engine.api;

import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Optional;

public final class SkPhysicsProvider {
    private SkPhysicsProvider() {
    }

    public static SkPhysicsApi get() {
        SkPhysicsApi api = getOrNull();
        if (api == null) {
            throw new IllegalStateException(
                    "EnginePlugin is not loaded. Add 'softdepend: [EnginePlugin]' to your plugin.yml "
                            + "and call this after EnginePlugin has enabled.");
        }
        return api;
    }

    public static SkPhysicsApi getOrNull() {
        RegisteredServiceProvider<SkPhysicsApi> rsp =
                Bukkit.getServicesManager().getRegistration(SkPhysicsApi.class);
        return rsp == null ? null : rsp.getProvider();
    }

    public static Optional<SkPhysicsApi> find() {
        return Optional.ofNullable(getOrNull());
    }
}
