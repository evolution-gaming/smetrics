package com.evolutiongaming.smetrics

import java.util.concurrent.TimeUnit
import scala.concurrent.duration.FiniteDuration

object MetricsHelper {

  implicit class SmetricsMetricsLongOps(val self: Long) extends AnyVal {

    def nanosToSeconds: Double = self.toDouble / 1000000000

    def nanosToMillis: Double = self.toDouble / 1000000

    def millisToSeconds: Double = self.toDouble / 1000
  }

  implicit class SmetricsMetricsFiniteDurationOps(val self: FiniteDuration) extends AnyVal {
    def asSeconds: Double = self.toUnit(TimeUnit.SECONDS)
  }
}
