import static com.optionedge.pro.ManagementRisk.Action.*;

import com.optionedge.pro.ManagementRisk;
import com.optionedge.pro.ManagementRisk.Limits;

public class RiskTest {
  public static void main(String[] args) {
    Limits basic = new Limits(100, 300);
    Limits trail = new Limits(100, 300, 150, 40);
    assert ManagementRisk.evaluate(basic, 120, 190, 1, 15000) == HOLD;
    assert ManagementRisk.evaluate(trail, 110, 150, 15000, 15000) == EXIT_TRAILING;
    assert ManagementRisk.evaluate(trail, 111, 150, 1, 15000) == HOLD;
    assert ManagementRisk.evaluate(trail, 100, 149, 1, 15000) == HOLD;
    assert ManagementRisk.evaluate(trail, -100, 180, 1, 15000) == EXIT_LOSS;
    assert ManagementRisk.evaluate(trail, 300, 300, 1, 15000) == EXIT_TARGET;
    assert ManagementRisk.evaluate(trail, -120, 180, 15001, 15000) == PAUSE_STALE;
    assert ManagementRisk.evaluate(trail, Double.NaN, 180, 1, 15000) == PAUSE_STALE;
    assert !ManagementRisk.permitsReplacement(basic, new Limits(110, 300));
    assert ManagementRisk.net(50, -20, 5) == 25;
    try {
      new Limits(100, 300, 150, 150);
      throw new AssertionError("Invalid trailing distance accepted");
    } catch (IllegalArgumentException expected) {
    }
  }
}
