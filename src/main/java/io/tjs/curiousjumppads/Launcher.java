package io.tjs.curiousjumppads;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Turns a {@link LaunchSpec} into a velocity, caps it and applies it to a player. */
public final class Launcher {
  private static final int RANDOM_ATTEMPTS = 16;
  // Even a small area on hilly ground finds floor this far above or below its centre.
  private static final int MIN_SEARCH_HEIGHT = 16;

  private final FallGuard fallGuard;
  private final MoveGuard moveGuard;
  private final LateralBoost lateralBoost;
  private final Supplier<Settings> settings;

  /**
   * Creates a launcher.
   *
   * @param fallGuard armed for each launched player
   * @param moveGuard exempts each launched player from the "moved too quickly" check
   * @param lateralBoost boosts flights launched with {@code boost}
   * @param settings the current config, for {@code max-velocity} and {@code lateral-boost}
   */
  Launcher(
      FallGuard fallGuard,
      MoveGuard moveGuard,
      LateralBoost lateralBoost,
      Supplier<Settings> settings) {
    this.fallGuard = fallGuard;
    this.moveGuard = moveGuard;
    this.lateralBoost = lateralBoost;
    this.settings = settings;
  }

  /** What a launch did. */
  public sealed interface Outcome {
    /** The player was launched. */
    record Launched() implements Outcome {}

    /**
     * A {@link LaunchSpec.To} or {@link LaunchSpec.RandomTo} skipped a gliding or flying player,
     * whose flight it cannot aim.
     */
    record Skipped() implements Outcome {}

    /**
     * No arc reaches the {@link LaunchSpec.To} target under the cap, or none of the spots a {@link
     * LaunchSpec.RandomTo} tried.
     *
     * @param reason a sentence for the sender
     */
    record Unreachable(String reason) implements Outcome {}
  }

  /**
   * Launches a player, arms their fall and move guards, and starts the lateral boost if the spec
   * asks for it and {@code lateral-boost} is enabled.
   *
   * @param player the player
   * @param spec how to launch
   * @return whether the player was launched, and if not, why
   */
  public Outcome launch(Player player, LaunchSpec spec) {
    Settings s = settings.get();
    double maxVelocity = s.maxVelocity();
    int boostInterval = spec.boost() ? s.boostInterval() : 0;
    @SuppressWarnings("deprecation") // isOnGround is client-reported, which is what the arc needs
    boolean onGround = player.isOnGround();
    if ((spec instanceof LaunchSpec.To || spec instanceof LaunchSpec.RandomTo)
        && (player.isGliding() || player.isFlying())) {
      return new Outcome.Skipped();
    }
    Vector target = null;
    Vector velocity;
    switch (spec) {
      case LaunchSpec.Velocity v ->
          velocity = v.add() ? player.getVelocity().add(v.velocity()) : v.velocity().clone();
      case LaunchSpec.Forward f ->
          velocity =
              player
                  .getLocation()
                  .getDirection()
                  .multiply(f.power())
                  .add(new Vector(0, f.lift(), 0));
      case LaunchSpec.To t -> {
        LaunchSpec.Arc shape =
            t.ticks() > 0 ? new LaunchSpec.Arc.Ticks(t.ticks()) : new LaunchSpec.Arc.Flattest();
        Optional<Vector> arc = arc(player, t.target(), shape, onGround, boostInterval, maxVelocity);
        if (arc.isEmpty()) {
          return new Outcome.Unreachable(
              t.ticks() > 0
                  ? "No arc reaches that point in exactly "
                      + t.ticks()
                      + " ticks at max-velocity "
                      + maxVelocity
                      + "."
                  : "Too far for one launch at max-velocity "
                      + maxVelocity
                      + "; chain pads or raise max-velocity.");
        }
        velocity = arc.get();
        target = t.target();
      }
      case LaunchSpec.RandomTo r -> {
        Optional<Aim> aim = randomAim(player, r, onGround, boostInterval, maxVelocity);
        if (aim.isEmpty()) {
          return new Outcome.Unreachable(
              "No landing spot within "
                  + r.radius()
                  + " blocks is reachable"
                  + r.arc().describe()
                  + " at max-velocity "
                  + maxVelocity
                  + ".");
        }
        velocity = aim.get().velocity();
        target = aim.get().target();
      }
    }
    Vector applied =
        new Vector(
            clamp(velocity.getX(), maxVelocity),
            clamp(velocity.getY(), maxVelocity),
            clamp(velocity.getZ(), maxVelocity));
    player.setVelocity(applied);
    fallGuard.guard(player);
    moveGuard.guard(player, applied);
    if (boostInterval > 0) {
      lateralBoost.start(player, applied, onGround, boostInterval, target, maxVelocity);
    } else {
      lateralBoost.stop(player);
    }
    return new Outcome.Launched();
  }

