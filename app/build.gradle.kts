plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.aman.assistant"; compileSdk = 35
 defaultConfig { applicationId = "com.aman.assistant.ultra"; minSdk = 26; targetSdk = 35; versionCode = 30; versionName = "3.0" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}