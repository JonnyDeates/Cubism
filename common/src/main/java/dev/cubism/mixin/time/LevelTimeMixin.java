package dev.cubism.mixin.time;

import dev.cubism.time.CubeTime;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The sun angle, the sky darkening of vanilla, the daylight detector and the sky colors of the client all read the time
 * of day through here, so they follow the local time of the face (see {@link CubeTime}). The moon phase reads the
 * clock of the world directly.
 */
@Mixin(Level.class)
public abstract class LevelTimeMixin implements LevelTimeAccess {
	@Override
	public float getTimeOfDay(float partialTick) {
		return CubeTime.timeOfDay((Level) (Object) this, this.dayTime());
	}
}
