import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// 업로드 키 정보. 비밀번호가 들어가므로 저장소에 넣지 않는다(.gitignore).
// keystore.properties.example을 복사해 값을 채우면 release 빌드가 서명된다.
// 파일이 없으면 서명 설정 없이 빌드된다 — 개발 중에는 그래도 무방하다.
val keystorePropertiesFile = rootProject.file("keystore.properties")
// `java.util.Properties`로 쓰면 안 된다. Gradle Kotlin DSL에서 `java`는 자바 플러그인
// 확장을 가리켜 패키지 이름을 가린다.
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasSigningConfig = keystoreProperties.getProperty("storeFile") != null

android {
    namespace = "com.nemuria.miya"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nemuria.miya"
        minSdk = 26
        targetSdk = 36
        // versionCode는 스토어에 올릴 때마다 반드시 하나씩 올린다. 같은 값으로는
        // 두 번 올릴 수 없다. 아직 올린 적이 없으므로 첫 업로드는 1이다.
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 치지직 팬 로그인용 클라이언트 id. 비어 있으면 로그인 버튼이 "준비 중이에요"로 꺼진다.
        // `-PchzzkFanClientId=…` 또는 gradle.properties로 넣는다.
        val chzzkFanClientId = (project.findProperty("chzzkFanClientId") as String?).orEmpty()
        buildConfigField("String", "CHZZK_FAN_CLIENT_ID", "\"$chzzkFanClientId\"")
    }

    signingConfigs {
        if (hasSigningConfig) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // keystore.properties가 없으면 서명 없이 나온다. 그 결과물은 Play에
            // 올릴 수 없으므로, 업로드 직전에 파일이 있는지 확인해야 한다.
            if (hasSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        // 설정 > 정보 화면이 앱 버전을 보여주려면 BuildConfig가 필요하다.
        buildConfig = true
    }
    // 내보낸 스키마를 기기 테스트가 읽을 수 있게 둔다. MigrationTestHelper가
    // 여기서 옛 버전 DB를 만들어 마이그레이션을 실제로 돌려 본다.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

// 스키마를 파일로 남긴다. 이 파일이 있어야 Room이 다음 버전과 무엇이 달라졌는지
// 알고, 마이그레이션을 테스트할 수 있다. 저장소에 함께 커밋한다.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.calendar.compose)

    // Legacy Support for Themes
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Coil
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.okhttp)

    // Firebase
    //
    // firebase-analytics는 뺐다. 이 앱은 개인정보를 수집하지 않는 것을 전제로
    // 배포되고, Analytics는 기기정보·사용 이벤트를 자동으로 보내 그 전제를 깬다.
    // 다시 넣으려면 수집 동의와 처리방침부터 갖춰야 한다.
    //
    // firebase-auth는 치지직 로그인(커스텀 토큰)에만 쓴다. 로그인하지 않은 이용자에게는
    // 세션을 만들지 않는다(2026-12-12).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.messaging)

    // 루팅 탐지 (상업용 보이스 보호)
    implementation(libs.rootbeer.lib)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // 스키마를 올릴 때 실제 이관을 기기에서 확인한다(MiyaDatabase.MIGRATIONS)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// 약관 문서의 원본은 docs/legal 하나다. 빌드할 때 assets/legal로 옮겨 앱이 그대로 보여 준다
// (ui/legal/LegalDocument.kt). 앱 안에 따로 사본을 두면 웹과 문구가 어긋나기 쉽다.
val legalAssetsDir = layout.buildDirectory.dir("generated/legalAssets")
val copyLegalDocs = tasks.register<Sync>("copyLegalDocs") {
    from(rootProject.file("docs/legal")) { include("*.md") }
    into(legalAssetsDir.map { it.dir("legal") })
}
android.sourceSets.getByName("main").assets.srcDir(legalAssetsDir)
tasks.named("preBuild") { dependsOn(copyLegalDocs) }