  private static Optional<Vector> arc(
      Player player,
      Vector target,
      LaunchSpec.Arc shape,
      boolean onGround,
      int boostInterval,
      double maxVelocity) {
    Vector delta = target.clone().subtract(player.getLocation().toVector());
    return switch (shape) {
      case LaunchSpec.Arc.Flattest _ ->
          Ballistics.solve(delta, onGround, boostInterval, maxVelocity);
      case LaunchSpec.Arc.Ticks t ->
          Ballistics.solve(delta, t.ticks(), onGround, boostInterval, maxVelocity);
      case LaunchSpec.Arc.Peak p ->
          Ballistics.solvePeak(delta, p.height(), onGround, boostInterval, maxVelocity);
    };
  }

  private record Aim(Vector target, Vector velocity) {}

  private static Optional<Aim> randomAim(
      Player player,
      LaunchSpec.RandomTo r,
      boolean onGround,
      int boostInterval,
      double maxVelocity) {
    Vector centre = r.centre();
    RandomGenerator rng = ThreadLocalRandom.current();
    for (int i = 0; i < RANDOM_ATTEMPTS; i++) {
      Vector offset = randomOffset(r.radius(), rng);
      Optional<Vector> spot =
          landingSpot(
              player.getWorld(),
              (int) Math.floor(centre.getX() + offset.getX()),
              (int) Math.floor(centre.getY()),
              (int) Math.floor(centre.getZ() + offset.getZ()),
              Math.max(r.radius(), MIN_SEARCH_HEIGHT));
      if (spot.isEmpty()) {
        continue;
      }
      Optional<Vector> arc = arc(player, spot.get(), r.arc(), onGround, boostInterval, maxVelocity);
      if (arc.isPresent()) {
        return Optional.of(new Aim(spot.get(), arc.get()));
      }
    }
    return Optional.empty();
  }

  /**
   * A horizontal offset spread evenly over a disc.
   *
   * @param radius the disc's radius
   * @param rng the random source
   * @return an offset with y 0 and length at most {@code radius}
   */
  static Vector randomOffset(double radius, RandomGenerator rng) {
    double angle = rng.nextDouble(2 * Math.PI);
    double distance = radius * Math.sqrt(rng.nextDouble());
    return new Vector(distance * Math.cos(angle), 0, distance * Math.sin(angle));
  }

  // The standable block in column (x, z) nearest the centre's height, within `range` above or below
  // it, so an area indoors lands on its floor rather than the roof. Unloaded chunks are
  // skipped rather than loaded.
  private static Optional<Vector> landingSpot(World world, int x, int y, int z, int range) {
    if (!world.isChunkLoaded(x >> 4, z >> 4)) {
      return Optional.empty();
    }
    for (int d = 0; d <= range; d++) {
      for (int at : new int[] {y - 1 + d, y - 1 - d}) {
        if (at >= world.getMinHeight()
            && at < world.getMaxHeight() - 2
            && standable(world.getBlockAt(x, at, z))) {
          return Optional.of(new Vector(x + 0.5, at + 1, z + 0.5));
        }
      }
    }
    return Optional.empty();
  }

  private static boolean standable(Block floor) {
    return floor.isSolid() && open(floor.getRelative(0, 1, 0)) && open(floor.getRelative(0, 2, 0));
  }

  private static boolean open(Block b) {
    return b.isPassable() && !b.isLiquid();
  }

  private static double clamp(double v, double maxVelocity) {
    return Math.max(-maxVelocity, Math.min(maxVelocity, v));
  }
}
