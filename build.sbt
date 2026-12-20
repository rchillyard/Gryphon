// Gryphon project build file.

// The post-release has THREE steps, and this is the one that was missed at 1.16.0 (#206): bump to
// the next patch here, move previousRelease below, and delete that release's MiMa filters. The two
// below are documented at length; this one was not documented at all, which is how it was skipped.
ThisBuild / version := "1.17.1"

ThisBuild / organization := "com.phasmidsoftware"

ThisBuild / javacOptions ++= Seq("--release", "21")

val scalaVersionNumber  = "3.9.0" // the current LTS
val scalaTestVersion    = "3.2.20"
val jupiterVersion      = "6.0.3"
// cats-kernel only: Eq, Order, Semigroup and Monoid, with no transitive dependencies of its own.
// Gryphon needs none of cats-core, so the dependency list grows by exactly one small jar.
val catsKernelVersion   = "2.13.0"
val jupiterInterfaceVersion = "0.19.0"
val visitorVersion      = "1.12.0"
val flogVersion         = "1.1.0"
val logbackVersion      = "1.5.32"
lazy val scalaParserCombinatorsVersion = "2.4.0"

// ============================================================================
// COMPILER OPTIONS
// ============================================================================

// The compiler options that all the Phasmid libraries share.
scalacOptions ++= Seq(
  "-encoding", "UTF-8",
  "-deprecation",
  "-feature",
  "-unchecked",
  "-Wunused:all",
  "-Wvalue-discard",
  "-Wnonunit-statement",
  "-Werror"
)
// Tests may use a value as a statement (for example, in a matcher), so they skip -Wnonunit-statement.
Test / scalacOptions ~= (_.filterNot(_ == "-Wnonunit-statement"))

// ============================================================================
// BINARY COMPATIBILITY
// ============================================================================

// MiMa checks the published artifact for binary compatibility with the last release: `sbt mimaReportBinaryIssues`.
// The version scheme is PVP (see publish.sbt): a patch release must pass; a minor release may break compatibility,
// on purpose and with a release note, by listing the breaks in mimaBinaryIssueFilters (or, after the release, by
// moving previousRelease on). Note moduleName, not name: the published artifact is gryphon_3, not Gryphon_3.
val previousRelease = "1.17.0"
mimaPreviousArtifacts := Set(organization.value %% moduleName.value % previousRelease)

// Deliberate breaks are listed in src/main/mima-filters/<previousRelease>.backwards.excludes,
// which MiMa reads automatically. The version in the name records which release the breaks belong
// to; it is NOT a condition on when the file applies. sbt-mima reads EVERY *.backwards.excludes in
// that directory whatever it is called, so a filter is a permanent, unconditional exemption for the
// symbol it names and stays in force until the file is deleted by hand. Moving previousRelease on
// does not retire anything. Deleting the filters for release N, once previousRelease has reached N,
// is therefore a required step of the post-release and not tidying. See #107, where three files
// were live and 81 filters in force where this comment had implied 36.
//
// There are none at present, which is the correct state between releases: the check runs with
// nothing exempted, so it is real evidence rather than a formality. NOTE that src/main/mima-filters
// has therefore gone from the repository altogether, git not tracking empty directories; recreate
// it when the next deliberate break needs a filter.
//
// Done five times: 1.12.0's fourteen at #124, the first time this rule was actually applied here;
// 1.14.0's at #170 -- seven for the methods that gained a `Random`, nine for the deprecated
// aliases removed, three for ConnectedComponents returning a ConnectedResult; that same file,
// carrying by then 1.15.0's own two for AcyclicShortestPaths, deleted as previousRelease reached
// 1.15.0 (#188); 1.16.0's sixty-two at #202 -- five for the methods that changed from Option
// to Either (#193), fifty for the result types moving to core (#190), and seven for the edge
// hierarchy following them (#200); and 1.17.0's seventeen at #219 -- the nine dead 2023 stub
// classes and their companions (#205). The 1.16.0 count is itself the lesson: a filter written as a
// bare symbol name with no signature covers every overload and every signature mentioning that
// symbol, which is why #200 needed seven filters and not the thirty to forty estimated for it.
//
// That deletion is the point of the rule, not an afterthought to it. 1.15.0 shipped without it,
// so every one of those seventeen exemptions was still in force against a 1.15.1 that breaks
// nothing -- which is exactly the state #107 found, and is invisible precisely because MiMa says
// nothing either way. A patch release is the one place the check has to be unencumbered.

// ============================================================================
// MODULE DEFINITION
// Java sources live in src/main/java and src/test/java alongside the Scala
// sources — no separate subproject needed.
// ============================================================================

