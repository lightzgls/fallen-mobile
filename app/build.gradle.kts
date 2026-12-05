import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.MessageDigest
import java.util.zip.ZipFile

val withKalaDictionary = providers.gradleProperty("withKalaDictionary").orNull == "true"
val enableSurvivalV4 = providers.gradleProperty("enableSurvivalV4").orNull == "true"
val firebaseFunctionsRegion = providers.gradleProperty("firebaseFunctionsRegion").orElse("asia-southeast1").get()
val firebaseAuthEmulatorPort = providers.gradleProperty("firebaseAuthEmulatorPort").orElse("9099").get()
val firebaseFunctionsEmulatorPort = providers.gradleProperty("firebaseFunctionsEmulatorPort").orElse("5001").get()
val firebaseStorageEmulatorPort = providers.gradleProperty("firebaseStorageEmulatorPort").orElse("9199").get()
val survivalBenchmark = providers.gradleProperty("survivalBenchmark").orNull == "true"
val dictionaryPreviewManifest = providers.gradleProperty("dictionaryPreviewManifest").orNull
val dictionaryPreviewDatabase = providers.gradleProperty("dictionaryPreviewDatabase").orNull
// Bundle the formatted dictionary without switching the app to offline preview mode.
val kalaDatabase = providers.gradleProperty("kalaDatabase").orNull
val formattedDictionaryDatabase = dictionaryPreviewDatabase ?: kalaDatabase
val hasDictionaryPreview = dictionaryPreviewManifest != null || dictionaryPreviewDatabase != null
val survivalAssets = layout.projectDirectory.dir("src/survivalV4/assets").asFile
check(dictionaryPreviewManifest == null || dictionaryPreviewDatabase == null) { "Choose a JSON preview or the formatted database." }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.fallen"
    compileSdk = 37

    defaultConfig {
        buildConfigField("boolean", "SHOW_ENVIRONMENT_PICKER", "false")
        buildConfigField("boolean", "SURVIVAL_V4_ENABLED", enableSurvivalV4.toString())
        buildConfigField("boolean", "DICTIONARY_PREVIEW", "false")
        buildConfigField("boolean", "FORMATTED_DICTIONARY_PREVIEW", "false")
        buildConfigField("String", "DICTIONARY_DATABASE_ID", "\"none\"")
        applicationId = "vn.fallen.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${providers.gradleProperty("firebaseProjectId").orElse("demo-fallen").get()}\"")
        buildConfigField("String", "EMULATOR_HOST", "\"${providers.gradleProperty("firebaseEmulatorHost").orElse("10.0.2.2").get()}\"")
        buildConfigField("String", "FIREBASE_FUNCTIONS_REGION", "\"$firebaseFunctionsRegion\"")
        buildConfigField("int", "EMULATOR_AUTH_PORT", firebaseAuthEmulatorPort)
        buildConfigField("int", "EMULATOR_FUNCTIONS_PORT", firebaseFunctionsEmulatorPort)
        buildConfigField("int", "EMULATOR_STORAGE_PORT", firebaseStorageEmulatorPort)
        resValue("string", "google_web_client_id", providers.gradleProperty("googleWebClientId").orElse("").get())
    }

    buildTypes {
        debug {
            if (survivalBenchmark) {
                applicationIdSuffix = ".survivalbench"
                resValue("string", "app_name", "fallEN Survival Benchmark")
            } else if (hasDictionaryPreview) {
                applicationIdSuffix = ".dictionarypreview"
                resValue("string", "app_name", if (dictionaryPreviewDatabase != null) "fallEN KALA" else "fallEN Dictionary Preview")
            } else {
                applicationIdSuffix = ".debug"
                if (kalaDatabase != null) resValue("string", "app_name", "fallEN KALA")
            }
            buildConfigField("boolean", "DICTIONARY_PREVIEW", hasDictionaryPreview.toString())
            buildConfigField("boolean", "FORMATTED_DICTIONARY_PREVIEW", (formattedDictionaryDatabase != null).toString())
            formattedDictionaryDatabase?.let { path ->
                val digest = MessageDigest.getInstance("SHA-256")
                rootProject.file(path).inputStream().use { input ->
                    val buffer = ByteArray(1024 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) { digest.update(buffer, 0, read); read = input.read(buffer) }
                }
                val id = digest.digest().take(8).joinToString("") { "%02x".format(it) }
                buildConfigField("String", "DICTIONARY_DATABASE_ID", "\"$id\"")
            }
            buildConfigField("boolean", "SHOW_ENVIRONMENT_PICKER", (providers.gradleProperty("showEnvironmentPicker").orNull == "true").toString())
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "true")
            buildConfigField("boolean", "SURVIVAL_V4_ENABLED", "true")
            buildConfigField("boolean", "USE_KALA_DICTIONARY", withKalaDictionary.toString())
        }
        release {
            isMinifyEnabled = false
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
            buildConfigField("boolean", "USE_KALA_DICTIONARY", "false")
            buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${providers.gradleProperty("firebaseProjectId").orElse("SET_FIREBASE_PROJECT_ID").get()}\"")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    sourceSets.getByName("debug").assets.directories.add(survivalAssets.path)
    if (enableSurvivalV4) sourceSets.getByName("release").assets.directories.add(survivalAssets.path)

    if (withKalaDictionary) {
        val assets = file("src/localDictionary/assets")
        check(assets.resolve("dictionary/kala-9.5.2.sqlite").isFile) {
            "Copy dictionary-full.sqlite to src/localDictionary/assets/dictionary/kala-9.5.2.sqlite."
        }
        sourceSets.getByName("debug").assets.directories.add(assets.path)
    }

    if (dictionaryPreviewManifest != null) {
        val previewFile = rootProject.file(dictionaryPreviewManifest)
        check(previewFile.isFile) { "Dictionary preview manifest does not exist: $previewFile" }
        val previewAssets = layout.buildDirectory.dir("generated/dictionaryPreviewAssets")
        val preparePreview = tasks.register<Copy>("prepareDictionaryPreview") {
            from(previewFile)
            into(previewAssets.map { it.dir("dictionary") })
            rename { "preview.json" }
        }
        sourceSets.getByName("debug").assets.directories.add(previewAssets.get().asFile.path)
        tasks.matching { it.name == "mergeDebugAssets" }.configureEach { dependsOn(preparePreview) }
    }

    if (formattedDictionaryDatabase != null) {
        val previewFile = rootProject.file(formattedDictionaryDatabase)
        check(previewFile.isFile) { "Formatted dictionary database does not exist: $previewFile" }
        val previewAssets = layout.buildDirectory.dir("generated/formattedDictionaryAssets")
        val prepareDatabase = tasks.register<Copy>("prepareFormattedDictionary") {
            from(previewFile)
            into(previewAssets.map { it.dir("dictionary") })
            rename { "preview.sqlite" }
        }
        sourceSets.getByName("debug").assets.directories.add(previewAssets.get().asFile.path)
        tasks.matching { it.name == "mergeDebugAssets" || (it.name.contains("Debug") && it.name.contains("lint", ignoreCase = true)) }
            .configureEach { dependsOn(prepareDatabase) }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val apkDirectory = variant.artifacts.get(SingleArtifact.APK)
    tasks.register("verifySurvivalV4ReleaseAssets") {
        group = "verification"
        description = "Checks that the release APK matches the Survival V4 asset flag."
        inputs.dir(apkDirectory)
        inputs.dir(survivalAssets)
        inputs.property("enableSurvivalV4", enableSurvivalV4)
        doLast {
            val sourceFiles = survivalAssets.walkTopDown().filter { it.isFile }.associateBy {
                "assets/${it.relativeTo(survivalAssets).invariantSeparatorsPath}"
            }
            val prefixes = listOf("assets/survival_v4/", "assets/licenses/survival-v4/")
            check(prefixes.all { prefix -> sourceFiles.keys.any { it.startsWith(prefix) } }) {
                "Survival V4 artwork or license files are missing from the source tree."
            }
            val expected = if (enableSurvivalV4) sourceFiles.keys else emptySet()
            val apk = apkDirectory.get().asFile.listFiles().orEmpty().single { it.extension == "apk" }
            ZipFile(apk).use { zip ->
                val packaged = zip.entries().asSequence().filter { entry ->
                    !entry.isDirectory && prefixes.any { entry.name.startsWith(it) }
                }.associateBy { it.name }
                check(packaged.keys == expected) {
                    "Missing V4 assets: ${expected - packaged.keys}; unexpected V4 assets: ${packaged.keys - expected}"
                }
                for ((path, entry) in packaged) {
                    check(zip.getInputStream(entry).use { it.readBytes() }.contentEquals(sourceFiles.getValue(path).readBytes())) {
                        "APK content differs from the V4 source file: $path"
                    }
                }
                logger.lifecycle("Survival V4 release assets verified: ${packaged.size} files (enabled=$enableSurvivalV4)")
            }
        }
    }
}

// AGP 9.2 supplies built-in Kotlin; do not apply kotlin-android as well.
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.google.identity)
    implementation(libs.androidsvg)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
