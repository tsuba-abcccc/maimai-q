plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The player app (移动端), docs/plans/player-app-plan.md. It shares the version of the other
// components (from 1.0.2 every component has one version); the build number is its own.
val playerAppVersionName = "1.8.3"
val playerAppVersionCode = 26

// Compile the shared controls with player-only colour getters. Keep shared dimensions,
// timing constants and behaviour in one place without changing the other applications.
val playerControls = tasks.register<Sync>("preparePlayerControls") {
    inputs.file(project.buildFile)
    from("../ui-common/src/main/java")
    exclude("**/LogFilterChip.kt")
    into(layout.buildDirectory.dir("generated/playerControls"))
    // Preserve shared punctuation spacing while using the player's typography.
    filesMatching("**/PanguText.kt") {
        filter { line: String ->
            line.replace("androidx.compose.material3.LocalTextStyle", "top.yukonga.miuix.kmp.theme.MiuixTheme")
                .replace("LocalTextStyle.current", "MiuixTheme.textStyles.main")
                .replace("androidx.compose.material3.Text as MaterialText", "top.yukonga.miuix.kmp.basic.Text as MiuixText")
                .replace("MaterialText(", "MiuixText(")
        }
    }
    filesMatching("**/PhoneSheets.kt") {
        filter { line: String -> line.replace("val SheetGround = PageBackground", "val SheetGround get() = PageBackground") }
    }
    filesMatching("**/PhoneLogs.kt") {
        filter { line: String ->
            line.replace("Color.White.copy(alpha = .9f)", "CardBackground.copy(alpha = .9f)")
                .replace("UNCHANGED -> PageBackground to PrimaryText", "UNCHANGED -> com.abcccc.maimaiqueue.NeutralBadgeBackground to PrimaryText")
                .replace("NEW -> CardBackground to PrimaryText", "NEW -> com.abcccc.maimaiqueue.SuccessBackground to SuccessText")
                .replace("tile.kind == LogTileKind.NEW -> SuccessText", "")
        }
    }
    filesMatching("**/QueueUiTokens.kt") {
        filter { line: String ->
            if (line.matches(Regex("val [A-Za-z]+ = (Color.*|SystemBlue|WarningText)"))) null else line
        }
    }
}
android.sourceSets.getByName("main").kotlin.directories.add("build/generated/playerControls")
tasks.named("preBuild") { dependsOn(playerControls) }

android {
    namespace = "com.abcccc.maimaiqueue.player.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.abcccc.maimaiqueue.player"
        // 移动端最低安卓 10 (maintainer, 2026-11-28).
        minSdk = 29
        targetSdk = 37
        versionCode = playerAppVersionCode
        versionName = playerAppVersionName
        resValue("string", "app_name", "maimai Q")
        buildConfigField("boolean", "TEST_BUILD", "false")
    }

    buildTypes {
        release {
            // Compose is markedly slower without R8 (design 10.3).
            optimization {
                enable = true
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // 测试包: the release build named “1.1.0-test”. It may use plain http to this computer and to
        // local-network addresses (src/preview), for a test server on one's own network. First
        // signed with the debug key (maintainer 2026-11-29: “先调试”); since 2026-11-30 the
        // maintainer signs it with the release key (“现在我要给他们签名。这个文件名只标注构建号”), so
        // the build leaves it unsigned, as the release build. Its file is named by the build
        // number only (maimai-Q-build<N>-player.apk), not to be taken for a release.
        create("preview") {
            initWith(getByName("release"))
            signingConfig = null
            matchingFallbacks += listOf("release")
            versionNameSuffix = "-test"
            buildConfigField("boolean", "TEST_BUILD", "true")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

dependencies {
    implementation(project(":player-client"))
    val miuixVersion = "0.9.5-rc06"
    implementation("top.yukonga.miuix.kmp:miuix-ui:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-nav:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-blur:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-preference:$miuixVersion")
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation("com.google.zxing:core:3.6.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    testImplementation(libs.junit)
    testImplementation("org.json:json:20261213")
}

// Miuix publishes Kotlin 2.5 metadata. Align only the player's compiler and Compose plugin.
configurations.matching { it.name.startsWith("kotlinCompiler") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion("2.5.0")
    }
}

// The root project's older Kotlin daemon cannot host the player compiler.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerExecutionStrategy.set(org.jetbrains.kotlin.gradle.tasks.KotlinCompilerExecutionStrategy.OUT_OF_PROCESS)
}