lazy val root = (project in file("."))
        .settings(
          name         := "Gryphon",
          scalaVersion := scalaVersionNumber,

          libraryDependencies ++= Seq(
            "org.scala-lang.modules" %% "scala-parser-combinators" % scalaParserCombinatorsVersion,
            "org.typelevel"          %% "cats-kernel"              % catsKernelVersion,
            "com.phasmidsoftware"    %% "visitor"                  % visitorVersion,
            // flog is a DEBUGGING tool: you add calls while chasing something and take them out
            // before committing. Zero call sites is therefore its normal, healthy state and is NOT
            // evidence the dependency is unused. #102 proposed dropping it on exactly that basis;
            // Robin's answer was no, and this comment is here so the question is not reopened.
            "com.phasmidsoftware"    %% "flog"                     % flogVersion,
            // slf4j-api is gone in 1.13.0 (#102). It had one user, a public `val logger` on
            // VertexMap that nothing called, and after #57 made the orientation warning a Failure
            // there is no logging call anywhere in src/main. Put it back the day something logs.
            // Test scope only: a library must not publish a logging backend for its users.
            "ch.qos.logback"          % "logback-classic"          % logbackVersion % Test,
            "org.scalatest"          %% "scalatest"                % scalaTestVersion % Test,
            // JUnit 5 — for Java façade tests in src/test/java.
            // jupiter-interface is the sbt test interface: without it sbt compiles these tests and
            // never runs them, because sbt only discovers tests through a framework on the classpath.
            "org.junit.jupiter"       % "junit-jupiter-api"        % jupiterVersion % Test,
            "org.junit.jupiter"       % "junit-jupiter-engine"     % jupiterVersion % Test,
            "com.github.sbt.junit"    % "jupiter-interface"        % jupiterInterfaceVersion % Test
          )
        )
        // Scaladoc is published to https://rchillyard.github.io/Gryphon/latest/api/ by `sbt ghpagesPushSite`
        .enablePlugins(GhpagesPlugin, SiteScaladocPlugin)
        .settings(git.remoteRepo := "git@github.com:rchillyard/Gryphon.git")
        .configs(Scale, Bench)
        .settings(scaleSettings)
        .settings(benchSettings)

// ============================================================================
// THE SCALE CONFIGURATION: `sbt Scale/test`
// ============================================================================
// Tests against 1000-vertex graphs, which are too slow to belong in `sbt test`.
//
// `sbt test` runs in about 15 seconds and is the loop everyone works in. Parsing the scale
// fixtures alone costs a few seconds, and `MST.prim` on the dense graph takes over two minutes
// (#164) -- so putting these in the ordinary suite would make the fast feedback loop slow for
// everybody, every time, in exchange for a check that only needs running deliberately.
//
// A CUSTOM configuration, not sbt's built-in `IntegrationTest`: that is deprecated in sbt 1.9
// and removed in sbt 2. `extend(Test)` means this config inherits the test dependencies --
// scalatest, the JUnit engine, logback -- so they are declared once, in Test scope, above.
//
// Sources live in src/it/scala and fixtures in src/it/resources, which is where `Defaults
// .testSettings` would NOT look by default: `inConfig` gives the config `src/<config name>/...`
// only once scalaSource and friends are pointed there, which is what the three lines below do.
//
// See #165. The graphs themselves are generated and deterministic -- the generator and its seeds
// are recorded in src/it/resources/scale/README.md so they can be rebuilt or extended.
lazy val Scale = config("it") extend Test

lazy val scaleSettings: Seq[Setting[?]] =
  inConfig(Scale)(Defaults.testSettings) ++ Seq(
    Scale / scalaSource := baseDirectory.value / "src" / "it" / "scala",
    Scale / javaSource := baseDirectory.value / "src" / "it" / "java",
    Scale / resourceDirectory := baseDirectory.value / "src" / "it" / "resources",
    // One at a time: these specs report timings, and specs competing for cores would make the
    // numbers meaningless. The ordinary suite sets the same thing, lower down, for its own reasons.
    Scale / parallelExecution := false,
    // A forked JVM with room for the dense graphs, and so that a scale run cannot disturb the
    // heap of whatever else sbt is doing.
    Scale / fork := true,
    Scale / javaOptions ++= Seq("-Xmx2g")
  )

// ============================================================================
// THE BENCH CONFIGURATION: `sbt Bench/test`
// ============================================================================
// Measurements. Not tests: a benchmark asserts almost nothing, takes as long as it takes, and
// exists so that a performance claim can be re-run rather than believed. See #194.
//
// It is here because #192 -- hoisting the union-find roots out of Boruvka's per-round scan --
// was justified by a measurement written in a throwaway clone and deleted afterwards. The
// release note records the conclusion and nothing records the experiment, so the numbers cannot
// be reproduced from this repository. The same is true of the #75 baseline.
//
// WHY NOT `Scale`. That config asserts correctness at 1000 vertices and runs on every CI build.
// These two things want opposite treatment: Scale must run in CI and must pass; Bench must NOT
// run in CI, because a timing taken in a shared container measures the container.
//
// COMPILED IN CI, NEVER RUN IN CI. `.circleci/config.yml` adds Bench/compile to its Compile step
// and adds no test step. That matters: src/it/resources/scale/README.md declines to put its
// fixture generator in the build on the grounds that "a build task that nothing invokes is a
// liability", and the answer here is that the compiler invokes this on every build even though
// the benchmarks themselves are run by hand. Code behind -Werror that nothing compiles rots.
//
// Same shape as Scale: a custom configuration (sbt's IntegrationTest is deprecated in 1.9 and
// gone in 2), extending Test so scalatest and friends are inherited rather than redeclared, and
// with the source directories pointed at src/bench explicitly -- Defaults.testSettings does not
// find them on its own.
lazy val Bench = config("bench") extend Test

