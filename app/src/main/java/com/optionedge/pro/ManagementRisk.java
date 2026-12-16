package com.optionedge.pro;

/** Pure decision core. No broker side effects. Amounts are INR net of costs. */
public final class ManagementRisk {
  private ManagementRisk() {}

  public enum Action {
    HOLD,
    EXIT_LOSS,
    EXIT_TARGET,
    EXIT_TRAILING,
    PAUSE_STALE
  }

  public static final class Limits {
    public final double loss, target, activation, drawdown;

    public Limits(double loss, double target) {
      if (!finite(loss, target) || loss <= 0 || target <= 0)
        throw new IllegalArgumentException("Invalid risk limits");
      this.loss = loss;
      this.target = target;
      this.activation = 0;
      this.drawdown = 0;
    }

    public Limits(double loss, double target, double activation, double drawdown) {
      if (!finite(loss, target, activation, drawdown)
          || loss <= 0
          || target <= 0
          || activation <= 0
          || activation > target
          || drawdown <= 0
          || drawdown >= activation) throw new IllegalArgumentException("Invalid risk limits");
      this.loss = loss;
      this.target = target;
      this.activation = activation;
      this.drawdown = drawdown;
    }
  }

  public static boolean finite(double... values) {
    for (double v : values) if (Double.isNaN(v) || Double.isInfinite(v)) return false;
    return true;
  }

  public static double net(double realized, double unrealized, double costs) {
    double n = realized + unrealized - costs;
    if (!finite(realized, unrealized, costs, n) || costs < 0)
      throw new IllegalArgumentException("Invalid P&L");
    return n;
  }

  public static Action evaluate(Limits l, double net, double peak, long quoteAge, long maxAge) {
    if (!finite(net, peak) || quoteAge < 0 || maxAge <= 0 || quoteAge > maxAge)
      return Action.PAUSE_STALE;
    if (net <= -l.loss) return Action.EXIT_LOSS;
    if (net >= l.target) return Action.EXIT_TARGET;
    if (l.activation > 0 && peak >= l.activation && peak - net >= l.drawdown)
      return Action.EXIT_TRAILING;
    return Action.HOLD;
  }

  public static boolean permitsReplacement(Limits original, Limits replacement) {
    return replacement.loss <= original.loss;
  }
}
