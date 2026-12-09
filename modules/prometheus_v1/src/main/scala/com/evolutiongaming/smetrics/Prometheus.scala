package com.evolutiongaming.smetrics

import cats.effect.*
import cats.syntax.all.*
import io.prometheus.metrics.config.OpenMetrics2Properties
import io.prometheus.metrics.expositionformats.{
  ExpositionFormatWriter,
  OpenMetrics2TextFormatWriter,
  PrometheusTextFormatWriter,
}
import io.prometheus.metrics.model.registry.PrometheusRegistry

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

trait Prometheus[F[_]] {

  def registry: CollectorRegistry[F]

  /**
   * Metrics in Prometheus text format 0.0.4, histograms are written with classic buckets only
   */
  def write004: F[String]

  /**
   * Metrics in OpenMetrics 2.0 text format, histograms are written as native histograms (with
   * classic buckets included, when present).
   *
   * The output should be served with the
   * `application/openmetrics-text; version=2.0.0; charset=utf-8` content type.
   *
   * @see
   *   [[https://prometheus.io/docs/specs/native_histograms/]]
   */
  def writeNativeHistograms: F[String]
}

object Prometheus { prometheus =>

  def apply[F[_]: Sync](collectorRegistry: PrometheusRegistry): Prometheus[F] =
    new Prometheus[F] {

      override val registry: CollectorRegistry[F] = CollectorRegistryPrometheus(collectorRegistry)

      override val write004: F[String] =
        write(PrometheusTextFormatWriter.builder().setIncludeCreatedTimestamps(false).build())

      override val writeNativeHistograms: F[String] =
        write(
          OpenMetrics2TextFormatWriter
            .builder()
            .setOpenMetrics2Properties(OpenMetrics2Properties.builder().nativeHistograms(true).build())
            .setCreatedTimestampsEnabled(false)
            .build(),
        )

      private def write(formatWriter: ExpositionFormatWriter): F[String] = Sync[F].blocking {
        val out = new ByteArrayOutputStream()
        formatWriter.write(out, collectorRegistry.scrape())
        out.toString(StandardCharsets.UTF_8)
      }
    }

  def default[F[_]: Sync]: Prometheus[F] = apply(PrometheusRegistry.defaultRegistry)

  implicit class Ops[F[_]](val prometheus: Prometheus[F]) extends AnyVal {

    def withCaching(
      implicit
      F: Concurrent[F],
    ): F[Prometheus[F]] =
      prometheus.registry.withCaching.map { cachedRegistry =>
        new Prometheus[F] {
          override def registry: CollectorRegistry[F] = cachedRegistry

          override def write004: F[String] = prometheus.write004

          override def writeNativeHistograms: F[String] = prometheus.writeNativeHistograms
        }
      }

  }

}
