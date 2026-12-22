package dev.shyunku.pyundlekit.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Item ids and tab completion read BossKind on every server, so it must load where BetterModel is not installed. */
class BossKindWithoutBetterModelTest {

    /** Loads our classes itself and has no BetterModel, like the plugin's loader on such a server. */
    private static final class NoBetterModel extends ClassLoader {
        NoBetterModel() {
            super(BossKindWithoutBetterModelTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("kr.toxicity.")) {
                throw new ClassNotFoundException(name);
            }
            if (!name.startsWith("dev.shyunku.pyundlekit.")) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) {
                    return loaded;
                }
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    if (in == null) {
                        throw new ClassNotFoundException(name);
                    }
                    byte[] bytes = in.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException exception) {
                    throw new ClassNotFoundException(name, exception);
                }
            }
        }
    }

    @Test
    void bossKindsLoadWithoutBetterModel() throws Exception {
        NoBetterModel loader = new NoBetterModel();
        assertThrows(ClassNotFoundException.class, () -> loader.loadClass("kr.toxicity.model.api.platform.PlatformEntity"));
        Class<?> kind = Class.forName("dev.shyunku.pyundlekit.boss.BossKind", true, loader);
        assertEquals(3, ((List<?>) kind.getField("ALL").get(null)).size());
    }
}
