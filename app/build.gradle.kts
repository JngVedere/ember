plugins { id("com.android.application") }
android {
 namespace = "dev.mokomis.oppopilot"
 compileSdk = 36
 defaultConfig { applicationId = "dev.mokomis.oppopilot"; versionCode = 12; versionName = "1.2.7"; minSdk = 31; targetSdk = 36 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core")); implementation(project(":features:audio")); implementation(project(":features:display")); implementation(project(":features:wifi")); implementation(project(":features:gpu")); implementation(project(":features:controller")) }
dependencies { implementation(project(":features:tools")) }
dependencies { implementation(project(":features:google")) }
dependencies { implementation(project(":features:updates")) }
