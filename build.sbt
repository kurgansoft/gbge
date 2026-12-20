ThisBuild / version := "0.3.0"
ThisBuild / scalaVersion := "3.10.0"
ThisBuild / organization := "com.github.kurgansoft"

val zioVersion = "2.1.28"
val zioBlocksVersion = "0.0.58"
val sttpVersion = "4.1.6"

lazy val common = crossProject(JSPlatform, JVMPlatform).in(file("common")).
  settings(
    name := "common",
    Compile / packageSrc / publishArtifact := true,
    scalacOptions ++= Seq("-experimental"),
    dependencyUpdatesFilter -= moduleFilter(
      organization = "dev.zio",
      name = "zio-blocks-next*",
      revision = "0.017"
    ),
    libraryDependencies ++= Seq(
      "dev.zio" %% "zio" % zioVersion,
      "dev.zio" %% "zio-blocks-next-schema" % zioBlocksVersion,
      "com.softwaremill.sttp.client4" %% "zio" % sttpVersion,
      "com.lihaoyi" %% "pprint" % "0.9.6",
      "dev.zio" %% "zio-test" % zioVersion % Test,
      "dev.zio" %% "zio-test-sbt" % zioVersion % Test,

    )
  )
  .jsSettings(
    scalaJSUseMainModuleInitializer := false
   )

lazy val backend = project.in(file("backend")).settings(
  name := "backend",
  Compile / packageSrc / publishArtifact := true,
  scalacOptions ++= Seq("-experimental"),
  libraryDependencies ++= Seq(
    "dev.zio" %% "zio-http" % "3.12.1",
    "com.lihaoyi" %% "os-lib" % "0.11.10",
    "dev.zio" %% "zio-mock" % "1.0.0-RC12"
  ),
).dependsOn(LocalProject("commonJVM"))

val uiGlueCommitHash: String = "3c6d920e7a1ad27b198fc910d4f74f6415fbb84b"

lazy val ui = project.in(file("ui")).settings(
  name := "ui",
  Compile / packageSrc / publishArtifact := true,
  scalacOptions ++= Seq(
    "-experimental",
    "-Xmax-inlines",
    "100"
  ),
  Compile / scalaJSUseMainModuleInitializer:= false,
  libraryDependencies ++= Seq(
    "org.scala-js" %% "scalajs-dom" % "2.8.1",
    "com.github.japgolly.scalajs-react" %% "core" % "2.1.3",
    "com.github.kurgansoft" % "uiglue" % uiGlueCommitHash,
  ),

  resolvers += "jitpack" at "https://jitpack.io"
).dependsOn(LocalProject("commonJS")).enablePlugins(ScalaJSPlugin)