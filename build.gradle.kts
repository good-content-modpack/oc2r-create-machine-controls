import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

plugins {
    idea
    eclipse
    `maven-publish`
    jacoco
    id("org.jetbrains.kotlin.jvm") version "1.9.25"
    id("net.minecraftforge.gradle") version "6.0.54"
}

val minecraftVersion = property("minecraft_version") as String
val forgeVersion = property("forge_version") as String
val kotlinForForgeVersion = property("kotlinforforge_version") as String
val createReleaseVersion = property("create_release_version") as String
val createMavenVersion = property("create_maven_version") as String
val ponderVersion = property("ponder_version") as String
val flywheelVersion = property("flywheel_version") as String
val registrateVersion = property("registrate_version") as String
val oc2rVersion = property("oc2r_version") as String
val architecturyVersion = property("architectury_version") as String
val markdownManualProjectId = property("markdown_manual_project_id") as String
val markdownManualFileId = property("markdown_manual_file_id") as String
val modId = property("mod_id") as String
val modName = property("mod_name") as String
val modVersion = property("mod_version") as String
val modAuthors = property("mod_authors") as String
val modDescription = property("mod_description") as String
val modLicense = property("mod_license") as String
val modIssueTrackerUrl = property("mod_issue_tracker_url") as String

group = property("mod_group") as String
version = modVersion

base {
    archivesName.set("oc2r-create-machine-controls")
}

fun deobf(notation: String): Any =
    requireNotNull(extensions.getByName("fg").withGroovyBuilder { "deobf"(notation) })

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
    withSourcesJar()
}

kotlin {
    jvmToolchain(17)
}

minecraft {
    mappings("official", minecraftVersion)
    copyIdeResources = true

    runs {
        configureEach {
            workingDirectory(project.file("run"))
            property("forge.logging.markers", "REGISTRIES")
            property("forge.logging.console.level", "info")
            property("forge.enabledGameTestNamespaces", modId)
            property("mixin.env.remapRefMap", "true")
            property("mixin.env.refMapRemappingFile", "${projectDir}/build/createSrgToMcp/output.srg")

            mods {
                create(modId) {
                    source(sourceSets.main.get())
                }
            }
        }

        create("client")

        create("server") {
            arg("--nogui")
        }

        create("gameTestServer")
    }
}

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net")
    maven("https://cursemaven.com")
    maven("https://maven.architectury.dev/")
    maven("https://thedarkcolour.github.io/KotlinForForge/")
    maven("https://maven.createmod.net")
    maven("https://maven.ithundxr.dev/mirror")
    maven("https://api.modrinth.com/maven") {
        content {
            includeGroup("maven.modrinth")
        }
    }
}

