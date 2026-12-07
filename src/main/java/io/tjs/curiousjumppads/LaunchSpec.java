package io.tjs.curiousjumppads;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.util.Vector;

/** How to launch a player, shared by /launch and pads. */
public sealed interface LaunchSpec {
  /**
   * Whether the flight gets the lateral boost from {@code lateral-boost} in {@code config.yml}.
   *
   * @return true if the launch asked for {@code boost}
   */
  boolean boost();

  /**
   * Set the velocity, or add it to the current one.
   *
   * @param velocity blocks per tick
   * @param add true to add to the current velocity
   * @param boost see {@link LaunchSpec#boost}
   */
  record Velocity(Vector velocity, boolean add, boolean boost) implements LaunchSpec {}

  /**
   * Along the player's look direction, plus {@code lift} upward.
   *
   * @param power multiplier on the unit look vector, in blocks per tick
   * @param lift added to y, in blocks per tick
   * @param boost see {@link LaunchSpec#boost}
   */
  record Forward(double power, double lift, boolean boost) implements LaunchSpec {}

  /**
   * An arc that lands at {@code target}.
   *
   * @param target landing position; y is the floor the player lands on
   * @param ticks flight time, or 0 for the flattest arc under the cap
   * @param boost see {@link LaunchSpec#boost}
   */
  record To(Vector target, int ticks, boolean boost) implements LaunchSpec {}

  /**
   * An arc that lands on a random standable block within {@code radius} blocks, horizontally, of
   * {@code centre}; each player launched gets their own spot.
   *
   * @param centre the middle of the landing area
   * @param radius largest horizontal distance from {@code centre} to a landing spot, in blocks
   * @param arc how the arc to the spot is chosen
   * @param boost see {@link LaunchSpec#boost}
   */
  record RandomTo(Vector centre, int radius, Arc arc, boolean boost) implements LaunchSpec {}

  /** How a {@link RandomTo} chooses its arc. */
  sealed interface Arc {
    /** The flattest arc under the cap, as {@link To} without ticks. */
    record Flattest() implements Arc {}

    /**
     * A fixed flight time, so a group launched together lands together.
     *
     * @param ticks flight time
     */
    record Ticks(int ticks) implements Arc {}

    /**
     * A fixed peak.
     *
     * @param height the arc's peak, in blocks above where the player launches
     */
    record Peak(double height) implements Arc {}

    /**
     * The words {@link LaunchSpec#describe} and error messages add for this arc.
     *
     * @return such as {@code " in 40 ticks"}, or empty for {@link Flattest}
     */
    default String describe() {
      return switch (this) {
        case Flattest _ -> "";
        case Ticks t -> inTicks(t.ticks());
        case Peak p -> " peaking " + p.height() + " blocks up";
      };
    }
  }

  /**
   * The launch as plain values, for {@code pads.yml}.
   *
   * @return a map with {@code type} and that type's fields; read back by {@link #deserialize}
   */
  default Map<String, Object> serialize() {
    Map<String, Object> m = new LinkedHashMap<>();
    switch (this) {
      case Velocity v -> {
        m.put("type", v.add() ? "add" : "set");
        putVector(m, v.velocity());
      }
      case Forward f -> {
        m.put("type", "forward");
        m.put("power", f.power());
        m.put("lift", f.lift());
      }
      case To t -> {
        m.put("type", "to");
        putVector(m, t.target());
        m.put("ticks", t.ticks());
      }
      case RandomTo r -> {
        m.put("type", "random");
        putVector(m, r.centre());
        m.put("radius", r.radius());
        switch (r.arc()) {
          case Arc.Flattest _ -> {}
          case Arc.Ticks t -> m.put("ticks", t.ticks());
          case Arc.Peak p -> m.put("height", p.height());
        }
      }
    }
    if (boost()) {
      m.put("boost", true);
    }
    return m;
  }

  /**
   * Reads a launch written by {@link #serialize}.
   *
   * @param m the map from {@code pads.yml}
   * @return the launch
   * @throws IllegalArgumentException if {@code type} is not set, add, forward, to or random, or a
   *     field is missing
   */
  static LaunchSpec deserialize(Map<?, ?> m) {
    String type = String.valueOf(m.get("type"));
    boolean boost = Boolean.TRUE.equals(m.get("boost"));
    return switch (type) {
      case "set", "add" -> new Velocity(vector(m), type.equals("add"), boost);
      case "forward" -> new Forward(number(m, "power"), number(m, "lift"), boost);
      case "to" -> new To(vector(m), (int) number(m, "ticks"), boost);
      case "random" -> new RandomTo(vector(m), (int) number(m, "radius"), arc(m), boost);
      default -> throw new IllegalArgumentException("unknown launch type: " + type);
    };
  }

  /**
   * A one-line summary for chat, such as {@code to 20.50 100.00 0.50 in 40 ticks boost}.
   *
   * @return the summary
   */
  default String describe() {
    return base() + (boost() ? " boost" : "");
  }

  private String base() {
    return switch (this) {
      case Velocity v -> (v.add() ? "add " : "set ") + format(v.velocity());
      case Forward f -> "forward " + f.power() + " lift " + f.lift();
      case To t -> "to " + format(t.target()) + inTicks(t.ticks());
      case RandomTo r ->
          "random within " + r.radius() + " blocks of " + format(r.centre()) + r.arc().describe();
    };
  }

  private static String inTicks(int ticks) {
    return ticks > 0 ? " in " + ticks + " ticks" : "";
  }

  private static void putVector(Map<String, Object> m, Vector v) {
    m.put("x", v.getX());
    m.put("y", v.getY());
    m.put("z", v.getZ());
  }

  private static Arc arc(Map<?, ?> m) {
    if (m.containsKey("height")) {
      return new Arc.Peak(number(m, "height"));
    }
    return m.containsKey("ticks") ? new Arc.Ticks((int) number(m, "ticks")) : new Arc.Flattest();
  }

  private static Vector vector(Map<?, ?> m) {
    return new Vector(number(m, "x"), number(m, "y"), number(m, "z"));
  }

  private static double number(Map<?, ?> m, String key) {
    if (m.get(key) instanceof Number n) {
      return n.doubleValue();
    }
    throw new IllegalArgumentException(key + " is not a number");
  }

  private static String format(Vector v) {
    return String.format("%.2f %.2f %.2f", v.getX(), v.getY(), v.getZ());
  }
}
