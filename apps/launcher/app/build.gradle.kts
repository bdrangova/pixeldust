plugins {
    id("com.android.application") version "9.0.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.10"
}

val rehearsalCode = providers.gradleProperty("rehearsalCode").orElse("1").get().toInt()
require(rehearsalCode in 1..2)

android {
    namespace = "io.github.bdrangova.pixeldust"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.bdrangova.pixeldust"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    sourceSets["androidTest"].assets.srcDir("build/themeCases")
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        create("rehearsal") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".rehearsal"
            versionNameSuffix = "-rehearsal.$rehearsalCode"
        }
        create("homeProbe") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".homeprobe"
            matchingFallbacks += "debug"
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.material3:material3")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("junit:junit:4.13.2")
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test>().configureEach {
    inputs.file("../../../packages/theme-contract/limits.json")
}

val generateThemeCases by tasks.registering(Exec::class) {
    val contract = file("../../../packages/theme-contract")
    val output = layout.buildDirectory.dir("themeCases").get().asFile
    inputs.files(contract.resolve("boundaries.py"), contract.resolve("limits.json"))
    outputs.dir(output)
    commandLine("python3", contract.resolve("boundaries.py"), output)
}

tasks.matching { it.name == "mergeDebugAndroidTestAssets" }.configureEach {
    dependsOn(generateThemeCases)
}

// Public versions change only when a release is prepared. Keep the existing
// development package and its update sequence independent of that number.
val releaseName = providers.fileContents(rootProject.layout.projectDirectory.file("VERSION"))
    .asText.get().trimEnd('\r', '\n')
androidComponents {
    onVariants(selector().withBuildType("rehearsal")) { variant ->
        variant.outputs.forEach { it.versionCode.set(rehearsalCode) }
    }
    beforeVariants(selector().withBuildType("release")) {
        it.enable = releaseName != "unreleased"
    }
    onVariants(selector().withBuildType("release")) { variant ->
        require(Regex("[1-9][0-9]{0,5}[.](0|[1-9][0-9]{0,3})").matches(releaseName)) {
            "Expected a launcher version such as 2.1 in VERSION"
        }
        val (major, minor) = releaseName.split('.').map(String::toInt)
        require(major <= 209999) { "Launcher version exceeds the Android version code range" }
        variant.outputs.forEach { output ->
            output.versionName.set(releaseName)
            output.versionCode.set(major * 10000 + minor)
        }
    }
}