dependencies {
    minecraft("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")

    implementation("thedarkcolour:kotlinforforge:$kotlinForForgeVersion")
    implementation(deobf("com.simibubi.create:create-$minecraftVersion:$createMavenVersion:slim"))
    implementation(deobf("net.createmod.ponder:Ponder-Forge-$minecraftVersion:$ponderVersion"))
    implementation("io.github.llamalad7:mixinextras-forge:0.5.4")
    compileOnly(deobf("dev.engine-room.flywheel:flywheel-forge-api-$minecraftVersion:$flywheelVersion"))
    runtimeOnly(deobf("dev.engine-room.flywheel:flywheel-forge-$minecraftVersion:$flywheelVersion"))
    implementation(deobf("com.tterrag.registrate:Registrate:$registrateVersion"))

    compileOnly(deobf("maven.modrinth:F1gm4RsH:$oc2rVersion"))
    runtimeOnly(deobf("maven.modrinth:F1gm4RsH:$oc2rVersion"))
    runtimeOnly(deobf("dev.architectury:architectury-forge:$architecturyVersion"))
    runtimeOnly(deobf("curse.maven:markdownmanual-$markdownManualProjectId:$markdownManualFileId"))

    testCompileOnly(deobf("maven.modrinth:F1gm4RsH:$oc2rVersion"))
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

tasks.processResources {
    val props = mapOf(
        "minecraftVersion" to minecraftVersion,
        "forgeVersion" to forgeVersion,
        "kotlinForForgeVersion" to kotlinForForgeVersion,
        "createReleaseVersion" to createReleaseVersion,
        "oc2rVersion" to oc2rVersion,
        "modId" to modId,
        "modName" to modName,
        "modVersion" to modVersion,
        "modAuthors" to modAuthors,
        "modDescription" to modDescription,
        "modIssueTrackerUrl" to modIssueTrackerUrl,
        "modLicense" to modLicense
    )

    inputs.properties(props)
    filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) {
        expand(props)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.withType<KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "17"
}

tasks.named<Jar>("jar") {
    destinationDirectory.set(layout.buildDirectory.dir("dev-libs"))
    archiveClassifier.set("dev")
    finalizedBy("reobfJar")
}

// Nonshipping controls are attached only to the dedicated native launcher.
val nativeFixture by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}
val compatProviderDirectory = providers.environmentVariable("BC_CUSTOM_MOD_JAR_DIR").filter { it.isNotBlank() }.map { file(it).canonicalFile }
val compatProviderJar = compatProviderDirectory.map { it.resolve("cross-mod-fixes-and-tweaks-0.1.9.jar") }
val noticesProviderJar = compatProviderDirectory.map { it.resolve("hud-notification-library-1.0.1.jar") }
extra["controlsProviderDirectory"] = compatProviderDirectory
val compatCoordinate = "goodcontent.local.controls:cross-mod-fixes-and-tweaks:0.1.9"
val noticesCoordinate = "goodcontent.local.controls:hud-notification-library:1.0.1"
val providerRepo = repositories.flatDir {
    name = "canonicalControlsProviders"
    dirs(compatProviderDirectory.orElse(layout.projectDirectory.dir("missing-canonical-providers").asFile))
}
repositories.exclusiveContent {
    forRepositories(providerRepo)
    filter {
        // Only the original coordinates; ForgeGradle must still supply the derived mapped variants.
        includeVersion("goodcontent.local.controls", "cross-mod-fixes-and-tweaks", "0.1.9")
        includeVersion("goodcontent.local.controls", "hud-notification-library", "1.0.1")
    }
}
val nativeProviderArtifacts by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
fun controlsProviderFiles(): Set<File> {
    check(compatProviderDirectory.isPresent) { "Native Controls requires BC_CUSTOM_MOD_JAR_DIR" }
    val expected = setOf(compatProviderJar.get(), noticesProviderJar.get())
    val missing = expected.filterNot { it.isFile && it.canRead() }
    check(missing.isEmpty()) { "Missing native Controls provider(s): ${missing.joinToString()}" }
    return expected.map { it.canonicalFile }.toSet()
}
nativeProviderArtifacts.incoming.beforeResolve { controlsProviderFiles() }
configurations[nativeFixture.runtimeClasspathConfigurationName].incoming.beforeResolve {
    val expected = controlsProviderFiles()
    val selected = nativeProviderArtifacts.files.map { it.canonicalFile }.toSet()
    check(selected == expected) { "Unexpected native Controls providers: selected=$selected; expected=$expected" }
}
configurations[nativeFixture.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[nativeFixture.compileOnlyConfigurationName].extendsFrom(configurations.compileOnly.get())
dependencies {
    add(nativeFixture.compileOnlyConfigurationName, "io.github.llamalad7:mixinextras-common:0.5.4")
    add(nativeFixture.annotationProcessorConfigurationName, "io.github.llamalad7:mixinextras-common:0.5.4")
    add(nativeProviderArtifacts.name, compatCoordinate)
    add(nativeProviderArtifacts.name, noticesCoordinate)
    add(nativeFixture.runtimeOnlyConfigurationName, deobf(compatCoordinate))
    add(nativeFixture.runtimeOnlyConfigurationName, deobf(noticesCoordinate))
}
minecraft.runs.named("gameTestServer") {
    mods { named(modId) { source(nativeFixture) } }
    args("--mixin.config", "oc2r_machine_controls.native_fixture.mixins.json")
}
tasks.withType<org.gradle.api.tasks.bundling.AbstractArchiveTask>().configureEach {
    exclude("**/nativefixture/**", "oc2r_machine_controls.native_fixture.mixins.json")
}
tasks.matching { it.name == "runGameTestServer" }.configureEach {
    (this as JavaExec).classpath += nativeFixture.runtimeClasspath
    dependsOn(tasks.named(nativeFixture.classesTaskName), "verifyPinnedOc2r")
    doFirst {
        controlsProviderFiles()
        (this as JavaExec).environment("BC_CUSTOM_MOD_JAR_DIR", compatProviderDirectory.get().absolutePath)
        ZipFile(compatProviderJar.get()).use { zip ->
            check(zip.getEntry("cross_mod_fixes.oc2r.mixins.json") != null) { "Compat provider lacks OC2R repair" }
        }
    }
}

val pinnedOc2r by configurations.creating
dependencies { add(pinnedOc2r.name, "maven.modrinth:F1gm4RsH:$oc2rVersion") }
val prepareNativeSedna by tasks.registering(Copy::class) {
    dependsOn("verifyPinnedOc2r")
    from({ zipTree(pinnedOc2r.singleFile) }) { include("META-INF/jarjar/sedna.jar"); eachFile { path = name }; includeEmptyDirs = false }
    into(layout.buildDirectory.dir("native-dependencies"))
}
dependencies { add(nativeFixture.compileOnlyConfigurationName, files(layout.buildDirectory.file("native-dependencies/sedna.jar"))) }
tasks.named(nativeFixture.compileJavaTaskName) { dependsOn(prepareNativeSedna) }
val verifyNativeFixtureNamespace by tasks.registering(Exec::class) {
    dependsOn(nativeFixture.classesTaskName)
    commandLine("python3", "-B", "scripts/verify_native_fixture_namespace.py", "--classes",
        layout.buildDirectory.dir("classes/java/nativeFixture").get().asFile.absolutePath,
        "--resources", layout.buildDirectory.dir("resources/nativeFixture").get().asFile.absolutePath)
}
tasks.matching { it.name.startsWith("prepareRunGameTestServer") }.configureEach {
    dependsOn(verifyNativeFixtureNamespace)
}
val verifyPinnedOc2r by tasks.registering(Exec::class) {
    group = "verification"
    inputs.files(pinnedOc2r)
    inputs.file("scripts/verify_oc2r.py")
    doFirst { commandLine("python3", "-B", "scripts/verify_oc2r.py", "--archive", pinnedOc2r.singleFile.absolutePath) }
}
tasks.matching { it.name == "verifyFast" }.configureEach { dependsOn(verifyPinnedOc2r) }

val stageRuntimeJar by tasks.registering {
    group = "build"
    description = "Stages the successful in-place ForgeGradle reobfuscation to the canonical runtime path."
    val reobf = tasks.named<net.minecraftforge.gradle.userdev.tasks.RenameJarInPlace>("reobfJar")
    val remapped = reobf.flatMap { it.input }
    val canonical = layout.buildDirectory.file("libs/${base.archivesName.get()}-$version.jar")
    dependsOn(reobf)
    inputs.file(remapped).withPropertyName("reobfuscatedJar")
    outputs.file(canonical)
    outputs.upToDateWhen { false }
    doLast {
        check(reobf.get().state.didWork && reobf.get().state.failure == null) { "Expected a successful in-place reobfJar producer" }
        val source = remapped.get().asFile.toPath()
        val target = canonical.get().asFile.toPath()
        Files.createDirectories(target.parent)
        val scratch = Files.createTempFile(target.parent, ".controls-stage-", ".jar")
        try {
            Files.copy(source, scratch, StandardCopyOption.REPLACE_EXISTING)
            check(Files.mismatch(source, scratch) == -1L) { "Staged runtime differs from reobfJar output" }
            Files.move(scratch, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(scratch) }
    }
}

tasks.named("assemble") {
    dependsOn(stageRuntimeJar)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.register("headlessGameTest") {
    group = "verification"
    description = "Runs Forge game tests in a headless dedicated server."
    dependsOn("runGameTestServer")
}

tasks.register("verifyFast") {
    group = "verification"
    description = "Runs deterministic unit/resource checks without Forge game tests."
    dependsOn(tasks.named("check"))
}

tasks.register("verifyFull") {
    group = "verification"
    description = "Runs the full verification lane including headless Forge game tests."
    dependsOn(tasks.named("verifyFast"))
    dependsOn(tasks.named("headlessGameTest"))
}

// Source native tests use a fresh UUID RunConfig, never Delete(run/world).
apply(from = "gradle/native-gametest-fixture.gradle")

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            element = "CLASS"
            includes = listOf(
                "com.goodcontent.oc2rmachinecontrols.compat.events.SpeedometerEventTracker",
                "com.goodcontent.oc2rmachinecontrols.compat.events.StressometerEventTracker"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "1.00".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "1.00".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

// Native structures are copied to the authoritative RunConfig by the fixture script.
