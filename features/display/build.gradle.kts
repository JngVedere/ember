plugins { id("com.android.library") }
android {
 namespace = "dev.mokomis.oppopilot.display"
 compileSdk = 36
 defaultConfig {  minSdk = 31 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
 implementation(project(":core"))
 compileOnly("io.github.libxposed:api:102.0.0")
 // Apache-2.0; used only inside Netflix's process for optional HDR device identity spoofing.
 implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
}