lazy val benchSettings: Seq[Setting[?]] =
  inConfig(Bench)(Defaults.testSettings) ++ Seq(
    Bench / scalaSource := baseDirectory.value / "src" / "bench" / "scala",
    Bench / resourceDirectory := baseDirectory.value / "src" / "bench" / "resources",
    // Benchmarks competing for cores measure the contention, not the algorithm.
    Bench / parallelExecution := false,
    // A forked JVM, so a benchmark's allocation cannot disturb -- or be disturbed by -- whatever
    // else sbt has on the heap. More headroom than Scale: these graphs are deliberately larger.
    Bench / fork := true,
    Bench / javaOptions ++= Seq("-Xmx4g")
  )

// ============================================================================
// JAVADOC FOR THE JAVA FAÇADE
// ============================================================================
// `sbt doc` runs Scaladoc, which documents Scala sources only. The Java façade in src/main/java —
// the interface this library offers Java callers — therefore had no published API documentation at
// all, and neither did the -javadoc.jar on Maven Central, which is Scaladoc output. This task runs
// the JDK's javadoc over src/main/java; the site setting below publishes the result next to the
// Scaladoc, at https://rchillyard.github.io/Gryphon/latest/javadoc/.

lazy val javaApiDoc = taskKey[File]("Generates Javadoc for the Java façade in src/main/java.")

javaApiDoc := {
  val log = streams.value.log
  val _ = (Compile / compile).value // the façade's Javadoc needs the compiled Scala classes on the classpath
  val out = target.value / "javadoc"
  IO.delete(out)
  IO.createDirectory(out)
  val javaSources = ((Compile / javaSource).value ** "*.java").get
  if (javaSources.isEmpty) sys.error("No Java sources found in " + (Compile / javaSource).value)
  val classpath =
    ((Compile / dependencyClasspath).value.files :+ (Compile / classDirectory).value)
            .mkString(java.io.File.pathSeparator)
  val args = Seq(
    "-d", out.getAbsolutePath,
    "-classpath", classpath,
    "-quiet",
    // Report malformed HTML and broken @link targets, but not undocumented members: the façade
    // documents its public API, while its package-private plumbing is deliberately bare.
    "-Xdoclint:all,-missing",
    "-windowtitle", s"${name.value} ${version.value} Java API",
    "-doctitle", s"${name.value} ${version.value} — Java API"
  ) ++ javaSources.map(_.getAbsolutePath)
  val exitCode = scala.sys.process.Process("javadoc" +: args).!(log)
  if (exitCode != 0) sys.error(s"javadoc failed with exit code $exitCode")
  log.info(s"Javadoc for the Java façade written to $out")
  out
}

// addMappingsToSiteDir needs a SettingKey, not a plain value, for the destination directory.
lazy val javaApiDocSubdir = settingKey[String]("Where the Java façade's Javadoc goes within the site.")

javaApiDocSubdir := "latest/javadoc"

addMappingsToSiteDir(Def.task(Path.allSubpaths(javaApiDoc.value).toSeq), javaApiDocSubdir)

// ============================================================================
// MUTATION TESTING (Stryker4s)
// ============================================================================

// Stryker4s parses the sources with scalameta before instrumenting them. The default
// dialect is Scala 2.13, which cannot parse `given`/`using`, `enum`, or indentation
// syntax, so Scala 3 must be stated explicitly or every file fails to parse.
// Scope and thresholds live in stryker4s.conf. Run with `sbt stryker`.
strykerScalaDialect := scala.meta.dialects.Scala3

// ============================================================================
// GLOBAL SETTINGS
// ============================================================================

//ScalaUnidoc / unidoc / scalacOptions ++= Seq(
//  "-doc-logo", (baseDirectory.value / "gryphon-logo.svg").toString
//)

Test / parallelExecution := false

// ============================================================================
// USAGE NOTES
// ============================================================================
// The compiler options are the ones that all the Phasmid libraries share.
//
// Key options:
//   -Wvalue-discard      : catches silently discarded non-Unit values
//   -Wnonunit-statement  : catches non-Unit expressions used as statements
//                          (filtered out for test code)
//   -Wunused:all         : catches unused imports, privates, locals, parameters, etc.
// ============================================================================
