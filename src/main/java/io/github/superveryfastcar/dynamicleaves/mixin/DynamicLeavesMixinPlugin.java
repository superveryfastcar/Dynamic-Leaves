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
 * Looks, once at start, whether each of Dynamic Leaves' patches into
 * Dynamic Trees found the place it patches, and says so in the log if one
 * did not. The patches are optional ({@code require = 0}), so without this
 * a Dynamic Trees that changed would leave one out silently.
 *
 * <p>It reads the patched class as Mixin hands it over and looks for a call
 * to the patch's method inside the patched method. It loads no class of the
 * game or of another mod, which would be too early at this point.</p>
 *
 * <p>The two patches into the drawing code ({@link ModelBlockRendererMixin},
 * {@link SodiumLightDataMixin}) are not looked at here: they wrap a call
 * (MixinExtras' {@code @WrapOperation}), which goes in after this look, so
 * they would always seem missing. The game with a screen checks them while
 * it runs ({@code LeafModels.checkShadePatch}).</p>
 */
public final class DynamicLeavesMixinPlugin implements IMixinConfigPlugin {

    /**
     * One patch: where it goes, and what is lost without it.
     *
     * @param mixin   the simple name of the patch's class
     * @param method  the method it patches
     * @param handler the patch's own method, which the patched method must call
     * @param lost    what to tell in the log if the place was not found
     */
    record Patch(String mixin, String method, String handler, String lost) {
    }

    /** The optional patches of Dynamic Leaves into Dynamic Trees. */
    static final List<Patch> PATCHES = List.of(
            new Patch("DynamicLeavesBlockMixin", "updateHydro", "dynamicleaves$tellPlayers",
                    "players' games may draw a few leaves one stage off in autumn and spring."),
            new Patch("DynamicLeavesBlockMixin", "getShadeBrightness", "dynamicleaves$smallLeavesLetLightBy",
                    "smaller leaves are drawn with thin dark lines on the leaf blocks around them."));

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
     * After a patch class went in: warns for each of its patches whose
     * method is not called by the method it patches, which means the place
     * it patches was not found.
     */
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        for (Patch patch : PATCHES) {
            if (mixinClassName.endsWith("." + patch.mixin()) && !callsHandler(targetClass, patch)) {
                LoggerFactory.getLogger("dynamicleaves").warn("Dynamic Leaves could not patch {}.{} (its code changed): {}",
                        targetClassName, patch.method(), patch.lost());
            }
        }
    }

    /**
     * Whether the patched method of a class calls the patch's method. Mixin
     * gives the patch's method a longer name in the patched class, ending
     * in its own name.
     *
     * @param targetClass the class as patched
     * @param patch       the patch to look for
     * @return true if the patch is in place
     */
    static boolean callsHandler(ClassNode targetClass, Patch patch) {
        for (MethodNode method : targetClass.methods) {
            if (!patch.method().equals(method.name)) {
                continue;
            }
            for (AbstractInsnNode instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.name.endsWith(patch.handler())) {
                    return true;
                }
            }
        }
        return false;
    }
}
