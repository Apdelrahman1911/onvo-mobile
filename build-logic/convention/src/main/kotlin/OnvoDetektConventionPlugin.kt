import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/**
 * Applies detekt + ktlint with project-wide config files. Wired into every module.
 */
class OnvoDetektConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("io.gitlab.arturbosch.detekt")
                apply("org.jlleitschuh.gradle.ktlint")
            }

            extensions.configure<DetektExtension> {
                config.setFrom(rootProject.files("config/detekt/detekt.yml"))
                baseline = rootProject.file("config/detekt/baseline.xml")
                buildUponDefaultConfig = true
                allRules = false
                parallel = true
            }

            // D5: load the formatting ruleset so the `formatting:` block in detekt.yml actually runs.
            dependencies {
                add("detektPlugins", libs.findLibrary("detekt-formatting").get())
            }

            // D5: detekt's default `source` is the JVM layout (src/main/kotlin) — KMP modules keep
            // their code under src/<target>Main/kotlin, so the analyzer was scanning nothing. Point
            // every Detekt task at the KMP source sets (missing dirs are skipped). `ignoreFailures`
            // keeps detekt reporting (HTML/XML) without gating CI on the pre-existing backlog; flip
            // it to false once that backlog is triaged/baselined (the shared baseline.xml is empty).
            tasks.withType<Detekt>().configureEach {
                ignoreFailures = true
                setSource(
                    files(
                        "src/commonMain/kotlin",
                        "src/androidMain/kotlin",
                        "src/iosMain/kotlin",
                        "src/desktopMain/kotlin",
                        "src/jvmMain/kotlin",
                        "src/commonTest/kotlin",
                        "src/desktopTest/kotlin",
                    ),
                )
                exclude("**/build/**", "**/generated/**")
            }

            extensions.configure<KtlintExtension> {
                version.set(libs.findVersion("ktlint").get().requiredVersion)
                android.set(false)
                ignoreFailures.set(false)
                reporters {
                    reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.HTML)
                    reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.CHECKSTYLE)
                }
                filter {
                    // Path-based exclude (reliable across OSes / leading-segment globs): skip
                    // anything under a build/ or generated/ dir — esp. the Compose-resources
                    // ActualResourceCollectors.kt that ktlint would otherwise flag.
                    exclude { element ->
                        val p = element.file.path.replace('\\', '/')
                        p.contains("/build/") || p.contains("/generated/")
                    }
                }
            }
        }
    }
}
