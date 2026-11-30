package io.github.superveryfastcar.dynamicleaves.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Looks, once at start, whether the patch into Dynamic Trees
 * ({@link DynamicLeavesBlockMixin}) found the place it patches, and says so
 * in the log if it did not. The patch is optional ({@code require = 0}), so
 * without this a Dynamic Trees that changed would leave it out silently.
 *
 * <p>It reads the patched class as Mixin hands it over and looks for a call
 * to the patch's method inside {@code updateHydro}. It loads no class of the
 * game or of Dynamic Trees, which would be too early at this point.</p>
 */
public final class DynamicLeavesMixinPlugin implements IMixinConfigPlugin {

    /** The patch whose place is checked. */
    private static final String HYDRO_MIXIN = "DynamicLeavesBlockMixin";

    /** The method of Dynamic Trees it patches, and the name of the patch's own method. */
    private static final String PATCHED_METHOD = "updateHydro";
    private static final String HANDLER = "dynamicleaves$tellPlayers";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    /**
     * After the patch went in: warns if {@code updateHydro} does not call
     * the patch's method, which means the place it patches was not found.
     */
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!mixinClassName.endsWith("." + HYDRO_MIXIN)) {
            return;
        }
        if (!callsHandler(targetClass)) {
            LoggerFactory.getLogger("dynamicleaves").warn("Dynamic Leaves could not patch Dynamic Trees' {}.{} (its code"
                    + " changed): players' games may draw a few leaves one stage off in autumn and spring.",
                    targetClassName, PATCHED_METHOD);
        }
    }

    /**
     * Whether the patched method of a class calls the patch's method. Mixin
     * gives the patch's method a longer name in the patched class, ending
     * in its own name.
     *
     * @param targetClass the class as patched
     * @return true if the patch is in place
     */
    static boolean callsHandler(ClassNode targetClass) {
        for (MethodNode method : targetClass.methods) {
            if (!PATCHED_METHOD.equals(method.name)) {
                continue;
            }
            for (AbstractInsnNode instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.name.endsWith(HANDLER)) {
                    return true;
                }
            }
        }
        return false;
    }
}
