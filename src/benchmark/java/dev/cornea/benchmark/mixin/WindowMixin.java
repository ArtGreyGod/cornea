/*
 * Part of Cornea. Licensed under the GNU Lesser General Public License v3.0.
 */
package dev.cornea.benchmark.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.InputStream;

/**
 * Unmodified Minecraft 1.16.1 doesn't start with LWJGL 3.3 on macOS, because setting the window icon is an error there.
 */
@Mixin(Window.class)
public class WindowMixin {
    // The intermediary name of setIcon. The benchmark only runs in production, so there's no need for a refmap.
    @Inject(method = "method_4491", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void benchmark$skipIcon(InputStream small, InputStream large, CallbackInfo ci) {
        if (System.getProperty("os.name").contains("Mac")) {
            ci.cancel();
        }
    }
}
