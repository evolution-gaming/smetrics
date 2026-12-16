package com.evolutiongaming.smetrics

import cats.effect.*
import cats.syntax.all.*
import io.prometheus.metrics.config.OpenMetrics2Properties
import io.prometheus.metrics.expositionformats.{
  ExpositionFormatWriter,
  OpenMetrics2TextFormatWriter,
  OpenMetricsTextFormatWriter,
  PrometheusProtobufWriter,
  PrometheusTextFormatWriter,
}
import io.prometheus.metrics.model.registry.PrometheusRegistry

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Provides support for different ways how metrics can be served to Prometheus scarper.
 *
 * Prometheus sets the HTTP header(s) which protocol it expects in result (configurable with
 * `scrape_protocols`).
 *
 * When implementing `/metrics` like endpoint, the handler must match the `Accept` header and use
 * corresponding writer in following order (pseudocode):
 *
 * {{{
 *   `Accept` matches {
 *     case `application/vnd.google.protobuf;proto=io.prometheus.client.MetricFamily;encoding=delimited` =>
 *       // PrometheusProtobufWriter.CONTENT_TYPE
 *       set(`ContentType: application/vnd.google.protobuf; proto=io.prometheus.client.MetricFamily; encoding=delimited`)
 *       writeProtobuf
 *     case `application/openmetrics-text;version=2.0.0` =>
 *       // OpenMetrics2TextFormatWriter.CONTENT_TYPE
 *       set(`ContentType: application/openmetrics-text; version=2.0.0; charset=utf-8`)
 *       writeOpenMetrics200
 *     case `application/openmetrics-text;version=1.0.0` =>
 *       // OpenMetricsTextFormatWriter.CONTENT_TYPE
 *       set(`ContentType: application/openmetrics-text; version=1.0.0; charset=utf-8`)
 *       writeOpenMetrics100
 *     case _ => // same as with `text/plain;version=0.0.4`
 *       // PrometheusTextFormatWriter.CONTENT_TYPE
 *       set(`ContentType: text/plain; version=0.0.4; charset=utf-8`)
 *       write004
 * }}}
 *
 * *N.B.* Only [[writeProtobuf]] and [[writeOpenMetrics200]] expose native histograms!
 */
trait Prometheus[F[_]] {

  def registry: CollectorRegistry[F]

  /**
   * Metrics in Prometheus text format 0.0.4, histograms are written with classic buckets only.
   *
   * Serve it when the scrape request's `Accept` header is absent or asks for
   * `text/plain;version=0.0.4`, and as the fallback when it asks for nothing else this trait
   * supports. The output should be served with the `text/plain; version=0.0.4; charset=utf-8`
   * content type.
   */
  def write004: F[String]

  /**
   * Metrics in OpenMetrics 1.0 text format, histograms are written with classic buckets only.
   *
   * Serve it when the scrape request's `Accept` header asks for
   * `application/openmetrics-text;version=1.0.0`.
   *
   * The output should be served with the
   * `application/openmetrics-text; version=1.0.0; charset=utf-8` content type.
   */
  def writeOpenMetrics100: F[String]

  /**
   * Metrics in OpenMetrics 2.0 text format, histograms are written as native histograms (with
   * classic buckets included, when present).
   *
   * Serve it only when the scrape request's `Accept` header asks for
   * `application/openmetrics-text;version=2.0.0`: a scraper asking for OpenMetrics 1.0 can't parse
   * native histograms, serve it [[writeOpenMetrics100]] instead.
   *
   * The output should be served with the
   * `application/openmetrics-text; version=2.0.0; charset=utf-8` content type.
   *
   * @see
   *   [[https://prometheus.io/docs/specs/native_histograms/]]
   */
  def writeOpenMetrics200: F[String]

  /**
   * Metrics in Prometheus protobuf format, histograms are written as native histograms (with
   * classic buckets included, when present).
   *
   * This is the format Prometheus prefers when scraping native histograms. Serve it when the scrape
   * request's `Accept` header asks for
   * `application/vnd.google.protobuf;proto=io.prometheus.client.MetricFamily;encoding=delimited`.
   * The output should be served with the
   * `application/vnd.google.protobuf; proto=io.prometheus.client.MetricFamily; encoding=delimited`
   * content type, see [[Prometheus.ProtobufContentType]].
   *
   * @see
   *   [[https://prometheus.io/docs/specs/native_histograms/]]
   */
  def writeProtobuf: F[Array[Byte]]
}

object Prometheus { prometheus =>

  /**
   * Content type of [[Prometheus.writeProtobuf]] output
   */
  val ProtobufContentType: String = PrometheusProtobufWriter.CONTENT_TYPE

  def apply[F[_]: Sync](collectorRegistry: PrometheusRegistry): Prometheus[F] =
    new Prometheus[F] {
      override val registry: CollectorRegistry[F] = CollectorRegistryPrometheus(collectorRegistry)

      override val write004: F[String] =
        write(Formats.text004)

      override val writeOpenMetrics100: F[String] =
        write(Formats.openMetrics100)

      override val writeOpenMetrics200: F[String] =
        write(Formats.openMetrics200)

      override val writeProtobuf: F[Array[Byte]] =
        writeBytes(Formats.protobuf)

      private object Formats {
        val text004: PrometheusTextFormatWriter =
          PrometheusTextFormatWriter.builder().setIncludeCreatedTimestamps(false).build()
        val openMetrics100: OpenMetricsTextFormatWriter =
          OpenMetricsTextFormatWriter.builder().setCreatedTimestampsEnabled(false).build()
        val openMetrics200: OpenMetrics2TextFormatWriter =
          OpenMetrics2TextFormatWriter
            .builder()
            .setOpenMetrics2Properties(OpenMetrics2Properties.builder().nativeHistograms(true).build())
            .setCreatedTimestampsEnabled(false)
            .build()
        val protobuf: PrometheusProtobufWriter =
          new PrometheusProtobufWriter()
      }

      private def write(formatWriter: ExpositionFormatWriter): F[String] =
        writeBytes(formatWriter).map { new String(_, StandardCharsets.UTF_8) }

      private def writeBytes(formatWriter: ExpositionFormatWriter): F[Array[Byte]] =
        Sync[F].blocking {
          val out = new ByteArrayOutputStream()
          formatWriter.write(out, collectorRegistry.scrape())
          out.toByteArray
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

          override def writeOpenMetrics100: F[String] = prometheus.writeOpenMetrics100

          override def writeOpenMetrics200: F[String] = prometheus.writeOpenMetrics200

          override def writeProtobuf: F[Array[Byte]] = prometheus.writeProtobuf
        }
      }

  }

}
