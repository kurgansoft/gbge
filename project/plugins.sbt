dependencyUpdatesFilter -= moduleFilter(
  organization = "org.scala-lang",
  name = "scala-library"
)

addSbtPlugin("org.portable-scala" % "sbt-scalajs-crossproject"  % "1.4.0")
addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")
addSbtPlugin("org.scalameta" % "sbt-scalafmt" % "2.6.2")
addSbtPlugin("com.timushev.sbt" % "sbt-updates" % "0.7.1")