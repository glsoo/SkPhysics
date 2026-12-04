package dev.glso.skphysics.engine.phys;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class Engines {

    private static final Map<String, Supplier<Phys>> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("bullet", BulletPhys::new);
        KNOWN.put("jbullet", JBulletPhys::new);
        KNOWN.put("jolt", JoltPhys::new);
    }

    private Engines() {
    }

    public static String names() {
        return String.join(", ", KNOWN.keySet());
    }

    public static Phys pick(String wanted, Logger log) {
        String id = wanted == null || wanted.isBlank()
                ? "bullet" : wanted.trim().toLowerCase(java.util.Locale.ROOT);
        Supplier<Phys> maker = KNOWN.get(id);
        if (maker == null) {
            log.warning("Unknown physics engine " + wanted + ", known engines are " + names());
            maker = KNOWN.get("bullet");
            id = "bullet";
        }
        try {
            Phys phys = maker.get();
            log.info("Physics engine: " + phys.display());
            return phys;
        } catch (Throwable t) {
            if (id.equals("bullet")) throw asRuntime(t);
            log.warning("Physics engine " + id + " failed to start (" + t + "), falling back to bullet");
            return KNOWN.get("bullet").get();
        }
    }

    private static RuntimeException asRuntime(Throwable t) {
        return t instanceof RuntimeException r ? r : new IllegalStateException(t);
    }
}
