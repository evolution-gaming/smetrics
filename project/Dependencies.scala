import sbt.*

object Dependencies {

  private val prometheusVersion = "0.9.0"
  val prometheus = "io.prometheus" % "simpleclient" % prometheusVersion
  val prometheusCommon = "io.prometheus" % "simpleclient_common" % prometheusVersion
  val scalatest = "org.scalatest" %% "scalatest" % "3.2.20"
  val weaver = "org.typelevel" %% "weaver-cats" % "0.13.2"
  val `cats-helper` = "com.evolutiongaming" %% "cats-helper" % "3.13.2"
  val http4s = "org.http4s" %% "http4s-core" % "0.23.39"
  val doobie = "org.typelevel" %% "doobie-core" % "1.0.0-RC14"

  object Cats {
    private val effectVersion = "3.7.1"
    val core = "org.typelevel" %% "cats-core" % "2.13.0"
    val effect = "org.typelevel" %% "cats-effect" % effectVersion
    val effectTestkit = "org.typelevel" %% "cats-effect-testkit" % effectVersion
  }

  object PrometheusV1 {
    private val version = "1.10.0"
    val core = "io.prometheus" % "prometheus-metrics-core" % version
    val formats = "io.prometheus" % "prometheus-metrics-exposition-textformats" % version
    val protobufFormats = "io.prometheus" % "prometheus-metrics-exposition-formats" % version
  }

  object Logback {
    private val version = "1.6.10"
    val classic = "ch.qos.logback" % "logback-classic" % version
  }

  object Sttp3 {
    private val version = "3.11.0"
    val core = "com.softwaremill.sttp.client3" %% "core" % version
    val catsBackend = "com.softwaremill.sttp.client3" %% "cats" % version
  }

  object Sttp4 {
    private val version = "4.0.27"
    val core = "com.softwaremill.sttp.client4" %% "core" % version
    val catsBackend = "com.softwaremill.sttp.client4" %% "cats" % version
  }
}
