package io.tjs.curiousjumppads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class LauncherTest {
  @Test
  void randomOffsetsSpreadEvenlyOverTheDisc() {
    SplittableRandom rng = new SplittableRandom(1);
    int n = 100_000;
    int inner = 0;
    for (int i = 0; i < n; i++) {
      Vector v = Launcher.randomOffset(10, rng);
      assertEquals(0, v.getY());
      double d = Math.hypot(v.getX(), v.getZ());
      assertTrue(d <= 10, "outside the radius: " + d);
      if (d <= 5) {
        inner++;
      }
    }
    // Even over the area, not the distance: the inner half-radius disc holds a quarter.
    assertEquals(0.25, inner / (double) n, 0.01);
  }
}
